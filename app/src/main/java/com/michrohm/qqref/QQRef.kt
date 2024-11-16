package com.michrohm.qqref

import android.app.Application
import android.content.Context
import com.michrohm.qqref.quran.DB_NAME
import com.michrohm.qqref.quran.Quran
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

class QQRef : Application {
    constructor() : super(){

    }
    override fun onCreate() {
        super.onCreate()
        val context:Context = this
        Quran.init(context)
        copyDatabaseFromAssets(context)
        //Quran.loadSuratInfos(context)
        //Quran.getSuratInfo(context,1)
    }

    private fun copyDatabaseFromAssets(context: Context) {
        val dbPath = context.getDatabasePath("quran.db").absolutePath
        if (!File(dbPath).exists()) {
            try {
                val inputStream = context.assets.open(DB_NAME)
                val outputStream = FileOutputStream(dbPath)
                val buffer = ByteArray(1024)
                var length: Int
                while (inputStream.read(buffer).also { length = it } > 0) {
                    outputStream.write(buffer, 0, length)
                }
                outputStream.flush()
                outputStream.close()
                inputStream.close()
            } catch (e: IOException) {
                e.printStackTrace()
            }
        }
    }

}