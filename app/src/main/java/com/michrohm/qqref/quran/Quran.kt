package com.michrohm.qqref.quran

import android.content.Context
import android.content.res.AssetManager
import kotlinx.coroutines.CoroutineScope
import java.io.IOException
import java.util.*
import kotlin.math.max
import kotlin.math.min

class Quran private constructor() {

    companion object {
        const val SURAH_COUNT = 114
        private var suratInfos: SuratInfos? = null
        private var rootWords: List<RootWord>? = null
        var words = mutableListOf<Word>()

        var bookmarksList = Bookmarks(ArrayList())
        private const val BOOKMARKFILE = "bookmarks.json"
        private lateinit var assets: AssetManager

        val quran = Quran()

        fun init(context: Context) {
            assets = context.assets
        }

        fun getNamaSurat(no: Int): String {
            return suratInfos!!.data[no - 1].suratName
        }

        fun loadNamaSurats() {
            if (suratInfos == null) {
                val jsonString =
                    assets.open("daftar_surat.json").bufferedReader().use { it.readText() }
                suratInfos = SuratInfos.fromJson(jsonString)
            }
        }

        fun loadSuratInfos(context: Context){
            if (suratInfos == null) {
                suratInfos = DatabaseHelper.getSuratInfos(context)
            }
        }

        fun loadAyahsList(query: String, isbw: Boolean): ArrayList<Ayat> {
            val aList = ArrayList<Ayat>()

            val str = query.replace(" ", "").lowercase()
            val slist = str.split(";")

            for (s in slist) aList.addAll(processSurat(s, isbw))
            return aList
        }

        private fun loadWords(): List<Word> {
            if (words.count() == 0) {
                words = ArrayList<Word>()
                for (i in 1..114) {
                    val jsonString =
                        assets.open("${i}a.json").bufferedReader().use { it.readText() }
                    val ayats = Ayats.fromJson(jsonString)
                    for (a in ayats.data) {
                        words.addAll(a.words)
                    }
                }
            }
            return words
        }

//        fun loadRootWords(context: Context) {
//            if (rootWords == null) {
//                val jsonString =
//                    assets.open("quranRoots2.json").bufferedReader().use { it.readText() }
//                rootWords = RootWord.fromJson(jsonString)
//                rootWords = DatabaseHelper.getRootWords(context)
//            }
//        }

        fun getSuratInfo(idx: Int): SuratInfo {
            if(suratInfos == null){
                loadNamaSurats()
            }
            return suratInfos!!.data[idx]
        }

        data class SurahAyatWord(val suraID: Int, val verseNumber: Int, val wordPosition: Int)

        fun getWords(aList: List<String>): MutableList<Word> {
            var words = mutableListOf<Word>()
            val suratAyatMap = mutableMapOf<Int, MutableList<SurahAyatWord>>()
            for (a in aList) {
                val sp = a.split(":")
                val suratId = sp[0].toInt()
                if (!suratAyatMap.containsKey(suratId)) {
                    suratAyatMap[suratId] = mutableListOf<SurahAyatWord>()
                }
                suratAyatMap[suratId]?.add(SurahAyatWord(suratId, sp[1].toInt(), sp[2].toInt()))
            }
            for (s in suratAyatMap.keys) {
                val jsonString =
                    assets.open("${s}a.json").bufferedReader().use { it.readText() }
                val ayats = Ayats.fromJson(jsonString)
                for (a in suratAyatMap[s]!!) {
                    val word = ayats.data[a.verseNumber - 1].words[a.wordPosition - 1]
                    words.add(word)
                }
            }
            return words
        }

        fun getRootWord(context: Context, qry: String): RootWord? {
            //val rootWord = rootWords.orEmpty().find { it.rootLetters!!.trim() == qry.trim() }
            val rw = DatabaseHelper.getRootWord(context,qry)
            //rw.occurences = DatabaseHelper.getOccurences(context, rw.id)
            return rw
        }

        fun getGeneralMeaning(context:Context,wordsRoot: String?): String {
            val rootWord = getRootWord(context,wordsRoot.toString().trim())
            return rootWord?.generalMeaningId.toString()
        }

        private fun processSurat(s: String, isbw: Boolean): List<Ayat> {
            val aList = ArrayList<Ayat>()
            val end = s.indexOf(':')
            val sStr = s.substring(0, end)
            val sAyat = s.substring(end + 1)
            val noSurat: Int

            if (sStr[0].isLetter()) {
                val surahInfo = getMostSimilar(sStr)

                if (surahInfo != null) noSurat = surahInfo.id
                else throw Exception("Nama surat $sStr tidak ditemukan")
            } else {
                noSurat = sStr.toInt()
                if (noSurat < 1 || noSurat > 114)
                    throw Exception("Nomor surat $sStr. Nomor surat harus antara 1- 114")
            }

            try {
                val jsonString =
                    assets.open("${noSurat}a.json").bufferedReader().use { it.readText() }
                val ayats = Ayats.fromJson(jsonString)
                if (isbw) {
                    for (a in ayats.data) {
                        a.ayaText = ""
                    }
                } else {
                    for (a in ayats.data) {
                        a.words.clear()
                    }
                }
                val akoma = sAyat.split(",")
                for (a in akoma) {
                    val arange = a.split("-")
                    if (arange.count() > 1) {
                        val r1 = arange[0].toInt()
                        val r2 = arange[1].toInt()
                        for (r in r1..r2) aList.add(ayats.data[r - 1])
                    } else aList.add(ayats.data[a.toInt() - 1])
                }
            } catch (ioException: IOException) {
                ioException.printStackTrace()
            }
            return aList
        }

        fun getMostSimilar(nmSrt: String): SuratInfo? {
            val namaSurat = nmSrt.lowercase(Locale.getDefault())
            var similarity = 0.0
            var suratInfo: SuratInfo? = null
            for (s in suratInfos!!.data) {
                val sim = findSimilarity(namaSurat, s.suratName.lowercase(Locale.getDefault()))
                if (sim > similarity) {
                    similarity = sim
                    suratInfo = s
                }
            }
            return if (similarity >= 0.6) {
                suratInfo
            } else {
                null
            }
        }

        private fun getLevenshteinDistance(x: String, y: String): Int {
            val m = x.length
            val n = y.length
            val t = Array(m + 1) { IntArray(n + 1) }
            for (i in 1..m) {
                t[i][0] = i
            }
            for (j in 1..n) {
                t[0][j] = j
            }
            var cost: Int
            for (i in 1..m) {
                for (j in 1..n) {
                    cost = if (x[i - 1] == y[j - 1]) 0 else 1
                    t[i][j] = min(
                        min(t[i - 1][j] + 1, t[i][j - 1] + 1),
                        t[i - 1][j - 1] + cost
                    )
                }
            }
            return t[m][n]
        }

        fun findSimilarity(x: String?, y: String?): Double {
            require(!(x == null || y == null)) { "Strings should not be null" }

            val maxLength = max(x.length, y.length)
            return if (maxLength > 0) {
                (maxLength * 1.0 - getLevenshteinDistance(x, y)) / maxLength * 1.0
            } else 1.0
        }

        fun isBookmarksBlank(): Boolean {
            return bookmarksList.data.isEmpty()
        }

        private fun initBookmarks() {
            bookmarksList = Bookmarks(ArrayList())
        }

        fun loadBookmarks(context: Context) {
            try {
                val bookmarksStr = context.openFileInput(BOOKMARKFILE).bufferedReader().readText()
                bookmarksList = Bookmarks.fromJson(bookmarksStr)
                return
            } catch (ex: Exception) {
                initBookmarks()
                println(ex.message)
                return
            }
        }

        fun addBookmark(context: QuranActivity, bookmark: Bookmark): Boolean {
            val ayat = bookmark.ayat
            if (bookmarksList.data.find { i ->
                    (i.ayat.suraID == ayat.suraID && i.ayat.ayaNumber == ayat.ayaNumber)
                } != null) {
                return false
            }
            bookmarksList.data.add(bookmark)
            saveBookmarks(context)
            return true
        }

        private fun saveBookmarks(context: QuranActivity) {
            val bookmarksStr = Bookmarks.toJson(bookmarksList)
            context.openFileOutput(BOOKMARKFILE, Context.MODE_PRIVATE).use {
                it.write(bookmarksStr.toByteArray())
            }
        }


        fun clearBookmarks(context: QuranActivity) {
            bookmarksList.data.clear()
            saveBookmarks(context)
        }

        fun deleteBookmark(context: QuranActivity, ayat: Ayat) {
            val bm = bookmarksList.data.find { x ->
                x.ayat.suraID == ayat.suraID && x.ayat.ayaNumber == ayat.ayaNumber
            }
            bookmarksList.data.remove(bm)
            saveBookmarks(context)
        }

        fun editBookmark(context: QuranActivity, bm: Bookmark): Boolean {
            val theBm = bookmarksList.data.find { x ->
                x.ayat.suraID == bm.ayat.suraID && x.ayat.ayaNumber == bm.ayat.ayaNumber
            }
            if (theBm != null) {
                theBm.description = bm.description
                saveBookmarks(context)
                return true
            }
            return false
        }

        fun lattoarnum(no: Int): String {
            val numbers = "۰۱۲۳۴۵۶۷۸۹"
            var anum = ""
            val latnum = no.toString()
            for (n in latnum) {
                val i = n.code - '0'.code
                anum += numbers[i].toString()
            }
            return anum
        }

    }
}