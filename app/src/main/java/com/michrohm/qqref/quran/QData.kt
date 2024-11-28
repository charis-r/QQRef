package com.michrohm.qqref.quran

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json


@Serializable
data class Ayats(val data: List<Ayat>)

@Serializable
@Entity(tableName = "ayah")
data class Ayat(
    @SerialName("id")
    @ColumnInfo(name = "id")
    @PrimaryKey(autoGenerate = true)
    val id: Int,

    @SerialName("surahid")
    @ColumnInfo(name = "surahid")
    val surahid: Int,

    @SerialName("ayanumber")
    @ColumnInfo(name = "ayanumber")
    val ayahnumber: Int,

    @SerialName("ayahar")
    @ColumnInfo(name = "ayahar")
    var ayahar: String,

    @SerialName("juzid")
    val juzid: Int,

    @SerialName("translateindo")
    @ColumnInfo(name = "translateindo")
    var translateindo: String,

    @SerialName("words")
    var words: ArrayList<Word> = arrayListOf<Word>()
)

@Serializable
@Entity(tableName = "word")
data class Word(

    @SerialName("id")
    @PrimaryKey(autoGenerate = true)
    val id:Int = 0,

    @SerialName("surahid")
    @ColumnInfo(name = "surahid")
    val surahid: Int = 0,

    @SerialName("ayahid")
    @ColumnInfo(name = "ayahid")
    val ayahid: Int = 0,

    @SerialName("position")
    @ColumnInfo(name = "position")
    val position: Int = 0,

    @SerialName("rootlettersid")
    @ColumnInfo(name = "rootlettersid")
    val rootlettersid: Int? = 0,

    @SerialName("wordar")
    @ColumnInfo(name = "wordar")
    val wordar: String? = null,

    @SerialName("translateindo")
    @ColumnInfo(name = "translateindo")
    val translateindo: String? = null,

    @SerialName("rootletters")
    @ColumnInfo(name = "rootletters")
    val rootletters: String? = null,

    @SerialName("ayahnumber")
    @ColumnInfo(name = "ayahnumber")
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
@Entity(tableName = "suratinfo")
data class SuratInfo (

    @SerialName("id")
    @PrimaryKey(autoGenerate = true)
    val id: Int,

    @SerialName("suratname")
    @ColumnInfo(name = "suratname")
    val suratname: String,

    @SerialName("surattext")
    @ColumnInfo(name = "surattext")
    val surattext: String,

    @SerialName("suratterjemahan")
    @ColumnInfo(name = "suratterjemahan")
    val suratterjemahan: String,

    @SerialName("countayat")
    @ColumnInfo(name = "countayat")
    val countayat: Int,

    @SerialName("Juz")
    @ColumnInfo(name = "juz")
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

