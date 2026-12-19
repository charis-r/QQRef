package com.michrohm.qqref

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.util.LruCache
import kotlin.math.min

class Quran private constructor(private val db: SQLiteDatabase, context: Context) {

    private val userDb = UserDb(context)

    companion object {
        const val SURAH_COUNT = 114
        private const val WORD_COLS =
            "id, surahid, ayahnumber, position, COALESCE(wordar_kemenag, wordar), " +
                "COALESCE(rootletters, ''), NULLIF(translateindo, 'null')"

        @Volatile
        private var instance: Quran? = null

        fun getInstance(context: Context): Quran {
            instance?.let { return it }
            synchronized(this) {
                instance?.let { return it }
                val db = QuranDb.get(context)
                val q = Quran(db, context.applicationContext)
                instance = q
                return q
            }
        }

        private val SURAH_NOISE = Regex("^(?:a[a-z]|ali)[-' ]+|[^a-z]")

        private fun levenshtein(x: String, y: String): Int {
            val m = x.length
            val n = y.length
            val t = Array(m + 1) { IntArray(n + 1) }
            for (i in 1..m) t[i][0] = i
            for (j in 1..n) t[0][j] = j
            for (i in 1..m) {
                for (j in 1..n) {
                    val cost = if (x[i - 1] == y[j - 1]) 0 else 1
                    t[i][j] = min(min(t[i - 1][j] + 1, t[i][j - 1] + 1), t[i - 1][j - 1] + cost)
                }
            }
            return t[m][n]
        }

        private fun similarity(x: String, y: String): Double {
            val m = maxOf(x.length, y.length)
            return if (m == 0) 1.0 else (m - levenshtein(x, y)).toDouble() / m
        }
    }

    private val surahsList: List<SurahInfo> by lazy {
        db.rawQuery("SELECT id, suratname, surattext, suratterjemahan, countayat, juz FROM suratinfo ORDER BY id", null).use { c ->
            val list = ArrayList<SurahInfo>(c.count)
            while (c.moveToNext()) {
                list.add(
                    SurahInfo(
                        id = c.getInt(0),
                        name = c.getString(1) ?: "",
                        text = c.getString(2) ?: "",
                        translation = c.getString(3) ?: "",
                        ayahCount = c.getInt(4),
                        juz = c.getInt(5)
                    )
                )
            }
            list
        }
    }

    fun getSurahs(): List<SurahInfo> = surahsList

    fun getSurah(id: Int): SurahInfo? = surahsList.getOrNull(id - 1)

    fun getMostSimilarSurah(name: String): SurahInfo? {
        val n = name.lowercase().trim()
        val bare = SURAH_NOISE.replace(n, "")
        var best: SurahInfo? = null
        var maxSim = 0.0
        for (s in surahsList) {
            val full = s.name.lowercase()
            val sim = maxOf(
                similarity(n, full),
                similarity(bare, SURAH_NOISE.replace(full, ""))
            )
            if (sim > maxSim) {
                maxSim = sim
                best = s
            }
        }
        return if (maxSim >= 0.6) best else null
    }

    fun prewarm() {
        surahsList
        rootIndex
        latinRoots
        lexicon
    }

    private val rootIndex by lazy { RootIndex(db) }

    fun resolveRoot(text: String): String? {
        val trimmed = text.trim()
        if (trimmed.startsWith("-")) return trimmed
        return rootIndex.resolve(trimmed)
    }

    private val latinRoots by lazy { LatinRoots.fromDb(db) }

    fun latinRootCandidates(text: String, limit: Int = 10): List<LatinRoots.Candidate> =
        latinRoots.candidates(text, limit)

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
    private var cachedFullDictHtmlLight: String? = null

    @Volatile
    private var cachedFullDictHtmlDark: String? = null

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

