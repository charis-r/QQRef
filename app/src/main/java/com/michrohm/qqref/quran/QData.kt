// To parse the JSON, install Klaxon and do:
//
//   val welcome4 = Welcome4.fromJson(jsonString)

package com.michrohm.qqref.quran

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json


@Serializable
data class Ayats(val data: List<Ayat>)

@Serializable
data class Ayat(
    @SerialName("aya_id")
    val id: Int,

    @SerialName("sura_id")
    val surahid: Int,

    @SerialName("aya_number")
    val ayahnumber: Int,

    @SerialName("aya_text")
    var ayahar: String,

    @SerialName("juz_id")
    val juzid: Int,

    @SerialName("translation_aya_text")
    var translateindo: String,

    @SerialName("words")
    var words: ArrayList<Word> = arrayListOf<Word>()
)

@Serializable
data class Word(

    @SerialName("_id")
    val id:Int = 0,

    @SerialName("surah_id")
    val suraid: Int = 0,

    @SerialName("verse_id")
    val ayahid: Int = 0,

    @SerialName("words_id")
    val position: Int = 0,

    val rootlettersid: Int? = 0,

    @SerialName("words_ar")
    val wordar: String? = null,

    @SerialName("translate_indo")
    val translateindo: String? = null,

    @SerialName("words_root")
    val rootletters: String? = null,

    @SerialName("verseNumber")
    val ayahnumber: Int = 0,
    )

@Serializable
data class RootWord(
    @SerialName("id")
    var id: Int= 0,

    @SerialName("root_letters")
    var rootletters : String?= null,

    @SerialName("general_meaning_en")
    var generalmeaningen: String?= null,

    @SerialName("general_meaning_id")
    var generalmeaningid: String?= null,

    @kotlinx.serialization.Transient
    var occurences: List<Word>? = null,
    )

@Serializable
data class SuratInfos (
    val msg: String,
    val data: List<SuratInfo>
)

@Serializable
data class SuratInfo (
    val id: Int,

    @SerialName("surat_name")
    val suratname: String,

    @SerialName("surat_text")
    val surattext: String,

    @SerialName("surat_terjemahan")
    val suratterjemahan: String,

    @SerialName("count_ayat")
    val countayat: Int,

    @SerialName("Juz")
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
data class Bookmarks (
    val data: ArrayList<Bookmark>
) {

    companion object {
        fun fromJson(json: String) = Json.decodeFromString<Bookmarks>(json)
        fun toJson(bookmarks: Bookmarks) = Json.encodeToString(bookmarks)
    }
}

