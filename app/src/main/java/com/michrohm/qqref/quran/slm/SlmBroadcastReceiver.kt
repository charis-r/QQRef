package com.michrohm.qqref.quran.slm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

class SlmBroadcastReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val query = intent.getStringExtra("query") ?: intent.getStringExtra("text") ?: ""

        if (query.isBlank()) {
            pendingResult.setResultData("Error: Empty query")
            pendingResult.finish()
            return
        }

        val engine = SlmParserEngine(context.applicationContext)
        val modelFile = SlmModelManager.getModelFile(context)

        if (modelFile == null) {
            pendingResult.setResultData("Error: Model file not found")
            pendingResult.finish()
            return
        }

        engine.initializeAsync(modelFile) { success ->
            if (!success) {
                pendingResult.setResultData("Error: Failed to initialize LiteRT engine")
                pendingResult.finish()
                return@initializeAsync
            }

            engine.parseQueryAsync(query) { target ->
                if (target != null) {
                    val json = "{\"surah\":${target.sura},\"ayah\":${target.ayah},\"word\":${target.word},\"byWord\":${target.byWord}}"
                    Log.i("SLM_JSON", json)
                    pendingResult.setResultData(json)
                } else {
                    pendingResult.setResultData("Error: SLM failed to parse reference")
                }
                engine.release()
                pendingResult.finish()
            }
        }
    }
}