    fun getFullDictHtml(isDark: Boolean = false): String {
        if (isDark) cachedFullDictHtmlDark?.let { return it }
        else cachedFullDictHtmlLight?.let { return it }
        synchronized(this) {
            if (isDark) cachedFullDictHtmlDark?.let { return it }
            else cachedFullDictHtmlLight?.let { return it }
            val html = DictHtml.fullPage(getAllDictEntries(), isDark = isDark)
            if (isDark) cachedFullDictHtmlDark = html else cachedFullDictHtmlLight = html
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

    fun getRootDictHtml(rootLetters: String, withGlosses: Boolean = false, isDark: Boolean = false): String {
        val root = rootLetters.trim()
        val particleCat = DictHtml.getParticleCategory(root)
        if (particleCat != null) {
            return DictHtml.particlePage(particleCat, isDark)
        }
        val entries = getDictEntries(root)
        if (entries.isEmpty()) {
            val old = getOldMeaning(root)
            if (old != null) return DictHtml.oldMeaningPage(root, old, withGlosses, isDark)
        }
        return DictHtml.page(entries, root, withGlosses, ::getAyahWords,
            RootWords.test(root, lexicon.second[root] ?: emptySet(), lexicon.first), isDark)
    }

    private val lexicon: Pair<Map<String, Set<String>>, Map<String, Set<String>>> by lazy {
        val byKey = HashMap<String, MutableSet<String>>()
        val byRoot = HashMap<String, MutableSet<String>>()
        db.rawQuery(
            "SELECT wordar, COALESCE(wordar_kemenag, wordar), rootletters FROM word WHERE rootletters IS NOT NULL", null
        ).use { c ->
            while (c.moveToNext()) {
                val w1 = c.getString(0) ?: continue
                val w2 = c.getString(1) ?: w1
                val root = c.getString(2) ?: continue
                for (w in listOf(w1, w2)) {
                    val k = DictHtml.quoteKey(w)
                    if (k.isNotEmpty()) {
                        byKey.getOrPut(k) { HashSet() }.add(root)
                        byRoot.getOrPut(root) { HashSet() }.add(k)
                    }
                }
            }
        }
        byKey to byRoot
    }

    private val ayahWordsCache = LruCache<Long, List<AyahWord>>(256)

    fun getAyahWords(s: Int, a: Int): List<AyahWord> {
        val key = s * 1000L + a
        val cached = ayahWordsCache.get(key)
        if (cached != null) return cached
        val list = ArrayList<AyahWord>()
        db.rawQuery(
            "SELECT id, wordar, COALESCE(wordar_kemenag, wordar), rootletters FROM word " +
                "WHERE surahid = ? AND ayahnumber = ? ORDER BY id",
            arrayOf(s.toString(), a.toString())
        ).use { c ->
            while (c.moveToNext()) {
                val w1 = c.getString(1) ?: ""
                list.add(AyahWord(c.getInt(0), setOf(DictHtml.quoteKey(w1),
                    DictHtml.quoteKey(c.getString(2) ?: w1)), c.getString(3)))
            }
        }
        ayahWordsCache.put(key, list)
        return list
    }

    private fun getOldMeaning(root: String): String? = db.rawQuery(
        "SELECT generalmeaningindo FROM quranRoots WHERE rootletters = ? LIMIT 1", arrayOf(root)
    ).use { c ->
        if (c.moveToNext()) {
            val s = c.getString(0)
            if (!s.isNullOrEmpty() && s != "null") s else null
        } else null
    }

    fun getRootOccurrences(rootLetters: String): List<Word> {
        return db.rawQuery(
            "SELECT $WORD_COLS FROM word WHERE rootletters = ? ORDER BY id",
            arrayOf(rootLetters.trim())
        ).use { c ->
            val list = ArrayList<Word>(c.count)
            while (c.moveToNext()) {
                list.add(
                    Word(
                        id = c.getInt(0),
                        suraID = c.getInt(1),
                        verseNumber = c.getInt(2),
                        wordPos = c.getInt(3),
                        wordAr = c.getString(4),
                        rootLetters = c.getString(5),
                        translateIndo = c.getString(6)
                    )
                )
            }
            list
        }
    }

    fun getAyahsForSurah(surahId: Int): List<Ayah> {
        val ayahsMap = LinkedHashMap<Int, Ayah>()

        db.rawQuery(
            "SELECT ayahnumber, ayahar, translateindo FROM ayah WHERE surahid = ? ORDER BY ayahnumber",
            arrayOf(surahId.toString())
        ).use { c ->
            while (c.moveToNext()) {
                val no = c.getInt(0)
                ayahsMap[no] = Ayah(
                    id = no,
                    surahId = surahId,
                    ayaNumber = no,
                    ayaAr = c.getString(1) ?: "",
                    translateIndo = c.getString(2)
                )
            }
        }

        db.rawQuery(
            "SELECT $WORD_COLS FROM word WHERE surahid = ? ORDER BY id",
            arrayOf(surahId.toString())
        ).use { c ->
            while (c.moveToNext()) {
                val no = c.getInt(2)
                val w = Word(
                    id = c.getInt(0),
                    suraID = c.getInt(1),
                    verseNumber = no,
                    wordPos = c.getInt(3),
                    wordAr = c.getString(4),
                    rootLetters = c.getString(5),
                    translateIndo = c.getString(6)
                )
                ayahsMap[no]?.words?.add(w)
            }
        }
        return ayahsMap.values.toList()
    }

    // "Pilih Ayat" Query Parser: handles 2:255, yasin:1-12, 11:4-5, 11:4,6
    fun loadAyahsList(query: String): List<Ayah> {
        val result = mutableListOf<Ayah>()
        val str = query.replace(" ", "").lowercase()
        val slist = str.split(";")
        for (s in slist) {
            if (s.contains(":")) {
                result.addAll(processSurahQuery(s))
            }
        }
        return result
    }

    private fun processSurahQuery(s: String): List<Ayah> {
        val aList = ArrayList<Ayah>()
        val colonIdx = s.indexOf(':')
        if (colonIdx <= 0) return aList

        val sStr = s.substring(0, colonIdx)
        val sAyat = s.substring(colonIdx + 1)
        val surahId: Int = if (sStr[0].isLetter()) {
            getMostSimilarSurah(sStr)?.id ?: return aList
        } else {
            sStr.toIntOrNull()?.takeIf { it in 1..114 } ?: return aList
        }

        val allAyahs = getAyahsForSurah(surahId)
        val akoma = sAyat.split(",")
        for (a in akoma) {
            val arange = a.split("-")
            if (arange.size > 1) {
                val r1 = arange[0].toIntOrNull() ?: continue
                val r2 = arange[1].toIntOrNull() ?: continue
                for (r in r1..r2) {
                    allAyahs.find { it.ayaNumber == r }?.let { aList.add(it) }
                }
            } else {
                val no = a.toIntOrNull() ?: continue
                allAyahs.find { it.ayaNumber == no }?.let { aList.add(it) }
            }
        }
        return aList
    }

    fun getBookmarks(): List<Bookmark> {
        val userBMs = userDb.all()
        if (userBMs.isNotEmpty() || !userDb.isEmpty()) return userBMs
        return db.rawQuery(
            "SELECT surahid, ayahnumber, description FROM bookmark ORDER BY rowid", null
        ).use { c ->
            val list = ArrayList<Bookmark>(c.count)
            while (c.moveToNext()) {
                val bm = Bookmark(c.getInt(0), c.getInt(1), c.getString(2) ?: "")
                list.add(bm)
                userDb.insert(bm.surahId, bm.ayahNumber, bm.description)
            }
            list
        }
    }

    fun addBookmark(s: Int, a: Int, desc: String): Boolean = userDb.insert(s, a, desc)

    fun updateBookmark(s: Int, a: Int, desc: String): Boolean = userDb.update(s, a, desc)

    fun deleteBookmark(s: Int, a: Int) = userDb.deleteOne(s, a)
}
