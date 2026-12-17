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

    private val _isReadingMode = MutableStateFlow(false)
    val isReadingMode: StateFlow<Boolean> = _isReadingMode.asStateFlow()

    private val _scrollToEntryIndex = MutableStateFlow<Int?>(null)
    val scrollToEntryIndex: StateFlow<Int?> = _scrollToEntryIndex.asStateFlow()

    init {
        search("ر ح م")
    }

    fun toggleReadingMode(isDark: Boolean = false) {
        val next = !_isReadingMode.value
        _isReadingMode.value = next
        if (next) {
            _isCandidatesVisible.value = false
            viewModelScope.launch(Dispatchers.IO) {
                val entries = quran.getAllDictEntries()
                val fullHtml = quran.getFullDictHtml(isDark = isDark)
                val target = findEntryIndex(entries, _currentRoot.value ?: _query.value)
                withContext(Dispatchers.Main) {
                    _htmlContent.value = fullHtml
                    _scrollToEntryIndex.value = target
                }
            }
        } else {
            _scrollToEntryIndex.value = null
            val q = _currentRoot.value?.takeIf { it.isNotBlank() } ?: _query.value
            if (q.isNotBlank()) {
                loadRoot(q, isDark = isDark)
            }
        }
    }

    fun clearScrollTarget() {
        _scrollToEntryIndex.value = null
    }

    private fun findEntryIndex(entries: List<com.michrohm.qqref.DictEntry>, query: String): Int? {
        val q = query.trim()
        if (q.isEmpty()) return null
        val lower = q.lowercase()

        // 1. Direct match on headword, translation, or root
        var idx = entries.indexOfFirst {
            it.headword.lowercase().contains(lower) ||
                it.idTrans.lowercase().contains(lower) ||
                it.root.lowercase().contains(lower)
        }

        // 2. Flexible Latin root candidate match (e.g. "ramadhan" -> "ر م ض", "sholat" -> "ص ل و")
        if (idx == -1 && !q.startsWith("-") && LatinRoots.isLatin(q)) {
            val cands = quran.latinRootCandidates(q)
            if (cands.isNotEmpty()) {
                val bestRoot = cands.first().root
                idx = entries.indexOfFirst { it.root == bestRoot }
            }
        }

        // 3. Resolved Arabic root match
        if (idx == -1) {
            val resolved = quran.resolveRoot(q)
            if (resolved != null) {
                idx = entries.indexOfFirst { it.root == resolved }
            }
        }

        return if (idx != -1) idx else null
    }

    fun search(text: String, isDark: Boolean = false) {
        val q = text.trim()
        _query.value = if (q.startsWith("-")) "-" else q
        if (q.isEmpty()) return

        if (_isReadingMode.value) {
            viewModelScope.launch(Dispatchers.IO) {
                val entries = quran.getAllDictEntries()
                val idx = findEntryIndex(entries, q)
                withContext(Dispatchers.Main) {
                    if (idx != null) {
                        val e = entries[idx]
                        _currentRoot.value = e.root.ifEmpty { e.headword }
                        _scrollToEntryIndex.value = idx
                    }
                }
            }
            return
        }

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
        if (_isReadingMode.value) {
            viewModelScope.launch(Dispatchers.IO) {
                val html = quran.getFullDictHtml(isDark = isDark)
                withContext(Dispatchers.Main) {
                    _htmlContent.value = html
                }
            }
            return
        }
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
