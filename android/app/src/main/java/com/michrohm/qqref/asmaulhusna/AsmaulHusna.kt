package com.michrohm.qqref.asmaulhusna

import android.content.res.AssetManager

import java.util.ArrayList

class AsmaulHusna private constructor() {

    companion object {
        var asmas = Asmas(ArrayList<Asma>())


//        fun getAsma(no: Int): Asma {
//            return asmas.data[no - 1]
//        }

        fun loadAsmas(assets: AssetManager) {

            val jsonString =
                assets.open("asmaulhusna.json").bufferedReader().use { it.readText() }
            asmas = Asmas.fromJson(jsonString)
        }
    }
}