package com.michrohm.qqref

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.michrohm.qqref.ui.MainScreen
import com.michrohm.qqref.ui.QuranViewModel
import com.michrohm.qqref.ui.theme.QQRefTheme

private data class ParsedRef(val surahId: Int, val ayahNum: Int, val wordNum: Int = -1, val endAyahNum: Int = -1)

private fun formatStandardQuery(ref: ParsedRef): String {
    return if (ref.wordNum != -1) {
        "${ref.surahId}:${ref.ayahNum}:${ref.wordNum}"
    } else if (ref.endAyahNum != -1 && ref.endAyahNum > ref.ayahNum) {
        "${ref.surahId}:${ref.ayahNum}-${ref.endAyahNum}"
    } else {
        "${ref.surahId}:${ref.ayahNum}"
    }
}

class MainActivity : ComponentActivity() {

    private val quranViewModel: QuranViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        Log.d("QQRefIntent", "onCreate intent: action=${intent?.action}, isColdStart=true")

        if (savedInstanceState == null) {
            handleIncomingIntent(intent, isColdStart = true)
        }

        setContent {
            QQRefTheme {
                MainScreen(quranViewModel = quranViewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        Log.d("QQRefIntent", "onNewIntent intent: action=${intent.action}")
        handleIncomingIntent(intent, isColdStart = false)
    }

    private fun handleIncomingIntent(intent: Intent?, isColdStart: Boolean) {
        if (intent == null) return
        if ((intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) {
            Log.d("QQRefIntent", "Ignoring intent launched from history")
            return
        }

        val action = intent.action
        val isFromShare = Intent.ACTION_SEND == action || Intent.ACTION_PROCESS_TEXT == action

        var rawText: String? = null
        if (Intent.ACTION_SEND == action && intent.type?.startsWith("text/") == true) {
            rawText = intent.getStringExtra(Intent.EXTRA_TEXT)
        } else if (Intent.ACTION_PROCESS_TEXT == action) {
            rawText = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
        } else if (intent.hasExtra("qry")) {
            rawText = intent.getStringExtra("qry")
        }

        Log.d("QQRefIntent", "handleIncomingIntent: action=$action, rawText='$rawText'")

        if (rawText.isNullOrBlank()) return

        // Clear consumed share/process-text intent so Recents or recreation won't replay it
        if (isFromShare) {
            setIntent(Intent(this, MainActivity::class.java))
        }

        val ref = parseReference(rawText, this)
        Log.d("QQRefIntent", "parseReference result: $ref")

        if (ref == null) {
            if (isFromShare) {
                Toast.makeText(
                    this,
                    "Teks tidak memuat referensi ayat (contoh: 4:56 atau An-Nisa:56)",
                    Toast.LENGTH_SHORT
                ).show()
                if (isColdStart) finish()
            }
            return
        }

        val formattedQuery = formatStandardQuery(ref)
        Log.d("QQRefIntent", "formattedQuery: '$formattedQuery'")

        val isByWord = (ref.wordNum != -1) || intent.hasExtra("qry")

        quranViewModel.updateTargetData(
            surahId = ref.surahId,
            ayahNumber = ref.ayahNum,
            wordId = ref.wordNum,
            isPerKata = isByWord
        )

        quranViewModel.searchAyat(formattedQuery)
    }

    private fun parseReference(text: String, context: Context): ParsedRef? {
        val clean = text.trim()
        val quran = Quran.getInstance(context)
        val reservedKeywords = setOf("ayat", "ayah", "ay", "surat", "surah", "qs")

        // 0. Matches Range Formats: "Al-mu'minun:12-13", "Al-Baqarah 183-185", "Surah 11:4-5", "11:4-5", "4/56-60"
        val nameRangePattern = Regex("""(?i)(?:QS\.?|Surah?|Surat)?\s*([a-zA-Z'\u2019\u2018\u02BE\u02BF`\s-]{2,30}|\d{1,3})\s*(?:[\(\[\{\u06FD\u00AB]\s*(\d{1,3})\s*[\)\]\}\u06FE\u00BB])?\s*[:/]?\s*(\d{1,3})\s*[-–—~]\s*(\d{1,3})(?:\s*[:/]\s*(\d{1,6}))?\b""")
        val nameRangeMatch = nameRangePattern.find(clean)
        if (nameRangeMatch != null) {
            var surahCand = nameRangeMatch.groupValues[1].trim()
            surahCand = surahCand.replace(Regex("""(?i)^(?:QS\.?|Surah?|Surat)\s+"""), "").trim()
            val bracketNum = nameRangeMatch.groupValues[2].toIntOrNull()
            val a1 = nameRangeMatch.groupValues[3].toIntOrNull() ?: return null
            val a2 = nameRangeMatch.groupValues[4].toIntOrNull() ?: return null
            val w = nameRangeMatch.groupValues[5].toIntOrNull() ?: -1

            val surahId = bracketNum ?: if (surahCand.all { it.isDigit() }) {
                surahCand.toIntOrNull()
            } else if (surahCand.lowercase() !in reservedKeywords) {
                quran.getMostSimilarSurah(surahCand)?.id
            } else null

            if (surahId != null && surahId in 1..114) {
                return ParsedRef(surahId, a1, w, endAyahNum = a2)
            }
        }

        // 1. Matches dual format: "Al-Baqarah [2]: 255", "Al-Baqarah (2) : 255", "QS. Al-Baqarah [2] 255"
        val dualPattern1 = Regex("""(?i)\b([a-zA-Z'\-\s]{2,30})\s*[\(\[\{\u06FD\u00AB]\s*(\d{1,3})\s*[\)\]\}\u06FE\u00BB]\s*[:/]?\s*(\d{1,3})(?:\s*[:/]\s*(\d{1,3}))?\b""")
        val dualMatch1 = dualPattern1.find(clean)
        if (dualMatch1 != null) {
            val numFromBrackets = dualMatch1.groupValues[2].toIntOrNull()
            val a = dualMatch1.groupValues[3].toIntOrNull() ?: return null
            val w = dualMatch1.groupValues[4].toIntOrNull() ?: -1
            if (numFromBrackets != null && numFromBrackets in 1..114) {
                return ParsedRef(numFromBrackets, a, w)
            }
        }

        // 2. Matches dual format reversed: "[2] Al-Baqarah : 255", "(2) Al-Baqarah: 255"
        val dualPattern2 = Regex("""(?i)[\(\[\{\u06FD\u00AB]\s*(\d{1,3})\s*[\)\]\}\u06FE\u00BB]\s*([a-zA-Z'\-\s]{2,30})\s*[:/]?\s*(\d{1,3})(?:\s*[:/]\s*(\d{1,3}))?\b""")
        val dualMatch2 = dualPattern2.find(clean)
        if (dualMatch2 != null) {
            val numFromBrackets = dualMatch2.groupValues[1].toIntOrNull()
            val a = dualMatch2.groupValues[3].toIntOrNull() ?: return null
            val w = dualMatch2.groupValues[4].toIntOrNull() ?: -1
            if (numFromBrackets != null && numFromBrackets in 1..114) {
                return ParsedRef(numFromBrackets, a, w)
            }
        }

        // 3. Matches numeric surah ID: "4:56", "(4:56)", "[ 4 : 56 ]", "{ 4 : 56 : 2 }", "4/56"
        val numPattern = Regex("""(?i)\b(\d{1,3})\s*[:/]\s*(\d{1,3})(?:\s*[:/]\s*(\d{1,3}))?\b""")
        val numMatch = numPattern.find(clean)
        if (numMatch != null) {
            val s = numMatch.groupValues[1].toIntOrNull() ?: return null
            val a = numMatch.groupValues[2].toIntOrNull() ?: return null
            val w = numMatch.groupValues[3].toIntOrNull() ?: -1
            if (s in 1..114) return ParsedRef(s, a, w)
        }

        // 4. Matches surah name: "An-Nisa:56", "Al-Baqarah 2:255", "( Ali Imran : 56 )", "QS. Nisa : 56"
        val namePattern = Regex("""(?i)\b([a-zA-Z'\-\s]{2,30})\s*[:/]?\s*(?:(\d{1,3})\s*[:/]\s*)?(\d{1,3})(?:\s*[:/]\s*(\d{1,3}))?\b""")
        val nameMatch = namePattern.find(clean)
        if (nameMatch != null) {
            var surahCand = nameMatch.groupValues[1].trim()
            surahCand = surahCand.replace(Regex("""(?i)^(?:QS\.?|Surah?|Surat)\s+"""), "").trim()

            val surahInfo = quran.getMostSimilarSurah(surahCand)
            val optionalEmbeddedSurahNum = nameMatch.groupValues[2].toIntOrNull()
            val a = nameMatch.groupValues[3].toIntOrNull() ?: return null
            val w = nameMatch.groupValues[4].toIntOrNull() ?: -1

            val finalSurahId = optionalEmbeddedSurahNum ?: surahInfo?.id
            if (finalSurahId != null && finalSurahId in 1..114) {
                return ParsedRef(finalSurahId, a, w)
            }
        }

        return null
    }
}
