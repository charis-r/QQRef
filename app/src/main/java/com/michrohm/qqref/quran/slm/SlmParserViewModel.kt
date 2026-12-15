package com.michrohm.qqref.quran.slm

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.michrohm.qqref.quran.AyahTarget
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SlmState(
    val hasModel: Boolean = false,
    val isDownloading: Boolean = false,
    val downloadProgress: Int = 0,
    val isReady: Boolean = false,
    val isParsing: Boolean = false,
    val target: AyahTarget? = null,
    val error: String? = null
)

class SlmParserViewModel(app: Application) : AndroidViewModel(app) {
    private val engine = SlmParserEngine(app.applicationContext)
    private val _state = MutableStateFlow(SlmState())
    val state: StateFlow<SlmState> = _state.asStateFlow()

    init {
        checkModelFile()
    }

    fun checkModelFile() {
        val file = SlmModelManager.getModelFile(getApplication())
        if (file != null) {
            _state.update { it.copy(hasModel = true, error = null) }
            engine.initializeAsync(file) { success ->
                _state.update { it.copy(isReady = success) }
            }
        } else {
            _state.update { it.copy(hasModel = false, isReady = false) }
        }
    }

    fun startModelDownload() {
        if (_state.value.isDownloading) return
        viewModelScope.launch {
            _state.update { it.copy(isDownloading = true, downloadProgress = 0, error = null) }
            val downloadedFile = SlmModelManager.downloadModel(getApplication()) { progress ->
                _state.update { it.copy(downloadProgress = progress) }
            }
            if (downloadedFile != null) {
                _state.update { it.copy(hasModel = true, isDownloading = false, downloadProgress = 100) }
                engine.initializeAsync(downloadedFile) { success ->
                    _state.update { it.copy(isReady = success) }
                }
            } else {
                _state.update { it.copy(isDownloading = false, error = "Gagal mengunduh model parser.") }
            }
        }
    }

    fun parseQuery(query: String, onComplete: (AyahTarget?) -> Unit) {
        val TAG = "MainActivity"
        try {
            val modelFile = SlmModelManager.getModelFile(getApplication())
            if (modelFile == null) {
                onComplete(null)
                return
            }

            if (!engine.isReady) {
                engine.initializeAsync(modelFile) { success ->
                    if (success) {
                        executeParse(query, onComplete)
                    } else {
                        onComplete(null)
                    }
                }
            } else {
                executeParse(query, onComplete)
            }
        } catch (ex: Exception) {
            Log.e(TAG,"parseQuery: "+ex.message)
        }
    }

    private fun executeParse(query: String, onComplete: (AyahTarget?) -> Unit) {
        _state.update { it.copy(isParsing = true, error = null) }
        engine.parseQueryAsync(query) { target ->
            _state.update { it.copy(isParsing = false, target = target) }
            onComplete(target)
        }
    }

    override fun onCleared() {
        super.onCleared()
        engine.release()
    }
}
