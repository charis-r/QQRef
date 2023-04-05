package com.michrohm.qqtab

import android.content.Context
import android.content.res.AssetManager
import java.io.File
import java.io.IOException
import java.util.*
import kotlin.math.max
import kotlin.math.min

class Quran private constructor() {
    var suratInfos: SuratInfos? = null

    companion object {
        var bookMarks: String = ""
        const val bookmarkFile = "bookmarks.txt"

        val quran = Quran()

        fun getNamaSurat(no: Int): String {
            return quran.suratInfos!!.data[no - 1].suratName
        }

        fun loadNamaSurats(assets: AssetManager) {

            if (this.quran.suratInfos == null) {
                val jsonString =
                    assets.open("daftar_surat.json").bufferedReader().use { it.readText() }
                this.quran.suratInfos = SuratInfos.fromJson(jsonString)
            }
        }

        fun loadAyahsList(assets: AssetManager, query: String): ArrayList<Ayat> {
            val aList = ArrayList<Ayat>()

            val str = query.replace(" ", "").lowercase()
            val slist = str.split(";")

            for (s in slist) aList.addAll(processSurat(assets, s))
            return aList
        }

        private fun processSurat(assets: AssetManager, s: String): List<Ayat> {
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
                    assets.open("$noSurat.json").bufferedReader().use { it.readText() }
                val ayats = Ayats.fromJson(jsonString)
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
            for (s in quran.suratInfos!!.data) {
                val sim = findSimilarity(namaSurat, s.suratName.lowercase(Locale.getDefault()))
                if (sim > similarity) {
                    similarity = sim
                    suratInfo = s
                }
            }
            return if (similarity >= 0.6 && suratInfo != null) {
                suratInfo
            } else {
                null
            }
        }

        private fun getLevenshteinDistance(X: String, Y: String): Int {
            val m = X.length
            val n = Y.length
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
                    cost = if (X[i - 1] == Y[j - 1]) 0 else 1
                    t[i][j] = min(
                        min(t[i - 1][j] + 1, t[i][j - 1] + 1),
                        t[i - 1][j - 1] + cost
                    )
                }
            }
            return t[m][n]
        }

        private fun findSimilarity(x: String?, y: String?): Double {
            require(!(x == null || y == null)) { "Strings should not be null" }

            val maxLength = max(x.length, y.length)
            return if (maxLength > 0) {
                (maxLength * 1.0 - getLevenshteinDistance(x, y)) / maxLength * 1.0
            } else 1.0
        }

        fun loadBookmarks(context: Context) {
            try{
                bookMarks = context.openFileInput(bookmarkFile).bufferedReader().readText()
                return
            } catch (ex: Exception){
                return
            }

        }

        fun addBookmark(ayat: String):Boolean {
            if(Quran.bookMarks.isNullOrBlank()){
                Quran.bookMarks = ayat
            } else if(Quran.bookMarks.indexOf(ayat)<0){
                Quran.bookMarks += ";${ayat}"
            } else {
                return false
            }
            return true
        }

        fun addBookmark(ayat: Ayat): Boolean {
            return addBookmark("${ayat.suraID}:${ayat.ayaNumber}")
        }

        fun saveBookmarks(context: MainActivity) {
            context.openFileOutput(bookmarkFile, Context.MODE_PRIVATE).use {
                it.write(bookMarks.toByteArray())
        }
    }

        fun clearBookmarks(context: MainActivity) {
            bookMarks = ""
            context.openFileOutput(bookmarkFile, Context.MODE_PRIVATE).use {
                it.write(bookMarks.toByteArray())
            }
        }

        fun deleteBookmark(context: MainActivity, ayatStr: String) {
            bookMarks = bookMarks.replace(ayatStr,"")
                .replace(";;",";")

            if(bookMarks.length >1 && bookMarks.get(0) == ';') {
                bookMarks = bookMarks.substring(1)
            }

            if(bookMarks.length >1 && bookMarks.get(bookMarks.length -1) == ';') {
                bookMarks = bookMarks.substring(0, bookMarks.length -1)
            }

            context.openFileOutput(bookmarkFile, Context.MODE_PRIVATE).use {
                it.write(bookMarks.toByteArray())
            }
        }

    }
}