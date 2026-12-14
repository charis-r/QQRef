package com.michrohm.qqref.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.michrohm.qqref.DictHtml
import com.michrohm.qqref.LatinRoots
import com.michrohm.qqref.Quran
import com.michrohm.qqref.Word
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class RootViewModel(application: Application) : AndroidViewModel(application) {

    private val quran = Quran.getInstance(application)

    private val _query = MutableStateFlow("ر ح م")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _currentRoot = MutableStateFlow<String?>(null)
    val currentRoot: StateFlow<String?> = _currentRoot.asStateFlow()

    private val _candidates = MutableStateFlow<List<LatinRoots.Candidate>>(emptyList())
    val candidates: StateFlow<List<LatinRoots.Candidate>> = _candidates.asStateFlow()

    private val _htmlContent = MutableStateFlow("")
    val htmlContent: StateFlow<String> = _htmlContent.asStateFlow()

    private val _occurrences = MutableStateFlow<List<Word>>(emptyList())
    val occurrences: StateFlow<List<Word>> = _occurrences.asStateFlow()

    private val _isCandidatesVisible = MutableStateFlow(false)
    val isCandidatesVisible: StateFlow<Boolean> = _isCandidatesVisible.asStateFlow()

    init {
        search("ر ح م")
    }

    fun search(text: String, isDark: Boolean = false) {
        val q = text.trim()
        _query.value = if (q.startsWith("-")) "-" else q
        if (q.isEmpty()) return

        viewModelScope.launch(Dispatchers.IO) {
            if (!q.startsWith("-") && LatinRoots.isLatin(q)) {
                val cands = quran.latinRootCandidates(q)
                withContext(Dispatchers.Main) {
                    _candidates.value = cands
                    _isCandidatesVisible.value = true
                }
            } else {
                loadRoot(q, isDark = isDark)
            }
        }
    }

    fun loadRoot(text: String, isDark: Boolean = false) {
        viewModelScope.launch(Dispatchers.IO) {
            val resolved = quran.resolveRoot(text)
            val root = resolved ?: text.trim()
            val html = quran.getRootDictHtml(root, isDark = isDark)
            val occs = quran.getRootOccurrences(root)

            withContext(Dispatchers.Main) {
                _currentRoot.value = root
                _htmlContent.value = html
                _occurrences.value = occs
                _isCandidatesVisible.value = false
            }
        }
    }

    fun updateDarkTheme(isDark: Boolean) {
        val root = _currentRoot.value ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val html = quran.getRootDictHtml(root, isDark = isDark)
            withContext(Dispatchers.Main) {
                _htmlContent.value = html
            }
        }
    }

    fun hideCandidates() {
        _isCandidatesVisible.value = false
    }
}
