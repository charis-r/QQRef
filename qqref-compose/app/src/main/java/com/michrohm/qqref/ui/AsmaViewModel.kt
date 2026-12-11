package com.michrohm.qqref.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.michrohm.qqref.Asma
import com.michrohm.qqref.AsmaRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AsmaViewModel(application: Application) : AndroidViewModel(application) {

    private val _asmas = MutableStateFlow<List<Asma>>(emptyList())
    val asmas: StateFlow<List<Asma>> = _asmas.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    init {
        _asmas.value = AsmaRepository.getAsmas(application)
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }
}
