package com.michrohm.qqref.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.michrohm.qqref.Ayah
import com.michrohm.qqref.Bookmark
import com.michrohm.qqref.Quran
import com.michrohm.qqref.SurahInfo
import com.michrohm.qqref.Word
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class QuranViewModel(application: Application) : AndroidViewModel(application) {

    private val quran = Quran.getInstance(application)

    private val _surahs = MutableStateFlow<List<SurahInfo>>(emptyList())
    val surahs: StateFlow<List<SurahInfo>> = _surahs.asStateFlow()

    private val _selectedSurah = MutableStateFlow<SurahInfo?>(null)
    val selectedSurah: StateFlow<SurahInfo?> = _selectedSurah.asStateFlow()

    private val _selectedSurahTab = MutableStateFlow(0) // 0 = Daftar Surat, 1 = Surat, 2 = Pilih Ayat
    val selectedSurahTab: StateFlow<Int> = _selectedSurahTab.asStateFlow()

    private val _ayahs = MutableStateFlow<List<Ayah>>(emptyList())
    val ayahs: StateFlow<List<Ayah>> = _ayahs.asStateFlow()

    private val _pilihAyatResults = MutableStateFlow<List<Ayah>>(emptyList())
    val pilihAyatResults: StateFlow<List<Ayah>> = _pilihAyatResults.asStateFlow()

    private val _pilihAyatQuery = MutableStateFlow("2:255")
    val pilihAyatQuery: StateFlow<String> = _pilihAyatQuery.asStateFlow()

    private val _isPerKata = MutableStateFlow(false)
    val isPerKata: StateFlow<Boolean> = _isPerKata.asStateFlow()

    private val _targetWordId = MutableStateFlow(-1)
    val targetWordId: StateFlow<Int> = _targetWordId.asStateFlow()

    private val _targetAyahNumber = MutableStateFlow(1)
    val targetAyahNumber: StateFlow<Int> = _targetAyahNumber.asStateFlow()

    private val _bookmarks = MutableStateFlow<List<Bookmark>>(emptyList())
    val bookmarks: StateFlow<List<Bookmark>> = _bookmarks.asStateFlow()

    private val _activeWordDetail = MutableStateFlow<Word?>(null)
    val activeWordDetail: StateFlow<Word?> = _activeWordDetail.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _navigateToSurahEvent = MutableStateFlow(false)
    val navigateToSurahEvent: StateFlow<Boolean> = _navigateToSurahEvent.asStateFlow()

    private var searchJob: Job? = null

    init {
        viewModelScope.launch(Dispatchers.IO) {
            quran.prewarm()
        }
        loadSurahs()
        loadBookmarks()
        if (_pilihAyatQuery.value.isBlank()) {
            executePilihAyatQuery("2:255")
        }
    }

    private fun loadSurahs() {
        viewModelScope.launch(Dispatchers.IO) {
            val list = quran.getSurahs()
            _surahs.value = list
            if (list.isNotEmpty()) {
                selectSurah(1)
            }
        }
    }

    fun setSurahTab(tabIndex: Int) {
        _selectedSurahTab.value = tabIndex
    }

    fun selectSurah(surahId: Int, targetAyah: Int = 1) {
        viewModelScope.launch(Dispatchers.IO) {
            val surah = quran.getSurah(surahId)
            val ayahsList = quran.getAyahsForSurah(surahId)
            withContext(Dispatchers.Main) {
                _selectedSurah.value = surah
                _ayahs.value = ayahsList
                _targetAyahNumber.value = targetAyah
            }
        }
    }

    fun updateTargetData(surahId: Int, ayahNumber: Int, wordId: Int = -1, isPerKata: Boolean = true) {
        _isPerKata.value = isPerKata
        _targetWordId.value = wordId
        selectSurah(surahId, ayahNumber)
    }

    fun openAyahTarget(surahId: Int, ayahNumber: Int, wordId: Int = -1, isPerKata: Boolean = true) {
        updateTargetData(surahId, ayahNumber, wordId, isPerKata)
        _selectedSurahTab.value = 1 // Switch directly to Tab 1 (Surat View)
        _navigateToSurahEvent.value = true
    }

    fun onSurahNavigated() {
        _navigateToSurahEvent.value = false
    }

    fun searchAyat(queryFormatted: String) {
        Log.d("QQRefIntent", "searchAyat called with queryFormatted: '$queryFormatted'")
        _pilihAyatQuery.value = queryFormatted
        _selectedSurahTab.value = 2 // Switch directly to Tab 2 (Pilih Ayat)
        _navigateToSurahEvent.value = true
        executePilihAyatQuery(queryFormatted)
    }

    fun executePilihAyatQuery(queryText: String) {
        Log.d("QQRefIntent", "executePilihAyatQuery queryText: '$queryText'")
        _pilihAyatQuery.value = queryText
        if (queryText.isBlank()) {
            _pilihAyatResults.value = emptyList()
            return
        }

        searchJob?.cancel()
        searchJob = viewModelScope.launch(Dispatchers.IO) {
            val list = quran.loadAyahsList(queryText)
            withContext(Dispatchers.Main) {
                Log.d("QQRefIntent", "executePilihAyatQuery loaded ${list.size} ayahs for query '$queryText'")
                _pilihAyatResults.value = list
            }
        }
    }

    fun togglePerKata(enabled: Boolean) {
        _isPerKata.value = enabled
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun showWordDetail(word: Word?) {
        _activeWordDetail.value = word
    }

    fun loadBookmarks() {
        viewModelScope.launch(Dispatchers.IO) {
            val list = quran.getBookmarks()
            withContext(Dispatchers.Main) {
                _bookmarks.value = list
            }
        }
    }

    fun addBookmark(surahId: Int, ayahNumber: Int, desc: String) {
        viewModelScope.launch(Dispatchers.IO) {
            quran.addBookmark(surahId, ayahNumber, desc)
            loadBookmarks()
        }
    }

    fun updateBookmark(surahId: Int, ayahNumber: Int, desc: String) {
        viewModelScope.launch(Dispatchers.IO) {
            quran.updateBookmark(surahId, ayahNumber, desc)
            loadBookmarks()
        }
    }

    fun deleteBookmark(surahId: Int, ayahNumber: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            quran.deleteBookmark(surahId, ayahNumber)
            loadBookmarks()
        }
    }
}
