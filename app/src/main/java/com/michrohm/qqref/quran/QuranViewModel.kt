package com.michrohm.qqref.quran

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow

/** Where the Surat tab should go. byWord null = keep the per kata switch as it is. */
data class AyahTarget(val sura: Int, val ayah: Int, val word: Int = -1, val byWord: Boolean? = null)

/** Scroll state of the Surat list, see [QuranViewModel.suratScroll]. */
data class SuratScroll(val sura: Int, val row: Int, val offset: Int, val byWord: Boolean)

/**
 * State shared by QuranActivity and its tab fragments (`by activityViewModels()`).
 *
 * Why: Android creates and destroys the pager's fragments when it likes (tab switches, low
 * memory, process death), so the activity must not hold or look up fragment objects. Instead the
 * fragments ask this object to do things, and each fragment observes the state it shows whenever
 * its view exists. The ViewModel lives as long as the activity; the target is also kept in
 * [SavedStateHandle], so it survives Android killing the app in the background.
 */
class QuranViewModel(private val state: SavedStateHandle) : ViewModel() {

    /**
     * Latest ayah requested for the Surat tab. Stored as a new IntArray each time, so asking for
     * the same ayah twice still emits (and scrolls back there), like the old jumpToSurat did.
     */
    val target: Flow<AyahTarget> = state.getStateFlow(KEY_TARGET, intArrayOf(1, 1, -1, -1))
        .map { AyahTarget(it[0], it[1], it[2], if (it[3] < 0) null else it[3] == 1) }

    /** One-shot "show tab N" requests, collected by the activity. */
    private val tabs = Channel<Int>(Channel.CONFLATED)
    val tabRequests: Flow<Int> = tabs.receiveAsFlow()

    /**
     * Where the user has scrolled the Surat list to: list row, pixel offset of that row, per kata
     * on/off. Written by SuratFragment as you scroll, read when its view is rebuilt. Not a Flow on
     * purpose: saving it must not redraw anything. Cleared by [openAyah], so a new jump wins.
     */
    var suratScroll: SuratScroll?
        get() = state.get<IntArray>(KEY_SCROLL)?.let { SuratScroll(it[0], it[1], it[2], it[3] == 1) }
        set(v) {
            if (v == null) state.remove<IntArray>(KEY_SCROLL)
            else state[KEY_SCROLL] = intArrayOf(v.sura, v.row, v.offset, if (v.byWord) 1 else 0)
        }

    fun updateTargetData(t: AyahTarget) {
        suratScroll = null
        val bw = when (t.byWord) { null -> -1; true -> 1; false -> 0 }
        state[KEY_TARGET] = intArrayOf(t.sura, t.ayah, t.word, bw)
    }

    fun openAyah(t: AyahTarget) {
        updateTargetData(t)
        tabs.trySend(TAB_SURAT)
    }

    fun openAyah(sura: Int, ayah: Int) = openAyah(AyahTarget(sura, ayah))

    /** Bumped when a bookmark is added or edited; BookmarkFragment redraws on every change. */
    private val bookmarks = MutableStateFlow(0)
    val bookmarksVersion: StateFlow<Int> = bookmarks

    /** A bookmark was added or edited (Quran.bookmarksList already updated): show the list. */
    fun bookmarksChanged() {
        bookmarks.value++
        tabs.trySend(TAB_BOOKMARKS)
    }

    /** Active formatted query text for the Pilih Ayat tab search box. */
    val queryText: StateFlow<String> = state.getStateFlow(KEY_QUERY_TEXT, "")

    fun searchAyat(queryFormatted: String) {
        state[KEY_QUERY_TEXT] = queryFormatted
        tabs.trySend(TAB_AYAT)
    }

    companion object {
        const val TAB_SURAT = 1
        const val TAB_AYAT = 2
        const val TAB_BOOKMARKS = 3
        private const val KEY_TARGET = "target"
        private const val KEY_SCROLL = "suratScroll"
        private const val KEY_QUERY_TEXT = "queryText"
    }
}
