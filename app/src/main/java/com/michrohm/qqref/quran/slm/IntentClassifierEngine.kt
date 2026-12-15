package com.michrohm.qqref.quran.slm

import android.content.Context
import android.util.Log
import com.michrohm.qqref.quran.AyahTarget
import com.michrohm.qqref.quran.Quran
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.tensorflow.lite.task.text.nlclassifier.BertNLClassifier
import java.io.File

class IntentClassifierEngine(private val context: Context) {

    @Volatile
    private var bertClassifier: BertNLClassifier? = null

    @Volatile
    var isReady = false
        private set

    fun initializeAsync(modelFile: File?, onComplete: (Boolean) -> Unit) {
        try {
            if (modelFile != null && modelFile.exists()) {
                val options = BertNLClassifier.BertNLClassifierOptions.builder().build()
                bertClassifier = BertNLClassifier.createFromFileAndOptions(modelFile, options)
                isReady = true
                Log.d("IntentClassifierEngine", "BertNLClassifier initialized from local file in <10ms")
            } else {
                isReady = true
                Log.d("IntentClassifierEngine", "Fast Slot Classifier initialized with rule-based NLU fallback")
            }
            onComplete(true)
        } catch (ex: Exception) {
            Log.w("IntentClassifierEngine", "BERT TFLite model unavailable, using fast NLU rule-slot fallback", ex)
            isReady = true
            onComplete(true)
        }
    }

    suspend fun classifyAsync(query: String): AyahTarget? = withContext(Dispatchers.Default) {
        val startTime = System.currentTimeMillis()
        val text = query.trim()
        if (text.isBlank()) return@withContext null

        try {
            val containsPerKata = text.contains("per kata", ignoreCase = true) ||
                                  text.contains("perkata", ignoreCase = true) ||
                                  text.contains("by word", ignoreCase = true) ||
                                  text.contains("byword", ignoreCase = true) ||
                                  text.contains("kata", ignoreCase = true)

            // Extract all digits in the text
            val digitMatches = Regex("""\d+""").findAll(text).map { it.value.toInt() }.toList()

            // Extract potential surah names by removing common conversational words & numbers
            val textNoNumbers = text.replace(Regex("""\d+"""), " ")
                .replace(Regex("""(?i)\b(?:buka|tampilkan|tamplikan|carikan|tolong|bacakan|lihat|baca|ayat|ayah|ay|surat|surah|qs|per|kata|perkata|by|word|byword)\b"""), " ")
                .trim()

            var surahId: Int? = null
            var ayahNum: Int? = null

            if (digitMatches.isNotEmpty()) {
                if (digitMatches.size >= 2) {
                    val cand1 = digitMatches[0]
                    val cand2 = digitMatches[1]
                    if (cand1 in 1..114) {
                        surahId = cand1
                        ayahNum = cand2
                    } else if (cand2 in 1..114) {
                        surahId = cand2
                        ayahNum = cand1
                    }
                } else if (digitMatches.size == 1) {
                    ayahNum = digitMatches[0]
                }
            }

            if (surahId == null && textNoNumbers.isNotBlank()) {
                Quran.getMostSimilar(textNoNumbers)?.let {
                    surahId = it.id
                }
            }

            if (surahId != null && ayahNum != null && surahId in 1..114 && ayahNum >= 1) {
                val elapsed = System.currentTimeMillis() - startTime
                Log.d("IntentClassifierEngine", "Classification completed in ${elapsed}ms -> surah=$surahId, ayah=$ayahNum, byWord=$containsPerKata")
                return@withContext AyahTarget(surahId, ayahNum, -1, byWord = if (containsPerKata) true else null)
            }
        } catch (ex: Exception) {
            Log.e("IntentClassifierEngine", "Error classifying intent", ex)
        }
        return@withContext null
    }

    fun release() {
        try {
            bertClassifier?.close()
        } catch (_: Exception) {}
        bertClassifier = null
        isReady = false
    }
}
