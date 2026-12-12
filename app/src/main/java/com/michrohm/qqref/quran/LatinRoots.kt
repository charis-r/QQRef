package com.michrohm.qqref.quran

import android.database.sqlite.SQLiteDatabase
import kotlin.math.log10
import kotlin.math.min

/**
 * Latin word in Indonesian spelling (ramadhan, sholat, dzikir) -> candidate roots.
 * Port of `latin_slots` / `latin_variants` / `latin_cost` / `QuranDB.latin_roots` in qqref.py;
 * keep the two in step (same tables, same weights) so both apps rank the same way.
 *
 * The word is split into consonant slots, each with the Arabic letters it may stand for
 * (first = most likely). Every root is scored by an edit-style alignment against the slots;
 * lower is better.
 *
 * [freq]: how often each root occurs in `word` (0 for roots only in `dict`).
 * [gloss]: short Indonesian meaning per root, for the candidate list.
 * Use [fromDb] to build it (reads the whole `word` table once; call off the UI thread).
 */
class LatinRoots(private val freq: Map<String, Int>, val gloss: Map<String, String>) {

    data class Candidate(val root: String, val cost: Double, val count: Int, val gloss: String)

    private val rootLetters: List<Pair<String, List<Char>>> =
        freq.keys.map { r -> r to r.trim().split(WS).filter { it.isNotEmpty() }.map { it[0] } }

    /** Candidate roots for [text], best first. Empty when nothing usable was typed. */
    fun candidates(text: String, limit: Int = 10): List<Candidate> {
        val variants = variants(text).map { slots(it) }.filter { it.isNotEmpty() }
        if (variants.isEmpty()) return emptyList()
        val scored = rootLetters.map { (root, letters) ->
            var c = variants.minOf { cost(it, letters) }
            c -= 0.15 * log10(1.0 + (freq[root] ?: 0))      // prefer common roots
            if (letters.size < 3) c += 0.3                   // most roots have 3 letters
            c to root
        }
        // Same order as Python's sort on (cost, root) tuples.
        return scored.sortedWith(compareBy<Pair<Double, String>> { it.first }.thenBy { it.second })
            .take(limit)
            .map { (c, r) -> Candidate(r, c, freq[r] ?: 0, gloss[r] ?: "") }
    }

    /** One consonant slot: the Arabic letters it may stand for, and its kind. */
    class Slot(val opts: String, val kind: Kind)

    /** C consonant, DBL doubled consonant, FIN final -ah/-at (ta marbuta), OPT optional. */
    enum class Kind { C, DBL, FIN, OPT }

