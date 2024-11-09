// To parse the JSON, install Klaxon and do:
//
//   val welcome4 = Welcome4.fromJson(jsonString)

package com.michrohm.qqref.quran

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json


@Serializable
data class Ayats(val data: List<Ayat>) {

    companion object {
        fun fromJson(json: String) = Json.decodeFromString<Ayats>(json)
    }
}

@Serializable
data class Ayat(
    @SerialName("aya_id")
    val ayaID: Int,

    @SerialName("aya_number")
    val ayaNumber: Int,

    @SerialName("aya_text")
    val ayaText: String,

    @SerialName("sura_id")
    val suraID: Int,

    @SerialName("juz_id")
    val juzID: Int,

    @SerialName("page_number")
    val pageNumber: Int,

    @SerialName("translation_aya_text")
    val translationAyaText: String,

    @SerialName("words")
    val words: ArrayList<Byword> = arrayListOf<Byword>()
)

@Serializable
data class Byword(

    @SerialName("_id")
    val id:Int = 0,

    @SerialName("surah_id")
    val surah_id: Int = 0,

    @SerialName("verse_id")
    val verse_id: Int = 0,

    @SerialName("words_id")
    val words_id: Int = 0,

    @SerialName("words_ar")
    val words_ar: String? = null,

    @SerialName("words_root")
    val words_root: String? = null,

    @SerialName("translate_indo")
    val translate_indo: String? = null,

    )

@Serializable
data class RootWord(
    @SerialName("id")
    var id: Int= 0,

    @SerialName("arabic")
    var arabic: String?= null,

    @SerialName("transliteration")
    var transliteration: String?= null,

    @SerialName("root_letters")
    var root_letters : String?= null,

    @SerialName("surah_ayah")
    var surah_ayah : String?= null,

    @SerialName("position")
    var position : Int= 0,

    @SerialName("translate_indo")
    var translate_indo: String?= null,

    @SerialName("general_meaning_en")
    var general_meaning_en: String?= null,

    @SerialName("general_meaning_id")
    var general_meaning_id: String?= null,
) {
    companion object {
        fun fromJson(json: String) = Json.decodeFromString<List<RootWord>>(json)
    }
}

@Serializable
data class SuratInfos (
    val msg: String,
    val data: List<SuratInfo>
) {

    companion object {
        fun fromJson(json: String) = Json.decodeFromString<SuratInfos>(json)
    }
}

@Serializable
data class SuratInfo (
    val id: Int,

    @SerialName("surat_name")
    val suratName: String,

    @SerialName("surat_text")
    val suratText: String,

    @SerialName("surat_terjemahan")
    val suratTerjemahan: String,

    @SerialName("count_ayat")
    val countAyat: Int,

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

