package com.michrohm.qqref

import android.database.sqlite.SQLiteDatabase

class RootIndex(db: SQLiteDatabase) {

    private val byKey = HashMap<String, String>()
    private val byHeadword = HashMap<String, String>()

    init {
        db.rawQuery("SELECT rootletters FROM quranRoots", null).use { c ->
            while (c.moveToNext()) c.getString(0)?.let { byKey[arabicKey(it)] = it }
        }
        db.rawQuery("SELECT DISTINCT rootletters FROM word WHERE rootletters <> ''", null).use { c ->
            while (c.moveToNext()) c.getString(0)?.let { byKey[arabicKey(it)] = it }
        }
        db.rawQuery("SELECT DISTINCT root FROM dict WHERE root IS NOT NULL", null).use { c ->
            while (c.moveToNext()) c.getString(0)?.let { byKey[arabicKey(it)] = it }
        }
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

    fun resolve(text: String): String? {
        val k = arabicKey(text)
        if (k.isEmpty()) return null
        return byKey[k] ?: byHeadword[k]
    }

    companion object {
        private val MARKS = Regex("[\\u064B-\\u0650\\u0652-\\u065F\\u0670\\u06D6-\\u06ED\\u0640]")
        private const val SHADDA = 'ّ'
        private val FOLD = mapOf(
            'أ' to 'ا', 'إ' to 'ا', 'آ' to 'ا', 'ٱ' to 'ا',
            'ء' to 'ا', 'ؤ' to 'ا', 'ئ' to 'ا',
            'ى' to 'ي', 'ی' to 'ي',
            'ک' to 'ك'
        )
        private val HEADWORD_SPLIT = Regex("\\s+(?:dan|atau)\\s+|\\s*/\\s*")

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