    companion object {
        private val WS = Regex("\\s+")

        private val DIGRAPHS = mapOf(
            "kh" to "خ", "gh" to "غ", "sy" to "ش", "sh" to "صش", "ts" to "ث", "th" to "طث",
            "dz" to "ذ", "dh" to "ضذ", "zh" to "ظ"
        )
        private val SINGLE = mapOf(
            'b' to "ب", 'p' to "فب", 't' to "تط", 'j' to "ج", 'h' to "حهخ", 'd' to "دض", 'r' to "ر",
            'z' to "زذظ", 's' to "سصثش", 'g' to "غج", 'f' to "ف", 'v' to "ف", 'q' to "ق", 'k' to "كق",
            'l' to "ل", 'm' to "م", 'n' to "ن", 'w' to "و", 'y' to "ي", 'c' to "ش", 'x' to "خ",
            '\'' to "عا", '`' to "ع"
        )
        private const val VOWELS = "aiueo"
        // Two vowels side by side often hide a letter: tauhid (و), malaikat (ي), doa / kiamat (ع, hamza)
        private val HIATUS = mapOf(
            "au" to "و", "aw" to "و", "ai" to "ي", "ay" to "ي", "ia" to "يعا", "io" to "يعا",
            "iu" to "يعا", "ua" to "وعا", "ue" to "وعا"
        )
        private const val AFFIX = "متنساويل"   // letters that often come from the word pattern
        private const val WEAK = "اوي"

        /** Same character ranges as AR_CHARS in qqref.py. */
        private val HAS_AR = Regex("[\\u0600-\\u06FF\\u0750-\\u077F\\u08A0-\\u08FF\\uFB50-\\uFDFF\\uFE70-\\uFEFF]")

        /** True when [text] has no Arabic letters, so it should go to the Latin search. */
        fun isLatin(text: String): Boolean = text.isNotBlank() && !HAS_AR.containsMatchIn(text)

        /** Python-style slice w[a:b] (clamped, never throws). */
        private fun sl(w: String, a: Int, b: Int): String {
            val s = a.coerceIn(0, w.length)
            val e = b.coerceIn(s, w.length)
            return w.substring(s, e)
        }

        fun slots(w: String): List<Slot> {
            val out = ArrayList<Slot>()
            var i = 0
            if (w.isNotEmpty() && w[0] in VOWELS) out.add(Slot("اع", Kind.C))  // alif/hamza or 'ain
            while (i < w.length) {
                if (w[i] in VOWELS) {
                    var j = i
                    while (j < w.length && w[j] in VOWELS) j++
                    if (i > 0 && j - i >= 2) out.add(Slot(HIATUS[sl(w, i, i + 2)] ?: "عا", Kind.OPT))
                    i = j
                    continue
                }
                val two = sl(w, i, i + 2)
                val tok = if (two in DIGRAPHS) two else w[i].toString()
                var opts = DIGRAPHS[tok] ?: SINGLE[tok[0]].takeIf { tok.length == 1 }
                i += tok.length
                if (opts == null) continue
                var kind = Kind.C
                if (sl(w, i, i + tok.length) == tok) {           // doubled: jannah, tawakkal
                    i += tok.length
                    kind = Kind.DBL
                } else if (i >= w.length && (tok == "h" || tok == "t") && sl(w, i - 2, i - 1) == "a") {
                    kind = Kind.FIN
                }
                if (out.isEmpty() && tok == "t") opts += "و"    // taqwa, turats: initial t from root waw
                out.add(Slot(opts, kind))
            }
            return out
        }

        private val NOT_LATIN = Regex("[^a-z'`]")
        private val ARTICLE_SEP = Regex("^[ae][a-z]{1,2}[-\\s]")      // al-quran, ar-rahman, ash-shalat
        private val ARTICLE_JOINED = Regex("^[ae]l[a-z']{3,}")        // alquran, alhamdu
        private val SEP = Regex("[-\\s]")

        /** Normalized forms of the input to try: as typed, and without an Arabic article. */
        fun variants(text: String): List<String> {
            val t = text.lowercase().trim()
            val out = mutableListOf(NOT_LATIN.replace(t, ""))
            if (ARTICLE_SEP.containsMatchIn(t)) {
                out.add(NOT_LATIN.replace(t.split(SEP, limit = 2)[1], ""))
            } else if (ARTICLE_JOINED.containsMatchIn(t)) {
                out.add(NOT_LATIN.replace(t.substring(2), ""))
            }
            return out.filter { it.isNotEmpty() }
        }

        /** Alignment cost of Latin slots against root letters. */
        fun cost(slots: List<Slot>, letters: List<Char>): Double {
            val n = slots.size
            val m = letters.size
            val inf = 1e9
            val d = Array(n + 1) { DoubleArray(m + 1) { inf } }
            d[0][0] = 0.0
            for (i in 0..n) {
                for (j in 0..m) {
                    val v = d[i][j]
                    if (v >= inf) continue
                    if (i < n) {                                   // word letter not in the root
                        val s = slots[i]
                        val skip = when {
                            s.kind == Kind.OPT -> 0.0
                            s.kind == Kind.FIN -> 0.2
                            s.opts.any { it in AFFIX } -> 0.6
                            else -> 1.8
                        }
                        d[i + 1][j] = min(d[i + 1][j], v + skip)
                    }
                    if (j < m) {                                   // root letter missing from the word
                        val c = letters[j]
                        val miss = if (j > 0 && letters[j - 1] == c) 0.3 else if (c in WEAK) 0.4 else 3.0
                        d[i][j + 1] = min(d[i][j + 1], v + miss)
                    }
                    if (i < n && j < m) {
                        val s = slots[i]
                        val c = letters[j]
                        val sub = if (c == s.opts[0]) {
                            if (s.kind == Kind.FIN && c == 'ح') 0.3 else 0.0
                        } else if (c in s.opts) 0.15 else 2.5
                        d[i + 1][j + 1] = min(d[i + 1][j + 1], v + sub)
                        if (s.kind == Kind.DBL && j + 1 < m && letters[j + 1] == c && c in s.opts) {
                            d[i + 1][j + 2] = min(d[i + 1][j + 2], v + sub)
                        }
                    }
                }
            }
            return d[n][m]
        }

        private val TAGS = Regex("<[^>]*>")

        /** Root frequencies and glosses from quran.db, same queries as qqref.py `QuranDB.__init__`. */
        fun fromDb(db: SQLiteDatabase): LatinRoots {
            val freq = HashMap<String, Int>()
            db.rawQuery(
                "SELECT rootletters, COUNT(*) FROM word WHERE rootletters <> '' GROUP BY rootletters", null
            ).use { c -> while (c.moveToNext()) c.getString(0)?.let { freq[it] = c.getInt(1) } }
            db.rawQuery("SELECT DISTINCT root FROM dict WHERE root IS NOT NULL", null).use { c ->
                while (c.moveToNext()) c.getString(0)?.let { freq.putIfAbsent(it, 0) }
            }
            val gloss = HashMap<String, String>()
            db.rawQuery(
                "SELECT root, id_trans FROM dict WHERE root IS NOT NULL ORDER BY rowid", null
            ).use { c ->
                while (c.moveToNext()) {
                    val root = c.getString(0) ?: continue
                    val tr = c.getString(1)
                    if (!tr.isNullOrEmpty()) gloss.putIfAbsent(root, tr)
                }
            }
            db.rawQuery("SELECT rootletters, generalmeaningindo FROM quranRoots", null).use { c ->
                while (c.moveToNext()) {
                    val root = c.getString(0) ?: continue
                    val meaning = c.getString(1)
                    if (root in gloss || meaning.isNullOrEmpty() || meaning == "null") continue
                    val text = WS.replace(TAGS.replace(meaning, " "), " ").trim()
                    gloss[root] = if (text.length > 70) text.take(70) + "…" else text
                }
            }
            return LatinRoots(freq, gloss)
        }
    }
}
