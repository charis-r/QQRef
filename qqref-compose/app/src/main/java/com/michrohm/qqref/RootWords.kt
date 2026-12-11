package com.michrohm.qqref

object RootWords {
    private val AUG = "سالتمونيه".toSet()
    private val AUG_PRE = AUG + "فبك".toSet()
    private val AUG_END = AUG + 'ك'
    private val WEAK = "اوي".toSet()

    private val PREFIXES = listOf("", "و", "ف").flatMap { c ->
        listOf("", "ال", "لل", "بال", "كال", "ب", "ل", "ك", "س").map { c + it }
    }
    private val SUFFIXES = listOf("هما", "كما", "هم", "هن", "كم", "كن", "نا", "ها", "وا", "ون", "ين",
        "ان", "ات", "ه", "ك", "ي", "ا", "ت")
    private val WEAK_PREFIX = setOf("ب", "ل", "ك", "س")

    fun lettersFit(key: String, letters: List<Char>): Boolean {
        val n = letters.size

        fun go(i: Int, j: Int): Boolean {
            if (j == n) return (i until key.length).all { key[it] in AUG_END }
            val r = letters[j]
            var added = if (j == 0) AUG_PRE else AUG
            if (j == 1 && letters[0] in "صضطظ" && r != 'ط') added = added + 'ط'
            else if (j == 1 && letters[0] in "زدذ" && r != 'د') added = added + 'د'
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
                }) return@test true
            strong && lettersFit(k, letters)
        }
    }
}
