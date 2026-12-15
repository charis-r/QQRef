package com.michrohm.qqref.quran.slm

import android.content.Context
import android.util.Log
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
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

                    val systemInstruction = "You are a Quran reference parser. Extract Quran reference into JSON format: {\"surah\": integer 1-114 or surah name, \"ayah\": integer, \"word\": integer (-1 if none), \"byWord\": boolean}. Reply with ONLY valid JSON."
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

                        val systemInstruction = "You are a Quran reference parser. Extract Quran reference into JSON format: {\"surah\": integer 1-114 or surah name, \"ayah\": integer, \"word\": integer (-1 if none), \"byWord\": boolean}. Reply with ONLY valid JSON."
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
                if (!isReady || conversation == null) {
                    return@withLock null
                }
                try {
                    val prompt = "User input: \"$query\"\nExtract Quran reference JSON: {\"surah\": integer 1-114 or surah name, \"ayah\": integer, \"word\": integer (-1 if none), \"byWord\": boolean}. Example: 'al baqarah 183' -> {\"surah\": 2, \"ayah\": 183, \"byWord\": false}. Reply ONLY with JSON."
                    val reply = conversation!!.sendMessage(prompt).toString().trim()
                    Log.d("SlmParserEngine", "SLM reply for '$query': $reply")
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
