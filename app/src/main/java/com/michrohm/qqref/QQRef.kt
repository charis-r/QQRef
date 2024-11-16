package com.michrohm.qqref

import android.app.Application
import android.content.Context
import com.michrohm.qqref.quran.DB_NAME
import com.michrohm.qqref.quran.Quran
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.zip.*

class QQRef : Application {
    constructor() : super() {

    }

    override fun onCreate() {
        super.onCreate()
        val context: Context = this
        Quran.init(context)

        val dbPath = context.getDatabasePath("quran.db").absolutePath
        if (!File(dbPath).exists()) {
            try {
                var inputStream = context.assets.open("${DB_NAME}.zip")
                val tempFile = File.createTempFile(DB_NAME, ".zip", context.cacheDir)
                var outputStream = FileOutputStream(tempFile)
                val buffer = ByteArray(1024)
                var length: Int
                while (inputStream.read(buffer).also { length = it } > 0) {
                    outputStream.write(buffer, 0, length)
                }
                outputStream.flush()
                outputStream.close()
                inputStream.close()

                val zipFile = tempFile
                val outputDirectory = File(dbPath)
                unzip(tempFile, outputDirectory)
            } catch (e: IOException) {
                e.printStackTrace()
            }
        }
    }


    fun unzip(zipFile: File, outputDirectory: File) {
        ZipInputStream(FileInputStream(zipFile)).use { zis ->
            var ze: ZipEntry?
            while (zis.nextEntry.also { ze = it } != null) {
                val fileName = ze!!.name
                val newFile = File(outputDirectory.parent, fileName)
                if (ze!!.isDirectory == true) {
                    newFile.mkdirs()
                } else {
                    FileOutputStream(newFile).use { fos ->
                        zis.copyTo(fos)
                    }
                }
                zis.closeEntry()
            }
        }
    }

}