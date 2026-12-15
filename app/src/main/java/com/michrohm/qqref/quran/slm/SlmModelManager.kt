package com.michrohm.qqref.quran.slm

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

object SlmModelManager {
    const val MODEL_FILENAME = "Qwen3-0.6B.litertlm"
    private const val MODEL_URL = "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/main/Qwen3-0.6B.litertlm"

    fun getModelFile(context: Context): File? {
        val file = File(context.filesDir, MODEL_FILENAME)
        if (file.exists() && file.length() > 100_000_000) {
            return file
        }
        val altFile = File(context.filesDir, "model.litertlm")
        if (altFile.exists() && altFile.length() > 100_000_000) {
            return altFile
        }
        return null
    }

    suspend fun downloadModel(context: Context, onProgress: (Int) -> Unit): File? = withContext(Dispatchers.IO) {
        val targetFile = File(context.filesDir, MODEL_FILENAME)
        val tmpFile = File(context.filesDir, "$MODEL_FILENAME.tmp")

        try {
            val url = URL(MODEL_URL)
            val connection = url.openConnection() as HttpURLConnection
            connection.connectTimeout = 15000
            connection.readTimeout = 30000
            connection.connect()

            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                return@withContext null
            }

            val totalSize = connection.contentLengthLong
            var downloaded = 0L

            connection.inputStream.use { input ->
                tmpFile.outputStream().use { output ->
                    val buffer = ByteArray(65536)
                    var read: Int
                    while (input.read(buffer).also { read = it } != -1) {
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (totalSize > 0) {
                            val percent = ((downloaded * 100) / totalSize).toInt()
                            onProgress(percent)
                        }
                    }
                }
            }

            if (tmpFile.renameTo(targetFile)) {
                targetFile
            } else {
                tmpFile.copyTo(targetFile, overwrite = true)
                tmpFile.delete()
                targetFile
            }
        } catch (ex: Exception) {
            tmpFile.delete()
            null
        }
    }
}
