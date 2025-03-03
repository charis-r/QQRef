package com.michrohm.qqref.quran

import android.content.Context
import java.io.IOException
import java.util.*
import kotlin.math.max
import kotlin.math.min

class Quran(private var dbHelper: DatabaseHelper) {

    companion object {
        const val SURAH_COUNT = 114
        private var suratInfos: SuratInfos? = null
        var bookmarksList = Bookmarks(ArrayList())
        private const val BOOKMARKFILE = "bookmarks.json"
        private lateinit var quran: Quran

        fun init(dbHelper: DatabaseHelper) {
            quran = Quran(dbHelper)
            loadSuratInfos()
        }

        fun getNamaSurat(no: Int): String {
            return suratInfos!!.data[no - 1].suratname
        }

        fun findSimilarity(x: String?, y: String?): Double {
            require(!(x == null || y == null)) { "Strings should not be null" }

            val maxLength = max(x.length, y.length)
            return if (maxLength > 0) {
                (maxLength * 1.0 - getLevenshteinDistance(x, y)) / maxLength * 1.0
            } else 1.0
        }

        fun addBookmark(bookmark: Bookmark): Boolean {
            val ayat = bookmark.ayat
            if (bookmarksList.data.find { i ->
                    (i.ayat.surahid == ayat.surahid && i.ayat.ayahnumber == ayat.ayahnumber)
                } != null) {
                return false
            }
            bookmarksList.data.add(bookmark)
            saveBookmarks()
            return true
        }

        private fun saveBookmarks() {
            val bookmarksStr = Bookmarks.toJson(bookmarksList)
            quran.dbHelper.context.openFileOutput(BOOKMARKFILE, Context.MODE_PRIVATE).use {
                it.write(bookmarksStr.toByteArray())
            }
        }

        fun clearBookmarks() {
            bookmarksList.data.clear()
            saveBookmarks()
        }

        fun deleteBookmark(ayat: Ayat) {
            val bm = bookmarksList.data.find { x ->
                x.ayat.surahid == ayat.surahid && x.ayat.ayahnumber == ayat.ayahnumber
            }
            bookmarksList.data.remove(bm)
            saveBookmarks()
        }

        fun editBookmark(bm: Bookmark): Boolean {
            val theBm = bookmarksList.data.find { x ->
                x.ayat.surahid == bm.ayat.surahid && x.ayat.ayahnumber == bm.ayat.ayahnumber
            }
            if (theBm != null) {
                theBm.description = bm.description
                saveBookmarks()
                return true
            }
            return false
        }

        fun isBookmarksBlank(): Boolean {
            return bookmarksList.data.isEmpty()
        }

        private fun initBookmarks() {
            bookmarksList = Bookmarks(ArrayList())
        }

        fun loadBookmarks() {
            try {
                val bookmarksStr = quran.dbHelper.context.openFileInput(BOOKMARKFILE)
                    .bufferedReader().readText()
                bookmarksList = Bookmarks.fromJson(bookmarksStr)
                return
            } catch (ex: Exception) {
                initBookmarks()
                println(ex.message)
                return
            }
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

        private fun loadSuratInfos() {
            if (suratInfos == null) {
                suratInfos = quran.dbHelper.getSuratInfos()
            }

//            val db = createDb(quran.dbHelper.context)
//            runBlocking {
//                CoroutineScope(Dispatchers.IO).launch {
//                    if (db.suratInfoDao().count() == 0) {
//                        db.suratInfoDao().insert(suratInfos!!.data)
//                    }
//                }
//            }
        }

        fun loadAyahsList(query: String, isbw: Boolean): ArrayList<Ayat> {
            val aList = ArrayList<Ayat>()

            val str = query.replace(" ", "").lowercase()
            val slist = str.split(";")

            for (s in slist) aList.addAll(processSurat(s, isbw))
            return aList
        }

        fun getSuratInfo(idx: Int): SuratInfo {
            if (suratInfos == null) throw Exception("SuratInfos belum di load")
            return suratInfos!!.data[idx]
        }


        fun getRootWord(qry: String): RootWord? {
            val rw = quran.dbHelper.getRootWord(qry)
            return rw
        }

        fun getGeneralMeaning(wordsRoot: String?): String {
            val rootWord = getRootWord(wordsRoot.toString().trim())
            return rootWord?.generalmeaningid.toString()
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
                val akoma = sAyat.split(",")
                for (a in akoma) {
                    val arange = a.split("-")
                    var r1: Int = 0
                    var r2: Int = 0
                    if (arange.count() > 1) {
                        r1 = arange[0].toInt()
                        r2 = arange[1].toInt()
                    } else {
                        r1 = arange[0].toInt()
                        r2 = r1
                    }
                    var afound: List<Ayat> =
                        quran.dbHelper.queryAyat(noSurat, r1, r2, isbw)
                    aList.addAll(afound)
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
                val sim = findSimilarity(namaSurat, s.suratname.lowercase(Locale.getDefault()))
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

    }
}