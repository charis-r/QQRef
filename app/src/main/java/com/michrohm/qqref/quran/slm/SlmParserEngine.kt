package com.michrohm.qqref.quran.slm

import android.content.Context
import android.util.Log
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import com.michrohm.qqref.quran.AyahTarget
import com.michrohm.qqref.quran.Quran
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

private const val SYSTEM_PROMPT = """You are an intelligent Quran reference intent parser. Extract user queries (including typos or conversational words like 'tamplikan', 'tampilkan', 'buka', 'bacakan', 'carikan', 'tolong') into JSON: {"surah": int (1-114) or string surah name, "ayah": int (>=1), "word": int (-1 if none), "byWord": boolean}.

RULES:
1. Ignore conversational prefix words ('buka', 'tampilkan', 'tamplikan', 'carikan', 'tolong', 'bacakan'). Pay attention ONLY to words that resemble surah names and verse numbers.
2. Surah ID mapping: 1=Al-Fatihah, 2=Al-Baqarah, 3=Ali Imran, 4=An-Nisa, 5=Al-Ma'idah, 6=Al-An'am, 7=Al-A'raf, 36=Yasin, 55=Ar-Rahman, 67=Al-Mulk, 112=Al-Ikhlas, 113=Al-Falaq, 114=An-Nas.
3. Set "byWord": true if the query contains 'per kata', 'perkata', 'by word', 'byword', or 'kata'.

EXAMPLES:
Input: "tamplikan al baqarah 255 per kata"
Output: {"surah": 2, "ayah": 255, "word": -1, "byWord": true}

Input: "buka ali imran ayat 183 per kata"
Output: {"surah": 3, "ayah": 183, "word": -1, "byWord": true}

Input: "tolong carikan surah al baqarah verse 255"
Output: {"surah": 2, "ayah": 255, "word": -1, "byWord": false}

Input: "yasin 12:2"
Output: {"surah": 36, "ayah": 12, "word": 2, "byWord": true}

Reply ONLY with valid JSON."""

class SlmParserEngine(private val context: Context) {
    private val executor = Executors.newSingleThreadExecutor()
    private val scope = CoroutineScope(SupervisorJob() + executor.asCoroutineDispatcher())
    private val mutex = Mutex()
    private var engine: Engine? = null
    private var conversation: Conversation? = null

    @Volatile
    var isReady = false
        private set

    fun initializeAsync(modelFile: File, onComplete: (Boolean) -> Unit) {
        scope.launch {
            mutex.withLock {
                if (engine != null && isReady) {
                    onComplete(true)
                    return@launch
                }
                releaseInternal()
                try {
                    val config = EngineConfig(
                        modelPath = modelFile.absolutePath,
                        backend = Backend.GPU(),
                        cacheDir = context.cacheDir.path
                    )
                    val newEngine = Engine(config)
                    newEngine.initialize()
                    engine = newEngine

                    val systemInstruction = SYSTEM_PROMPT
                    conversation = newEngine.createConversation(
                        ConversationConfig(systemInstruction = Contents.of(systemInstruction))
                    )
                    isReady = true
                    Log.d("SlmParserEngine", "LiteRT-LM Engine initialized successfully on GPU")
                    withContext(Dispatchers.Main) { onComplete(true) }
                } catch (e: Exception) {
                    Log.e("SlmParserEngine", "GPU initialization failed, falling back to CPU", e)
                    try {
                        val cpuConfig = EngineConfig(
                            modelPath = modelFile.absolutePath,
                            backend = Backend.CPU(),
                            cacheDir = context.cacheDir.path
                        )
                        val newEngine = Engine(cpuConfig)
                        newEngine.initialize()
                        engine = newEngine

                        val systemInstruction = SYSTEM_PROMPT
                        conversation = newEngine.createConversation(
                            ConversationConfig(systemInstruction = Contents.of(systemInstruction))
                        )
                        isReady = true
                        Log.d("SlmParserEngine", "LiteRT-LM Engine initialized successfully on CPU")
                        withContext(Dispatchers.Main) { onComplete(true) }
                    } catch (ex: Exception) {
                        Log.e("SlmParserEngine", "Failed to initialize LiteRT-LM Engine", ex)
                        releaseInternal()
                        withContext(Dispatchers.Main) { onComplete(false) }
                    }
                }
            }
        }
    }

    fun parseQueryAsync(query: String, onResult: (AyahTarget?) -> Unit) {
        scope.launch {
            val resultTarget = mutex.withLock {
                val currentEngine = engine
                if (!isReady || currentEngine == null) {
                    return@withLock null
                }
                try {
                    val startTime = System.currentTimeMillis()
                    // Single-turn conversation per query prevents prompt history accumulation latency
                    val conv = currentEngine.createConversation(
                        ConversationConfig(
                            systemInstruction = Contents.of(SYSTEM_PROMPT),
                            samplerConfig = SamplerConfig(
                                topK = 1,
                                topP = 0.9,
                                temperature = 0.1
                            )
                        )
                    )
                    val prompt = "User query: \"$query\"\nExtract Quran reference JSON."
                    val reply = conv.sendMessage(prompt).toString().trim()
                    try { conv.close() } catch (_: Exception) {}
                    val elapsed = System.currentTimeMillis() - startTime
                    Log.d("SlmParserEngine", "SLM reply in ${elapsed}ms for '$query': $reply")
                    Log.i("SLM_JSON", reply)
                    parseJsonReply(reply)
                } catch (e: Exception) {
                    Log.e("SlmParserEngine", "Error parsing SLM query", e)
                    null
                }
            }
            withContext(Dispatchers.Main) {
                onResult(resultTarget)
            }
        }
    }

    private fun parseJsonReply(replyText: String): AyahTarget? {
        try {
            val start = replyText.indexOf('{')
            val end = replyText.lastIndexOf('}')
            if (start == -1 || end == -1 || end <= start) return null
            val jsonStr = replyText.substring(start, end + 1)
            val json = JSONObject(jsonStr)

            var surah = json.optInt("surah", -1)
            val ayah = json.optInt("ayah", -1)
            val word = json.optInt("word", -1)
            val byWord = if (json.has("byWord")) json.optBoolean("byWord") else null

            if (surah !in 1..114) {
                val surahStr = json.optString("surah_name", "").ifEmpty { json.optString("surah", "") }
                if (surahStr.isNotBlank()) {
                    Quran.getMostSimilar(surahStr)?.let {
                        surah = it.id
                    }
                }
            }

            if (surah in 1..114 && ayah >= 1) {
                return AyahTarget(surah, ayah, word, byWord)
            }
        } catch (e: Exception) {
            Log.w("SlmParserEngine", "Failed to parse JSON reply: $replyText", e)
        }
        return null
    }

    private fun releaseInternal() {
        isReady = false
        try {
            conversation?.close()
        } catch (_: Exception) {}
        conversation = null

        try {
            engine?.close()
        } catch (_: Exception) {}
        engine = null
    }

    fun release() {
        scope.launch {
            mutex.withLock {
                releaseInternal()
            }
            executor.shutdown()
        }
    }
}
