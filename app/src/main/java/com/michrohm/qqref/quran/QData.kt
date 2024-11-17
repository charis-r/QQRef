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
    @SerialName("id")
    val id: Int,

    @SerialName("surahid")
    val surahid: Int,

    @SerialName("ayanumber")
    val ayahnumber: Int,

    @SerialName("ayahar")
    var ayahar: String,

    @SerialName("juzid")
    val juzid: Int,

    @SerialName("translateindo")
    var translateindo: String,

    @SerialName("words")
    var words: ArrayList<Word> = arrayListOf<Word>()
)

@Serializable
data class Word(

    @SerialName("id")
    val id:Int = 0,

    @SerialName("surahid")
    val surahid: Int = 0,

    @SerialName("ayahid")
    val ayahid: Int = 0,

    @SerialName("position")
    val position: Int = 0,

    @SerialName("rootlettersid")
    val rootlettersid: Int? = 0,

    @SerialName("wordar")
    val wordar: String? = null,

    @SerialName("translateindo")
    val translateindo: String? = null,

    @SerialName("rootletters")
    val rootletters: String? = null,

    @SerialName("ayahnumber")
    val ayahnumber: Int = 0,
    )

@Serializable
data class RootWord(
    @SerialName("id")
    var id: Int= 0,

    @SerialName("rootletters")
    var rootletters : String?= null,

    @SerialName("generalmeaningen")
    var generalmeaningen: String?= null,

    @SerialName("generalmeaningid")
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

    @SerialName("suratname")
    val suratname: String,

    @SerialName("surattext")
    val surattext: String,

    @SerialName("suratterjemahan")
    val suratterjemahan: String,

    @SerialName("countayat")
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

