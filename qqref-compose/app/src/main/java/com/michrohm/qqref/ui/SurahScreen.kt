package com.michrohm.qqref.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.michrohm.qqref.Ayah
import com.michrohm.qqref.Word
import com.michrohm.qqref.ui.theme.GoldPrimary
import com.michrohm.qqref.ui.theme.LpmqFontFamily

data class BookmarkTargetInfo(
    val surahId: Int,
    val ayahNumber: Int,
    val surahName: String,
    val initialDescription: String,
    val isEditing: Boolean
)

fun copyAyahToClipboard(context: Context, surahName: String, ayah: Ayah) {
    val arText = if (ayah.ayaAr.isNotBlank()) ayah.ayaAr else ayah.words.joinToString(" ") { it.wordAr ?: "" }

    val textToCopy = "$arText\n" +
            "${ayah.translateIndo ?: ""}\n" +
            "($surahName ${ayah.surahId}:${ayah.ayaNumber})"

    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = ClipData.newPlainText("Ayah Text", textToCopy)
    clipboard.setPrimaryClip(clip)
    Toast.makeText(context, "Ayat disalin ke clipboard", Toast.LENGTH_SHORT).show()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SurahScreen(
    viewModel: QuranViewModel,
    onGoToRoot: (String) -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val surahs by viewModel.surahs.collectAsState()
    val selectedSurah by viewModel.selectedSurah.collectAsState()
    val selectedTabIndex by viewModel.selectedSurahTab.collectAsState()
    val ayahs by viewModel.ayahs.collectAsState()
    val pilihAyatResults by viewModel.pilihAyatResults.collectAsState()
    val pilihAyatQuery by viewModel.pilihAyatQuery.collectAsState()
    val isPerKata by viewModel.isPerKata.collectAsState()
    val targetWordId by viewModel.targetWordId.collectAsState()
    val targetAyahNumber by viewModel.targetAyahNumber.collectAsState()
    val activeWordDetail by viewModel.activeWordDetail.collectAsState()
    val bookmarks by viewModel.bookmarks.collectAsState()

    var searchQuery by remember { mutableStateOf("") }
    var pilihAyatInput by remember(pilihAyatQuery) { mutableStateOf(pilihAyatQuery) }
    var bookmarkTarget by remember { mutableStateOf<BookmarkTargetInfo?>(null) }

    val filteredSurahs = remember(surahs, searchQuery) {
        if (searchQuery.isBlank()) surahs
        else surahs.filter {
            val q = searchQuery.trim().lowercase()
            it.name.contains(q, ignoreCase = true) ||
                    it.translation.contains(q, ignoreCase = true) ||
                    it.id.toString() == q ||
                    "juz ${it.juz}".contains(q) ||
                    "juz${it.juz}".contains(q)
        }
    }

    val listState = rememberLazyListState()

    LaunchedEffect(selectedTabIndex, targetAyahNumber, selectedSurah?.id, ayahs) {
        if (selectedTabIndex == 1 && ayahs.isNotEmpty()) {
            val targetIdx = ayahs.indexOfFirst { it.ayaNumber == targetAyahNumber }
            if (targetIdx >= 0) {
                val offsetHeader = if (selectedSurah?.id != 1 && selectedSurah?.id != 9) 1 else 0
                listState.scrollToItem(targetIdx + offsetHeader)
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ScrollableTabRow(
            selectedTabIndex = selectedTabIndex,
            edgePadding = 8.dp
        ) {
            Tab(
                selected = selectedTabIndex == 0,
                onClick = { viewModel.setSurahTab(0) },
                text = { Text("Daftar Surat", maxLines = 1, softWrap = false) }
            )
            Tab(
                selected = selectedTabIndex == 1,
                onClick = { viewModel.setSurahTab(1) },
                text = { Text(selectedSurah?.name ?: "Surat", maxLines = 1, softWrap = false) }
            )
            Tab(
                selected = selectedTabIndex == 2,
                onClick = { viewModel.setSurahTab(2) },
                text = { Text("Pilih Ayat", maxLines = 1, softWrap = false) }
            )
            Tab(
                selected = selectedTabIndex == 3,
                onClick = { viewModel.setSurahTab(3) },
                text = { Text("Bookmark", maxLines = 1, softWrap = false) }
            )
        }

        when (selectedTabIndex) {
            0 -> {
                // Tab 1: Daftar Surat
                Column(modifier = Modifier.padding(16.dp)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Cari Surat (Nama / Nomor / Juz)...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Clear, contentDescription = "Clear")
                                }
                            }
                        },
                        singleLine = true
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(filteredSurahs, key = { it.id }) { surah ->
                            Card(
                                onClick = {
                                    viewModel.selectSurah(surah.id)
                                    viewModel.setSurahTab(1)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .padding(16.dp)
                                        .fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .background(
                                                MaterialTheme.colorScheme.primaryContainer,
                                                RoundedCornerShape(8.dp)
                                            )
                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = "${surah.id}",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }

                                    Spacer(modifier = Modifier.width(16.dp))

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = surah.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${surah.translation} • ${surah.ayahCount} Ayat • Juz ${surah.juz}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    Text(
                                        text = surah.text,
                                        fontFamily = LpmqFontFamily,
                                        fontSize = 22.sp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
            1 -> {
                // Tab 2: Surat View
                selectedSurah?.let { surah ->
                    Column(modifier = Modifier.fillMaxSize()) {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(2.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
                        ) {
                            Row(
                                modifier = Modifier
                                    .padding(2.dp)
                                    .fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                /*
                                Column {
                                    Text(
                                        text = "Surat ${surah.id}. ${surah.name}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${surah.translation} • ${surah.ayahCount} Ayat • Juz ${surah.juz}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                 */

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Per kata", style = MaterialTheme.typography.bodySmall)
                                    androidx.compose.material3.Switch(
                                        checked = isPerKata,
                                        onCheckedChange = { viewModel.togglePerKata(it) }
                                    )
                                }
                            }
                        }

                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 2.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            if (surah.id != 1 && surah.id != 9) {
                                item(key = "basmallah_header") {
                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 2.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(2.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Text(
                                                text = "بِسْمِ اللّٰهِ الرَّحْمٰنِ الرَّحِيْمِ",
                                                fontFamily = LpmqFontFamily,
                                                fontSize = 26.sp,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                            }

                            items(ayahs, key = { it.ayaNumber }) { ayah ->
                                val existingBm = bookmarks.find { it.surahId == surah.id && it.ayahNumber == ayah.ayaNumber }
                                val isBookmarked = existingBm != null

                                AyahCard(
                                    ayah = ayah,
                                    surahName = surah.name,
                                    isPerKata = isPerKata,
                                    targetWordId = targetWordId,
                                    isBookmarked = isBookmarked,
                                    onWordClick = { viewModel.showWordDetail(it) },
                                    onBookmarkClick = {
                                        bookmarkTarget = BookmarkTargetInfo(
                                            surahId = surah.id,
                                            ayahNumber = ayah.ayaNumber,
                                            surahName = surah.name,
                                            initialDescription = existingBm?.description ?: "last read",
                                            isEditing = isBookmarked
                                        )
                                    },
                                    onCopyClick = {
                                        copyAyahToClipboard(context, surah.name, ayah)
                                    }
                                )
                            }
                        }
                    }
                }
            }
            2 -> {
                // Tab 3: Pilih Ayat
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                ) {
                    Text(
                        text = "Pilih Ayat / Pencarian Ayat",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        text = "Format: 2:255 atau yasin:1-12 atau 11:4-5 atau 11:4,6",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedTextField(
                        value = pilihAyatInput,
                        onValueChange = {
                            pilihAyatInput = it
                            viewModel.executePilihAyatQuery(it)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("contoh: 2:255; 3:1-5; yasin:1-12") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (pilihAyatInput.isNotEmpty()) {
                                IconButton(onClick = {
                                    pilihAyatInput = ""
                                    viewModel.executePilihAyatQuery("")
                                }) {
                                    Icon(Icons.Default.Clear, contentDescription = "Clear")
                                }
                            }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                focusManager.clearFocus()
                                viewModel.executePilihAyatQuery(pilihAyatInput)
                            }
                        )
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Hasil (${pilihAyatResults.size} ayat)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Per kata", style = MaterialTheme.typography.bodySmall)
                            androidx.compose.material3.Switch(
                                checked = isPerKata,
                                onCheckedChange = { viewModel.togglePerKata(it) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(pilihAyatResults, key = { "${it.surahId}:${it.ayaNumber}" }) { ayah ->
                            val existingBm = bookmarks.find { it.surahId == ayah.surahId && it.ayahNumber == ayah.ayaNumber }
                            val isBookmarked = existingBm != null
                            val sName = surahs.find { it.id == ayah.surahId }?.name ?: "Surat ${ayah.surahId}"

                            AyahCard(
                                ayah = ayah,
                                surahName = sName,
                                isPerKata = isPerKata,
                                targetWordId = targetWordId,
                                isBookmarked = isBookmarked,
                                onWordClick = { viewModel.showWordDetail(it) },
                                onBookmarkClick = {
                                    bookmarkTarget = BookmarkTargetInfo(
                                        surahId = ayah.surahId,
                                        ayahNumber = ayah.ayaNumber,
                                        surahName = sName,
                                        initialDescription = existingBm?.description ?: "last read",
                                        isEditing = isBookmarked
                                    )
                                },
                                onCopyClick = {
                                    copyAyahToClipboard(context, sName, ayah)
                                },
                                onHeaderClick = {
                                    viewModel.openAyahTarget(ayah.surahId, ayah.ayaNumber, isPerKata = isPerKata)
                                }
                            )
                        }
                    }
                }
            }
            3 -> {
                // Tab 4: Bookmark
                BookmarkScreen(
                    viewModel = viewModel,
                    onNavigateToAyah = { surahId, ayahNumber ->
                        viewModel.openAyahTarget(surahId, ayahNumber, isPerKata = false)
                    }
                )
            }
        }
    }

    activeWordDetail?.let { word ->
        WordDetailSheet(
            word = word,
            onDismiss = { viewModel.showWordDetail(null) },
            onGoToRoot = { root ->
                viewModel.showWordDetail(null)
                onGoToRoot(root)
            }
        )
    }

    bookmarkTarget?.let { target ->
        BookmarkDialog(
            surahName = target.surahName,
            surahId = target.surahId,
            ayahNumber = target.ayahNumber,
            initialDescription = target.initialDescription,
            isEditing = target.isEditing,
            onSave = { desc ->
                if (target.isEditing) {
                    viewModel.updateBookmark(target.surahId, target.ayahNumber, desc)
                } else {
                    viewModel.addBookmark(target.surahId, target.ayahNumber, desc)
                }
                bookmarkTarget = null
            },
            onDelete = {
                viewModel.deleteBookmark(target.surahId, target.ayahNumber)
                bookmarkTarget = null
            },
            onDismiss = { bookmarkTarget = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun AyahCard(
    ayah: Ayah,
    surahName: String,
    isPerKata: Boolean,
    targetWordId: Int,
    isBookmarked: Boolean,
    onWordClick: (Word) -> Unit,
    onBookmarkClick: () -> Unit,
    onCopyClick: () -> Unit,
    onHeaderClick: (() -> Unit)? = null
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onHeaderClick != null) {
                    Modifier.clickable { onHeaderClick() }
                } else Modifier
            ),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(2.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(2.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "$surahName ${ayah.surahId}:${ayah.ayaNumber}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        if (onHeaderClick != null) {
                            Spacer(modifier = Modifier.width(2.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = "Buka di Surat",
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onCopyClick) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = "Copy Ayah",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onBookmarkClick) {
                        Icon(
                            imageVector = if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                            contentDescription = "Bookmark",
                            tint = if (isBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            if (!isPerKata) {
                Text(
                    text = ayah.ayaAr,
                    fontFamily = LpmqFontFamily,
                    fontSize = 24.sp,
                    lineHeight = 44.sp,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.End,
                    color = MaterialTheme.colorScheme.onSurface
                )
            } else {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Start,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        ayah.words.forEach { word ->
                            val isTargetWord = (targetWordId > 0 && word.id == targetWordId)
                            Card(
                                modifier = Modifier
                                    .padding(horizontal = 2.dp, vertical = 2.dp)
                                    .combinedClickable(
                                        onClick = { onWordClick(word) },
                                        onLongClick = { onWordClick(word) }
                                    ),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isTargetWord) GoldPrimary.copy(alpha = 0.3f) else MaterialTheme.colorScheme.surfaceVariant
                                ),
                                border = if (isTargetWord) BorderStroke(2.dp, GoldPrimary) else null
                            ) {
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = word.wordAr ?: "",
                                            fontFamily = LpmqFontFamily,
                                            fontSize = 22.sp,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = word.translateIndo ?: "",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = ayah.translateIndo ?: "",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
