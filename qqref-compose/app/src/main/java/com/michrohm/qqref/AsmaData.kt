package com.michrohm.qqref

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class Asma(
    val no: Int,
    val latin: String,
    val arab: String,
    val arti: String
)

object AsmaRepository {
    private var cachedAsmas: List<Asma>? = null

    fun getAsmas(context: Context): List<Asma> {
        cachedAsmas?.let { return it }
        val list = mutableListOf<Asma>()
        try {
            val jsonStr = context.assets.open("asmaulhusna.json").bufferedReader().use { it.readText() }
            val arr = if (jsonStr.trimStart().startsWith("{")) {
                val root = JSONObject(jsonStr)
                if (root.has("data")) root.getJSONArray("data") else JSONArray()
            } else {
                JSONArray(jsonStr)
            }
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    Asma(
                        no = obj.optInt("urutan", i + 1),
                        latin = obj.optString("latin", ""),
                        arab = obj.optString("arab", ""),
                        arti = obj.optString("arti", "")
                    )
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        cachedAsmas = list
        return list
    }
}
