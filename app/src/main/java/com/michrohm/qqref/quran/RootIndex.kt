package com.michrohm.qqref.quran

import android.database.sqlite.SQLiteDatabase

/**
 * Forgiving root lookup. Port of `arabic_key` / `resolve_root` in qqref.py.
 *
 * The user may type a root with or without spaces and harakat ("ر ح م", "رحم", "رَحِمَ"),
 * or a dictionary headword ("أَبَى"). Both are reduced to a bare-letter key and looked up:
 *   1. among all roots in `word.rootletters` and `dict.root`
 *   2. among `dict.headword`s (split on "dan" / "atau" / "/", with and without "ال")
 *
 * Built once from quran.db (about 3300 keys); construct it off the UI thread.
 */
class RootIndex(db: SQLiteDatabase) {

    private val byKey = HashMap<String, String>()
    private val byHeadword = HashMap<String, String>()

    init {
        // Later puts win, as in the Python dict comprehension (dict roots after word roots).
        // quranRoots goes first so it never overrides a word/dict spelling; it only adds the
        // few roots that exist nowhere else (their old meaning is shown as fallback).
        db.rawQuery("SELECT rootletters FROM quranRoots", null).use { c ->
            while (c.moveToNext()) c.getString(0)?.let { byKey[arabicKey(it)] = it }
        }
        db.rawQuery("SELECT DISTINCT rootletters FROM word WHERE rootletters <> ''", null).use { c ->
            while (c.moveToNext()) c.getString(0)?.let { byKey[arabicKey(it)] = it }
        }
        db.rawQuery("SELECT DISTINCT root FROM dict WHERE root IS NOT NULL", null).use { c ->
            while (c.moveToNext()) c.getString(0)?.let { byKey[arabicKey(it)] = it }
        }
        // First headword wins (Python setdefault).
        db.rawQuery("SELECT headword, root FROM dict WHERE root IS NOT NULL", null).use { c ->
            while (c.moveToNext()) {
                val root = c.getString(1) ?: continue
                for (part in HEADWORD_SPLIT.split(c.getString(0) ?: "")) {
                    val k = arabicKey(part)
                    byHeadword.putIfAbsent(k, root)
                    if (k.startsWith("ال") && k.length > 3) byHeadword.putIfAbsent(k.substring(2), root)
                }
            }
        }
        byKey.remove("")
        byHeadword.remove("")
    }

    /** The root as stored in quran.db (e.g. "ر ح م"), or null when nothing matches. */
    fun resolve(text: String): String? {
        val k = arabicKey(text)
        if (k.isEmpty()) return null
        return byKey[k] ?: byHeadword[k]
    }

    companion object {
        // Harakat, Qur'anic annotation marks and tatweel. Shadda (U+0651) is handled separately.
        private val MARKS = Regex("[\\u064B-\\u0650\\u0652-\\u065F\\u0670\\u06D6-\\u06ED\\u0640]")
        private const val SHADDA = 'ّ'
        private val FOLD = mapOf(
            'أ' to 'ا', 'إ' to 'ا', 'آ' to 'ا', 'ٱ' to 'ا',
            'ء' to 'ا', 'ؤ' to 'ا', 'ئ' to 'ا',   // hamza forms -> ا
            'ى' to 'ي', 'ی' to 'ي',                         // ى, Farsi ye -> ي
            'ک' to 'ك'                                                // keheh -> ك
        )
        private val HEADWORD_SPLIT = Regex("\\s+(?:dan|atau)\\s+|\\s*/\\s*")

        /** Letters only: no vowel marks, hamza forms -> ا, shadda -> doubled letter, no spaces. */
        fun arabicKey(text: String): String {
            val sb = StringBuilder()
            for (raw in MARKS.replace(text, "")) {
                val ch = FOLD[raw] ?: raw
                if (ch == SHADDA) {
                    if (sb.isNotEmpty()) sb.append(sb[sb.length - 1])
                } else if (ch in 'ء'..'ي') {
                    sb.append(ch)
                }
            }
            return sb.toString()
        }
    }
}
