package com.michrohm.qqtab.asmaulhusna

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

class AsmaData {
}

@Serializable
data class Asmas(val data: ArrayList<Asma>) {

    companion object {
        fun fromJson(json: String) = Json.decodeFromString<Asmas>(json)
    }
}

@Serializable
data class Asma(
    @SerialName("urutan")
    val no: Int,

    @SerialName("latin")
    val latin: String,

    @SerialName("arab")
    val arab: String,

    @SerialName("arti")
    val arti: String
)
