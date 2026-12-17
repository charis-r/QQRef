package com.michrohm.qqref.quran

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.MenuItem
import android.widget.AdapterView
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.viewpager.widget.ViewPager
import com.google.android.material.tabs.TabLayout
import com.michrohm.qqref.CrashHandler
import com.michrohm.qqref.R
import com.michrohm.qqref.databinding.ActivityQuranBinding
import com.michrohm.qqref.quran.ui.SectionsPagerAdapter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class QuranActivity : AppCompatActivity() {

    private lateinit var binding: ActivityQuranBinding
    private val vm: QuranViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityQuranBinding.inflate(layoutInflater)

        Thread.setDefaultUncaughtExceptionHandler(CrashHandler())

        setContentView(binding.root)

        val sectionsPagerAdapter = SectionsPagerAdapter(this, supportFragmentManager)
        val viewPager: ViewPager = binding.viewPager
        viewPager.adapter = sectionsPagerAdapter
        viewPager.offscreenPageLimit = 3
        val tabs: TabLayout = binding.tabs
        tabs.setupWithViewPager(viewPager)

        binding.imageView5.setOnClickListener {
            try {
                this.showAboutDlg()
            } catch (ex: Exception) {
                Toast.makeText(
                    this,
                    ex.message,
                    Toast.LENGTH_LONG
                ).show()
            }
        }
        CoroutineScope(Dispatchers.IO).launch {
            Quran.loadRootWords()
        }

        // Fragments ask for a tab through the ViewModel; only the activity owns the pager.
        lifecycleScope.launch {
            vm.tabRequests.collect { binding.viewPager.currentItem = it }
        }

        // Process incoming shared text or deep link
        if (savedInstanceState == null) {
            handleIncomingIntent(intent)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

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

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return

        val isFromShare = Intent.ACTION_SEND == intent.action || Intent.ACTION_PROCESS_TEXT == intent.action

        var rawText: String? = null
        if (Intent.ACTION_SEND == intent.action && intent.type?.startsWith("text/") == true) {
            rawText = intent.getStringExtra(Intent.EXTRA_TEXT)
        } else if (Intent.ACTION_PROCESS_TEXT == intent.action && intent.type?.startsWith("text/") == true) {
            rawText = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
        } else if (intent.hasExtra("qry")) {
            rawText = intent.getStringExtra("qry")
        }

        if (rawText.isNullOrBlank()) return

        val ref = parseReference(rawText)
        android.util.Log.d("QuranActivity", "rawText='$rawText' -> parsedRef=$ref")

        if (ref == null) {
            if (isFromShare) {
                Toast.makeText(this, "Teks tidak memuat referensi ayat (contoh: 4:56 atau An-Nisa:56)", Toast.LENGTH_SHORT).show()
                if (isTaskRoot) finish()
            }
            return
        }

        val formattedQuery = formatStandardQuery(ref)
        val isByWord = (ref.wordNum != -1) || intent.hasExtra("qry")

        // 1. Prepare target data for Surat tab
        vm.updateTargetData(AyahTarget(ref.surahId, ref.ayahNum, ref.wordNum, byWord = if (isByWord) true else null))

        // 2. Feed formatted query to Pilih Ayat search box AND select TAB_AYAT (Tab 2)!
        vm.searchAyat(formattedQuery)
    }

    private fun parseReference(text: String): ParsedRef? {
        val clean = text.replace("''", "'").replace("’", "'").replace("‘", "'").replace("`", "'").trim()
        val reservedKeywords = setOf("ayat", "ayah", "ay", "surat", "surah", "qs")

        // 0. Matches Range Formats with Surah Name or Surah ID:
        // "Al-mu'minun:12-13", "Al-Baqarah 183-185", "Surah 11:4-5", "11:4-5", "4/56-60"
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
                Quran.getMostSimilar(surahCand)?.id
            } else null

            if (surahId != null && surahId in 1..114) {
                return ParsedRef(surahId, a1, w, endAyahNum = a2)
            }
        }

        // 1. Matches explicit word references with various separators like "·", "•", "-", "|", ":", "/":
        // "Al-Baqarah · Ayat 30", "Surat Al-Baqarah Ayat 30", "QS. Al-An'am Ayat 165", "Surah 2 Ayah 30", "QS Al-Baqarah, Ayat 30:2"
        val wordPattern = Regex("""(?i)(?:QS\.?|Surah?|Surat)?\s*([a-zA-Z'\u2019\u2018\u02BE\u02BF`\s-]{2,30}|\d{1,3})\s*(?:[\(\[\{\u06FD\u00AB]\s*(\d{1,3})\s*[\)\]\}\u06FE\u00BB])?\s*[,.:/·•|\s~–—-]*\b(?:Ayat|Ayah|Ay)\b\s*[,.:/·•|\s~–—-]*\s*(\d{1,3})(?:\s*[:/]\s*(\d{1,6}))?\b""")
        val wordMatch = wordPattern.find(clean)
        if (wordMatch != null) {
            var surahCand = wordMatch.groupValues[1].trim()
            surahCand = surahCand.replace(Regex("""(?i)^(?:QS\.?|Surah?|Surat)\s+"""), "").trim()
            val bracketNum = wordMatch.groupValues[2].toIntOrNull()
            val a = wordMatch.groupValues[3].toIntOrNull() ?: return null
            val w = wordMatch.groupValues[4].toIntOrNull() ?: -1

            val surahId = bracketNum ?: if (surahCand.all { it.isDigit() }) {
                surahCand.toIntOrNull()
            } else if (surahCand.lowercase() !in reservedKeywords) {
                Quran.getMostSimilar(surahCand)?.id
            } else null

            if (surahId != null && surahId in 1..114) {
                return ParsedRef(surahId, a, w)
            }
        }

        // 2. Matches dual format: "Al-Baqarah [2]: 255", "Al-Baqarah (2) : 255", "QS. Al-Baqarah [2] 255"
        val dualPattern1 = Regex("""(?i)\b([a-zA-Z'\u2019\u2018\u02BE\u02BF`\s-]{2,30})\s*[\(\[\{\u06FD\u00AB]\s*(\d{1,3})\s*[\)\]\}\u06FE\u00BB]\s*[:/]?\s*(\d{1,3})(?:\s*[:/]\s*(\d{1,6}))?\b""")
        val dualMatch1 = dualPattern1.find(clean)
        if (dualMatch1 != null) {
            val numFromBrackets = dualMatch1.groupValues[2].toIntOrNull()
            val a = dualMatch1.groupValues[3].toIntOrNull() ?: return null
            val w = dualMatch1.groupValues[4].toIntOrNull() ?: -1
            if (numFromBrackets != null && numFromBrackets in 1..114) {
                return ParsedRef(numFromBrackets, a, w)
            }
        }

        // 3. Matches dual format reversed: "[2] Al-Baqarah : 255", "(2) Al-Baqarah: 255"
        val dualPattern2 = Regex("""(?i)[\(\[\{\u06FD\u00AB]\s*(\d{1,3})\s*[\)\]\}\u06FE\u00BB]\s*([a-zA-Z'\u2019\u2018\u02BE\u02BF`\s-]{2,30})\s*[:/]?\s*(\d{1,3})(?:\s*[:/]\s*(\d{1,6}))?\b""")
        val dualMatch2 = dualPattern2.find(clean)
        if (dualMatch2 != null) {
            val numFromBrackets = dualMatch2.groupValues[1].toIntOrNull()
            val a = dualMatch2.groupValues[3].toIntOrNull() ?: return null
            val w = dualMatch2.groupValues[4].toIntOrNull() ?: -1
            if (numFromBrackets != null && numFromBrackets in 1..114) {
                return ParsedRef(numFromBrackets, a, w)
            }
        }

        // 4. Matches numeric surah ID: "4:56", "(4:56)", "[ 4 : 56 ]", "{ 4 : 56 : 2 }", "4/56"
        val numPattern = Regex("""(?i)\b(\d{1,3})\s*[:/]\s*(\d{1,3})(?:\s*[:/]\s*(\d{1,6}))?\b""")
        val numMatch = numPattern.find(clean)
        if (numMatch != null) {
            val s = numMatch.groupValues[1].toIntOrNull() ?: return null
            val a = numMatch.groupValues[2].toIntOrNull() ?: return null
            val w = numMatch.groupValues[3].toIntOrNull() ?: -1
            if (s in 1..114) return ParsedRef(s, a, w)
        }

        // 5. Matches surah name: "An-Nisa:56", "Al-Baqarah 2:255", "( Ali Imran : 56 )", "[ Al-Baqarah : 255 ]", "QS. Nisa : 56"
        val namePattern = Regex("""(?i)\b([a-zA-Z'\u2019\u2018\u02BE\u02BF`\s-]{2,30})\s*[:/]?\s*(?:(\d{1,3})\s*[:/]\s*)?(\d{1,3})(?:\s*[:/]\s*(\d{1,6}))?\b""")
        val nameMatch = namePattern.find(clean)
        if (nameMatch != null) {
            var surahCand = nameMatch.groupValues[1].trim()
            // Strip prefix keywords like "QS.", "QS", "Surah", "Surat"
            surahCand = surahCand.replace(Regex("""(?i)^(?:QS\.?|Surah?|Surat)\s+"""), "").trim()

            if (surahCand.lowercase() in reservedKeywords) return null

            val surahInfo = Quran.getMostSimilar(surahCand)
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

    @SuppressLint("SetTextI18n")
    private fun showBookmarkDlg(ayat: Ayat) {
        val builder = AlertDialog.Builder(this)
        val inflater = layoutInflater
        val dialogLayout = inflater.inflate(R.layout.dialog_bookmark, null)
        val ayatText = dialogLayout.findViewById<TextView>(R.id.tvAyatBookmark)
        val descText = dialogLayout.findViewById<TextView>(R.id.etBookmarkDesc)
        ayatText.text = "${ayat.suraID}:${ayat.ayaNumber}"

        builder.setView(dialogLayout)
        builder.setPositiveButton("OK") { _, _ ->
            val bookmark = Bookmark(descText.text.toString(), ayat)
            if (Quran.addBookmark(bookmark)) {
                Toast.makeText(this, "Bookmark ditambahkan ", Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(this, "Bookmark sudah ada", Toast.LENGTH_LONG).show()
            }
            vm.bookmarksChanged()
        }
        builder.show()
    }

    @SuppressLint("SetTextI18n")
    fun showEditBookmarkDlg(bm: Bookmark) {
        val builder = AlertDialog.Builder(this)
        val inflater = layoutInflater
        val dialogLayout = inflater.inflate(R.layout.dialog_bookmark, null)
        val ayatText = dialogLayout.findViewById<TextView>(R.id.tvAyatBookmark)
        val descText = dialogLayout.findViewById<TextView>(R.id.etBookmarkDesc)
        ayatText.text = "${bm.ayat.suraID}:${bm.ayat.ayaNumber}"
        descText.text = bm.description

        builder.setView(dialogLayout)
        builder.setPositiveButton("OK") { _, _ ->
            val bookmark = Bookmark(descText.text.toString(), bm.ayat)
            if (Quran.editBookmark(bookmark)) {
                Toast.makeText(this, "Bookmark updated ", Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(this, "Bookmark sudah ada", Toast.LENGTH_LONG).show()
            }
            vm.bookmarksChanged()
        }
        builder.show()
    }

    private fun showAboutDlg() {
        val builder = AlertDialog.Builder(this)
        val inflater = layoutInflater
        val dialogLayout = inflater.inflate(R.layout.dialog_about, null)
        val versionText = dialogLayout.findViewById<TextView>(R.id.versionText)
        versionText.text = getString(R.string.versionText)

        val packageManager = this.packageManager
        val packageName = this.packageName
        val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
            packageManager.getPackageInfo(packageName, 0)
        }
        versionText.text = getString(R.string.versionWithNumber, packageInfo.versionName)

        builder.setView(dialogLayout)
        builder.show()
    }

    private fun copyAyatToClipboard(ayat: Ayat) {
        var arnum = ""
        if (ayat.ayaNumber > 0)
            arnum = "(${Quran.lattoarnum(ayat.ayaNumber)})"

        val txt = "${ayat.ayaText}${arnum}\r\n" +
                "${ayat.translationAyaText}\r\n" +
                "(${Quran.getNamaSurat(ayat.suraID)} ${ayat.suraID}:${ayat.ayaNumber})"
        val clipboardManager = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
        val clipData = ClipData.newPlainText("text", txt)
        clipboardManager.setPrimaryClip(clipData)
        Toast.makeText(this, "text copied to clipboard", Toast.LENGTH_LONG).show()
    }

    fun processItemSelected(listView: ListView, item: MenuItem): Boolean {
        val menuinfo = item.menuInfo as AdapterView.AdapterContextMenuInfo
        val selectpos = menuinfo.position //position in the adapter
        try {
            val ayat = listView.getItemAtPosition(selectpos) as Ayat

            if (item.itemId == R.id.miCopy) {
                copyAyatToClipboard(ayat)
                return true
            } else if (item.itemId == R.id.miBookmark) {
                showBookmarkDlg(ayat)
                return true
            }
        } catch (ex: Exception) {
            //Toast.makeText(this, ex.message, Toast.LENGTH_LONG).show()
            println(ex.message)
        }
        return false
    }

}
