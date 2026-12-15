package com.michrohm.qqref.quran.slm

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.michrohm.qqref.quran.AyahTarget
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ClassifierState(
    val isReady: Boolean = false,
    val isClassifying: Boolean = false,
    val target: AyahTarget? = null
)

class IntentClassifierViewModel(app: Application) : AndroidViewModel(app) {
    private val engine = IntentClassifierEngine(app.applicationContext)
    private val _state = MutableStateFlow(ClassifierState())
    val state: StateFlow<ClassifierState> = _state.asStateFlow()

    init {
        val modelFile = SlmModelManager.getModelFile(app)
        engine.initializeAsync(modelFile) { success ->
            _state.update { it.copy(isReady = success) }
        }
    }

    fun classifyQuery(query: String, onComplete: (AyahTarget?) -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(isClassifying = true) }
            val target = engine.classifyAsync(query)
            _state.update { it.copy(isClassifying = false, target = target) }
            onComplete(target)
        }
    }

    override fun onCleared() {
        super.onCleared()
        engine.release()
    }
}
