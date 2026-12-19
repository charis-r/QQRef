package com.michrohm.qqref.quran

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import kotlinx.serialization.json.Json
import java.util.*
import kotlin.math.max
import kotlin.math.min

data class MorphSegment(val seg: Int, val form: String, val pos: String, val features: String)

/**
 * Data access for the Qur'an screens. All Qur'an data comes from quran.db (see [QuranDb]).
 *
 * The public functions keep the same names and behaviour as the old JSON-asset version,
 * so the UI code did not have to change. The query syntax (loadAyahsList / processSurat /
 * getMostSimilar) is untouched apart from where the ayahs are read from.
 */
class Quran private constructor() {

    companion object {
        const val SURAH_COUNT = 114
        private var suratInfos: List<SuratInfo>? = null

        var bookmarksList = Bookmarks(ArrayList())
        private const val OLD_BOOKMARKFILE = "bookmarks.json"

        private lateinit var appContext: Context
        private val db: SQLiteDatabase get() = QuranDb.get(appContext)
        private val userDb: UserDb by lazy { UserDb(appContext) }

        // Same rule as the desktop ports: show Kemenag spelling, fall back to Madinah.
        // NULLIF: 10 word translations are stored as the text 'null' in quran.db.
        private const val WORD_COLS =
            "id, surahid, ayahnumber, position, COALESCE(wordar_kemenag, wordar), " +
                "COALESCE(rootletters, ''), NULLIF(translateindo, 'null')"

        val quran = Quran()

        fun init(context: Context) {
            appContext = context.applicationContext
        }

        fun getNamaSurat(no: Int): String {
            loadNamaSurats()
            return suratInfos!![no - 1].suratName
        }

        fun loadNamaSurats() {
            if (suratInfos == null) {
                suratInfos = db.rawQuery(
                    "SELECT id, suratname, surattext, suratterjemahan, countayat, juz " +
                        "FROM suratinfo ORDER BY id", null
                ).use { c ->
                    val list = ArrayList<SuratInfo>(SURAH_COUNT)
                    while (c.moveToNext()) {
                        list.add(
                            SuratInfo(
                                c.getInt(0), c.getString(1), c.getString(2) ?: "",
                                c.getString(3) ?: "", c.getInt(4), c.getString(5) ?: ""
                            )
                        )
                    }
                    list
                }
            }
        }

        fun loadAyahsList(query: String, isbw: Boolean): ArrayList<Ayat> {
            val aList = ArrayList<Ayat>()

            val str = query.replace(" ", "").lowercase()
            val slist = str.split(";")

            for (s in slist) aList.addAll(processSurat(s, isbw))
            return aList
        }

        /** Pre-warm dictionary & root indexes in the background on startup. */
        fun loadRootWords() {
            rootIndex
            lexicon
            latinRoots
        }

        fun getSuratInfo(idx: Int): SuratInfo {
            loadNamaSurats()
            return suratInfos!![idx]
        }

        // Built on first use (reads all roots and headwords). `lazy` is thread-safe by default.
        private val rootIndex by lazy { RootIndex(db) }

        /**
         * Root as stored in quran.db for what the user typed: a root with or without spaces and
         * harakat, or a dictionary headword. Null when not found. Call off the UI thread.
         */
        fun resolveRoot(text: String): String? {
            val trimmed = text.trim()
            if (trimmed.startsWith("-")) return trimmed
            return rootIndex.resolve(trimmed)
        }

        // Built on first Latin search (root frequencies over the whole `word` table).
        private val latinRoots by lazy { LatinRoots.fromDb(db) }

        /**
         * Candidate roots for a word in Indonesian Latin spelling ("ramadhan", "sholat"),
         * the best first. Same ranking as qqref.py `latin_roots`. Call off the UI thread.
         */
        fun latinRootCandidates(text: String, limit: Int = 10): List<LatinRoots.Candidate> =
            latinRoots.candidates(text, limit)

        /** Dictionary entries (table `dict`, from KamusAlQuran.txt) for a root like "ا د م". */
        fun getDictEntries(rootLetters: String): List<DictEntry> {
            return db.rawQuery(
                "SELECT headword, id_trans, body, root FROM dict WHERE root = ? ORDER BY rowid",
                arrayOf(rootLetters.trim())
            ).use { c ->
                val list = ArrayList<DictEntry>(c.count)
                while (c.moveToNext()) {
                    list.add(DictEntry(c.getString(0) ?: "", c.getString(1) ?: "", c.getString(2) ?: "", c.getString(3) ?: ""))
                }
                list
            }
        }

        @Volatile
        private var cachedAllDictEntries: List<DictEntry>? = null

        @Volatile
        private var cachedFullDictHtml: String? = null

        /** All dictionary entries across all roots (table `dict`). */
        fun getAllDictEntries(): List<DictEntry> {
            cachedAllDictEntries?.let { return it }
            synchronized(this) {
                cachedAllDictEntries?.let { return it }
                val list = ArrayList<DictEntry>(1650)
                db.rawQuery("SELECT headword, id_trans, body, root FROM dict ORDER BY rowid", null).use { c ->
                    while (c.moveToNext()) {
                        list.add(
                            DictEntry(
                                c.getString(0) ?: "",
                                c.getString(1) ?: "",
                                c.getString(2) ?: "",
                                c.getString(3) ?: ""
                            )
                        )
                    }
                }
                cachedAllDictEntries = list
                return list
            }
        }

        fun getFullDictHtml(): String {
            cachedFullDictHtml?.let { return it }
            synchronized(this) {
                cachedFullDictHtml?.let { return it }
                val entries = getAllDictEntries()
                val html = DictHtml.fullPage(entries)
                cachedFullDictHtml = html
                return html
            }
        }

        fun getWordMorphology(surahId: Int, ayahNumber: Int, wordPos: Int): List<MorphSegment> {
            return try {
                db.rawQuery(
                    "SELECT seg, form, pos, features FROM morphology " +
                        "WHERE surahid = ? AND ayahnumber = ? AND position = ? ORDER BY seg",
                    arrayOf(surahId.toString(), ayahNumber.toString(), wordPos.toString())
                ).use { c ->
                    val list = ArrayList<MorphSegment>(c.count)
                    while (c.moveToNext()) {
                        list.add(
                            MorphSegment(
                                seg = c.getInt(0),
                                form = c.getString(1) ?: "",
                                pos = c.getString(2) ?: "",
                                features = c.getString(3) ?: ""
                            )
                        )
                    }
                    list
                }
            } catch (_: Exception) {
                emptyList()
            }
        }

        /**
         * Root detail page (HTML) built from `dict`. When `dict` has no entry for the root
         * (324 roots), fall back to the old quranRoots general meaning, as the app showed before.
         */
        fun getRootDictHtml(rootLetters: String, withGlosses: Boolean = false): String {
            val root = rootLetters.trim()
            val particleCat = DictHtml.getParticleCategory(root)
            if (particleCat != null) {
                return DictHtml.particlePage(particleCat)
            }
            val entries = getDictEntries(root)
            if (entries.isEmpty()) {
                val old = getOldMeaning(root)
                if (old != null) return DictHtml.oldMeaningPage(root, old, withGlosses)
            }
            return DictHtml.page(entries, root, withGlosses, ::getAyahWords,
                RootWords.test(root, lexicon.second[root] ?: emptySet(), lexicon.first))
        }

        /**
         * For RootWords: first = quoteKey spelling -> roots, over all Qur'an words (both spellings);
         * second = root -> spellings of its Qur'an words. Built once, on first use.
         */
        private val lexicon: Pair<Map<String, Set<String>>, Map<String, Set<String>>> by lazy {
            val byKey = HashMap<String, MutableSet<String>>()
            val byRoot = HashMap<String, MutableSet<String>>()
            db.rawQuery(
                "SELECT wordar, COALESCE(wordar_kemenag, wordar), rootletters FROM word " +
                    "WHERE rootletters IS NOT NULL", null
            ).use { c ->
                while (c.moveToNext()) {
                    val root = c.getString(2)
                    for (w in setOf(c.getString(0), c.getString(1))) {
                        if (w.isNullOrEmpty()) continue
                        val k = DictHtml.quoteKey(w)
                        byKey.getOrPut(k) { HashSet() }.add(root)
                        byRoot.getOrPut(root) { HashSet() }.add(k)
                    }
                }
            }
            byKey to byRoot
        }

        private val ayahWordsCache = HashMap<Long, List<AyahWord>>()

        /** Words of one ayah with spelling keys and root, for linking dict quotes. Cached. */
        @Synchronized
        fun getAyahWords(s: Int, a: Int): List<AyahWord> = ayahWordsCache.getOrPut(s * 1000L + a) {
            db.rawQuery(
                "SELECT position, wordar, COALESCE(wordar_kemenag, wordar), rootletters FROM word " +
                    "WHERE surahid = ? AND ayahnumber = ? ORDER BY position",
                arrayOf(s.toString(), a.toString())
            ).use { c ->
                val list = ArrayList<AyahWord>(c.count)
                while (c.moveToNext()) {
                    val w1 = c.getString(1) ?: ""
                    list.add(AyahWord(c.getInt(0), setOf(DictHtml.quoteKey(w1),
                        DictHtml.quoteKey(c.getString(2) ?: w1)), c.getString(3)))
                }
                list
            }
        }

        /** quranRoots.generalmeaningindo (contains HTML), or null when missing/blank. */
        private fun getOldMeaning(root: String): String? = db.rawQuery(
            "SELECT generalmeaningindo FROM quranRoots WHERE rootletters = ? LIMIT 1", arrayOf(root)
        ).use { c ->
            if (c.moveToFirst()) c.getString(0)?.takeIf { it.isNotBlank() && it != "null" } else null
        }

        /** All words with this root, in Mushaf order (replaces the old JSON "occurences" list). */
        fun getRootOccurrences(rootLetters: String): MutableList<Word> {
            return db.rawQuery(
                "SELECT $WORD_COLS FROM word WHERE rootletters = ? ORDER BY id",
                arrayOf(rootLetters.trim())
            ).use { c -> readWords(c) }
        }

        private fun processSurat(s: String, isbw: Boolean): List<Ayat> {
            val aList = ArrayList<Ayat>()
            val end = s.indexOf(':')
            if (end == -1) {
                if (s.isEmpty()) return emptyList()
                val surahInfo = if (s[0].isLetter()) getMostSimilar(s) else null
                val noSurat = surahInfo?.id ?: s.toIntOrNull()
                if (noSurat != null && noSurat in 1..114) {
                    val ayats = loadSurahAyahs(noSurat)
                    if (isbw && ayats.isNotEmpty()) {
                        fillWords(noSurat, ayats)
                        for (a in ayats) {
                            a.ayaText = ""
                            a.translationAyaText = ""
                        }
                    }
                    return ayats
                }
                throw Exception("Format query '$s' tidak valid. Gunakan format 'Surah:Ayat' (contoh: 2:183)")
            }

            val sStr = s.substring(0, end)
            var sAyat = s.substring(end + 1)

            // If sAyat contains a second colon (e.g. "196:14" for word position 14), strip the second colon!
            val secondColonIdx = sAyat.indexOf(':')
            val wordPosFromColon = if (secondColonIdx != -1) {
                val posStr = sAyat.substring(secondColonIdx + 1)
                sAyat = sAyat.substring(0, secondColonIdx)
                posStr.toIntOrNull() ?: -1
            } else -1

            val noSurat: Int

            if (sStr[0].isLetter()) {
                val surahInfo = getMostSimilar(sStr)

                if (surahInfo != null) noSurat = surahInfo.id
                else throw Exception("Nama surat $sStr tidak ditemukan")
            } else {
                noSurat = sStr.toInt()
                if (noSurat !in 1..114)
                    throw Exception("Nomor surat $sStr. Nomor surat harus antara 1- 114")
            }

            // Was: parse assets/${noSurat}a.json. Now: the surah's ayahs from quran.db.
            // Indexing below is unchanged, so out-of-range ayahs fail exactly as before.
            val ayats = loadSurahAyahs(noSurat)

            val akoma = sAyat.split(",")
            for (a in akoma) {
                val arange = a.split("-")
                if (arange.count() > 1) {
                    val r1 = arange[0].toInt()
                    val r2 = arange[1].toInt()
                    for (r in r1..r2) aList.add(ayats[r - 1])
                } else aList.add(ayats[a.toInt() - 1])
            }

            if ((isbw || wordPosFromColon != -1) && aList.isNotEmpty()) {
                // Only fetch words for the ayahs actually asked for.
                fillWords(noSurat, aList)
                if (isbw) {
                    for (a in aList) {
                        a.ayaText = ""
                        a.translationAyaText = ""
                    }
                }
            }
            return aList
        }

        private fun loadSurahAyahs(noSurat: Int): List<Ayat> {
            return db.rawQuery(
                "SELECT id, ayahnumber, ayahar, surahid, juzid, translateindo FROM ayah " +
                    "WHERE surahid = ? ORDER BY ayahnumber", arrayOf(noSurat.toString())
            ).use { c ->
                val list = ArrayList<Ayat>(c.count)
                while (c.moveToNext()) list.add(readAyat(c))
                list
            }
        }

        private fun readAyat(c: Cursor) = Ayat(
            ayaID = c.getInt(0),
            ayaNumber = c.getInt(1),
            ayaText = c.getString(2) ?: "",
            suraID = c.getInt(3),
            juzID = c.getInt(4),
            pageNumber = 0,            // not in quran.db; was never displayed
            translationAyaText = c.getString(5) ?: ""
        )

        private fun fillWords(noSurat: Int, ayahs: List<Ayat>) {
            val lo = ayahs.minOf { it.ayaNumber }
            val hi = ayahs.maxOf { it.ayaNumber }
            val byAyah = db.rawQuery(
                "SELECT $WORD_COLS FROM word WHERE surahid = ? AND ayahnumber BETWEEN ? AND ? " +
                    "ORDER BY ayahnumber, position",
                arrayOf(noSurat.toString(), lo.toString(), hi.toString())
            ).use { c -> readWords(c) }.groupBy { it.verseNumber }
            for (a in ayahs) {
                a.words = ArrayList(byAyah[a.ayaNumber].orEmpty())
            }
        }

        private fun readWords(c: Cursor): MutableList<Word> {
            val list = ArrayList<Word>(c.count)
            while (c.moveToNext()) {
                list.add(
                    Word(
                        id = c.getInt(0),
                        suraID = c.getInt(1),
                        verseNumber = c.getInt(2),
                        wordPosition = c.getInt(3),
                        wordAr = c.getString(4),
                        rootLetters = c.getString(5),
                        translateIndo = c.getString(6)
                    )
                )
            }
            return list
        }

        private fun getAyat(s: Int, a: Int): Ayat? = db.rawQuery(
            "SELECT id, ayahnumber, ayahar, surahid, juzid, translateindo FROM ayah " +
                "WHERE surahid = ? AND ayahnumber = ?", arrayOf(s.toString(), a.toString())
        ).use { c -> if (c.moveToFirst()) readAyat(c) else null }

        fun getMostSimilar(nmSrt: String): SuratInfo? {
            loadNamaSurats()
            val namaSurat = nmSrt.lowercase(Locale.getDefault())
            val bare = namaSurat.replace(SURAH_NOISE, "")
            var similarity = 0.0
            var suratInfo: SuratInfo? = null
            for (s in suratInfos!!) {
                val full = s.suratName.lowercase(Locale.getDefault())
                // Original comparison, plus one without the "Al-"/"An-" prefix and punctuation
                // (as in qqref.py), so "nisa" finds An-Nisa' and "ikhlas" finds Al-Ikhlas.
                val sim = max(
                    findSimilarity(namaSurat, full),
                    findSimilarity(bare, full.replace(SURAH_NOISE, ""))
                )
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

        /**
         * Leading "al-", "an-", ... or "ali '" (Ali 'Imran), and anything that is not a-z.
         * "Ali" is a prefix so that "al-imran" finds Ali 'Imran and not Al-Isra'.
         */
        private val SURAH_NOISE = Regex("^(?:a[a-z]|ali)[-' ]+|[^a-z]")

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

        // ---------------- bookmarks (stored in userdata.db) ----------------

        fun isBookmarksBlank(): Boolean {
            return bookmarksList.data.isEmpty()
        }

        fun loadBookmarks(context: Context) {
            try {
                importOldBookmarks(context)
                val list = ArrayList<Bookmark>()
                for ((surahId, ayahNumber, description) in userDb.all()) {
                    val ayat = getAyat(surahId, ayahNumber) ?: continue
                    list.add(Bookmark(description, ayat))
                }
                bookmarksList = Bookmarks(list)
            } catch (ex: Exception) {
                bookmarksList = Bookmarks(ArrayList())
                println(ex.message)
            }
        }

        /**
         * One-time move of the old app's files/bookmarks.json into userdata.db.
         * The JSON file is renamed (not deleted) afterwards, so nothing is lost.
         */
        private fun importOldBookmarks(context: Context) {
            val file = context.getFileStreamPath(OLD_BOOKMARKFILE)
            if (!file.exists() || !userDb.isEmpty()) return
            val json = Json { ignoreUnknownKeys = true }
            val old = json.decodeFromString<Bookmarks>(file.readText())
            for ((description, ayat) in old.data) userDb.insert(
                ayat.suraID, ayat.ayaNumber,
                description
            )
            file.renameTo(context.getFileStreamPath("$OLD_BOOKMARKFILE.imported"))
        }

        fun addBookmark(bookmark: Bookmark): Boolean {
            val ayat = bookmark.ayat
            if (!userDb.insert(ayat.suraID, ayat.ayaNumber, bookmark.description)) return false
            // Re-read the ayah so a bookmark made from the by-word view still has its text.
            val full = getAyat(ayat.suraID, ayat.ayaNumber) ?: ayat
            bookmarksList.data.add(Bookmark(bookmark.description, full))
            return true
        }

        fun clearBookmarks() {
            bookmarksList.data.clear()
            userDb.clear()
        }

        fun deleteBookmark(ayat: Ayat) {
            val bm = bookmarksList.data.find { x ->
                x.ayat.suraID == ayat.suraID && x.ayat.ayaNumber == ayat.ayaNumber
            }
            bookmarksList.data.remove(bm)
            userDb.delete(ayat.suraID, ayat.ayaNumber)
        }

        fun editBookmark(bm: Bookmark): Boolean {
            val theBm = bookmarksList.data.find { x ->
                x.ayat.suraID == bm.ayat.suraID && x.ayat.ayaNumber == bm.ayat.ayaNumber
            }
            if (theBm != null) {
                theBm.description = bm.description
                userDb.update(bm.ayat.suraID, bm.ayat.ayaNumber, bm.description)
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
