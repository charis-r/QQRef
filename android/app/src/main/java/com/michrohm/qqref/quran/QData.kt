package com.michrohm.qqref.quran

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Data classes filled from quran.db (see Quran.kt).
// Ayat, Word and Bookmark(s) keep their @Serializable/@SerialName annotations only so the
// old app's files/bookmarks.json can be imported once (Quran.importOldBookmarks).

@Serializable
data class Ayat(
    @SerialName("aya_id")
    val ayaID: Int,

    @SerialName("aya_number")
    val ayaNumber: Int,

    @SerialName("aya_text")
    var ayaText: String,

    @SerialName("sura_id")
    val suraID: Int,

    @SerialName("juz_id")
    val juzID: Int,

    @SerialName("page_number")
    val pageNumber: Int,

    @SerialName("translation_aya_text")
    var translationAyaText: String,

    @SerialName("words")
    var words: ArrayList<Word> = arrayListOf<Word>()
)

@Serializable
data class Word(

    @SerialName("_id")
    val id: Int = 0,

    @SerialName("surah_id")
    val suraID: Int = 0,

    @SerialName("verse_id")
    val verseNumber: Int = 0,

    @SerialName("words_id")
    val wordPosition: Int = 0,

    @SerialName("words_ar")
    val wordAr: String? = null,

    @SerialName("words_root")
    val rootLetters: String? = null,

    @SerialName("translate_indo")
    val translateIndo: String? = null,
)

data class RootWord(
    var id: Int = 0,
    var rootLetters: String? = null,
    var generalMeaningEn: String? = null,
    var generalMeaningId: String? = null,
)

data class SuratInfo(
    val id: Int,
    val suratName: String,
    val suratText: String,
    val suratTerjemahan: String,
    val countAyat: Int,
    val juz: String
)

@Serializable
data class Bookmark(
    @SerialName("description")
    var description: String,

    @SerialName("ayat")
    val ayat: Ayat
)

@Serializable
data class Bookmarks(
    val data: ArrayList<Bookmark>
)
