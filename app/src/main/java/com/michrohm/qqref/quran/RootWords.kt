package com.michrohm.qqref.quran

/**
 * Best-effort test "is this word from root R?" for hadith and poem quotes in the dictionary
 * (they have no word table, so the root is guessed from the letters).
 *
 * Port of qqref.py `root_word_test` / `_root_letters_fit`; **change both together**.
 * Words are compared as DictHtml.quoteKey (letters only, hamza forms -> ا).
 */
object RootWords {
    // Letters that patterns and affixes add to a root (سألتمونيها); ف ب ك only as a prefix.
    private val AUG = "سالتمونيه".toSet()
    private val AUG_PRE = AUG + "فبك".toSet()
    private val AUG_END = AUG + 'ك'                   // suffixes ـك ـكم ـكما ـكن
    private val WEAK = "اوي".toSet()

    // Optional و/ف, then optional ال, لل, بال, كال, ب, ل, ك or س (فَلْيَتَبَوَّأْ = ف + ل + يتبوا)
    private val PREFIXES = listOf("", "و", "ف").flatMap { c ->
        listOf("", "ال", "لل", "بال", "كال", "ب", "l", "ك", "س").map { c + it }
    }
    private val SUFFIXES = listOf("هما", "كما", "هم", "هن", "كم", "كن", "نا", "ها", "وا", "ون", "ين",
        "ان", "ات", "ه", "ك", "ي", "ا", "ت")
    private val WEAK_PREFIX = setOf("ب", "ل", "ك", "س")

    /**
     * Root letters appear in order in key and every other letter is an added letter. Weak root
     * letters (ا و ي) may swap with each other or drop out (not the first, except و); a doubled
     * root letter may be written once (shadda is not in the key); افتعل with ط / د.
     */
    fun lettersFit(key: String, letters: List<Char>): Boolean {
        val n = letters.size

        fun go(i: Int, j: Int): Boolean {
            if (j == n) return (i until key.length).all { key[it] in AUG_END }
            val r = letters[j]
            var added = if (j == 0) AUG_PRE else AUG
            if (j == 1 && letters[0] in "صضطظ" && r != 'ط') added = added + 'ط'      // اصطفى
            else if (j == 1 && letters[0] in "زدذ" && r != 'د') added = added + 'د'  // ازدجر
            for (k in i until key.length) {
                val c = key[k]
                if (c == r || (r in WEAK && c in WEAK)) {
                    if (go(k + 1, j + 1) || (j + 1 < n && letters[j + 1] == r && go(k + 1, j + 2))) return true
                }
                if (c !in added) break
            }
            return r in WEAK && (j > 0 || r == 'و') && go(i, j + 1)
        }
        return go(0, 0)
    }

    /**
     * Predicate on DictHtml.quoteKey(word): is the word from [root]?
     * [forms]: Qur'an spellings of words with this root. [known]: spelling -> roots, all Qur'an words.
     * 1. The spelling (minus a prefix, or then minus a suffix) occurs in the Qur'an: its known
     *    root(s) decide. 2. Unknown spelling: the letter rule, if the root has a letter outside
     *    سألتمونيها (roots like ك ا ن, ا ي ن fit far too many words).
     */
    fun test(root: String, forms: Set<String>, known: Map<String, Set<String>>): (String) -> Boolean {
        val letters = root.split(" ").filter { it.isNotEmpty() }.map { it[0] }
        val strong = letters.any { it !in AUG }
        return test@{ k ->
            if (k.length < 2) return@test false
            val stems = PREFIXES.filter { k.startsWith(it) && k.length - it.length >= 2 }
                .map { it to k.substring(it.length) }
            if (stems.any { it.second in forms }) return@test true
            if (stems.any { (p, s) -> p !in WEAK_PREFIX && s in known }) return@test false
            if (stems.any { (_, s) ->
                    SUFFIXES.any { x -> s.endsWith(x) && s.length - x.length >= 3 && s.dropLast(x.length) in forms }
                }) return@test true                   // كاهنا = كاهن + ا
            strong && lettersFit(k, letters)
        }
    }
}
