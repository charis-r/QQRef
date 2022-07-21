// To parse the JSON, install Klaxon and do:
//
//   val welcome4 = Welcome4.fromJson(jsonString)

package com.michrohm.qqtab

import com.beust.klaxon.*

private val klaxon = Klaxon()

data class Ayats(val data: List<Ayat>) {
    fun toJson() = klaxon.toJsonString(this)

    companion object {
        fun fromJson(json: String) = klaxon.parse<Ayats>(json)
    }
}

data class Ayat(
    @Json(name = "aya_id")
    val ayaID: Int,

    @Json(name = "aya_number")
    val ayaNumber: Int,

    @Json(name = "aya_text")
    val ayaText: String,

    @Json(name = "sura_id")
    val suraID: Int,

    @Json(name = "juz_id")
    val juzID: Int,

    @Json(name = "page_number")
    val pageNumber: Int,

    @Json(name = "translation_aya_text")
    val translationAyaText: String
)

data class SuratInfos (
    val msg: String,
    val data: List<SuratInfo>
) {
    fun toJson() = klaxon.toJsonString(this)

    companion object {
        fun fromJson(json: String) = klaxon.parse<SuratInfos>(json)
    }
}

data class SuratInfo (
    val id: Int,

    @Json(name = "surat_name")
    val suratName: String,

    @Json(name = "surat_text")
    val suratText: String,

    @Json(name = "surat_terjemahan")
    val suratTerjemahan: String,

    @Json(name = "count_ayat")
    val countAyat: Int,

    @Json(name = "Juz")
    val juz: String
)

