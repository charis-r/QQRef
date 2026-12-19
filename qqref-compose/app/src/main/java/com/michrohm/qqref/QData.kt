package com.michrohm.qqref

data class Word(
    var id: Int = 0,
    var suraID: Int = 0,
    var verseNumber: Int = 0,
    var wordPos: Int = 0,
    var wordAr: String? = null,
    var rootLetters: String? = null,
    var translateIndo: String? = null,
    var isHeader: Boolean = false,
    var isFooter: Boolean = false,
    var isNewSurahHeader: Boolean = false,
    var headerTitle: String? = null
)

data class Ayah(
    val id: Int,
    val surahId: Int,
    val ayaNumber: Int,
    val ayaAr: String,
    val translateIndo: String?,
    val words: MutableList<Word> = mutableListOf()
)

data class SurahInfo(
    val id: Int,
    val name: String,
    val text: String,
    val translation: String,
    val ayahCount: Int,
    val juz: Int
)

data class DictEntry(
    val headword: String,
    val idTrans: String,
    val body: String,
    val root: String = ""
)

data class MorphSegment(
    val seg: Int,
    val form: String,
    val pos: String,
    val features: String
)

data class Bookmark(
    val surahId: Int,
    val ayahNumber: Int,
    var description: String
)

data class AyahWord(
    val id: Int,
    val keys: Set<String>,
    val root: String?
)
