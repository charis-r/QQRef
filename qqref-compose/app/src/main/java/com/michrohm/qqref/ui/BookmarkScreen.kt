package com.michrohm.qqref.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.michrohm.qqref.Bookmark

@Composable
fun BookmarkScreen(
    viewModel: QuranViewModel,
    onNavigateToAyah: (surahId: Int, ayahNumber: Int) -> Unit
) {
    val bookmarks by viewModel.bookmarks.collectAsState()
    val surahs by viewModel.surahs.collectAsState()

    var editingBookmark by remember { mutableStateOf<Bookmark?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Text(
            text = "Bookmark Tersimpan",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(12.dp))

        if (bookmarks.isEmpty()) {
            Text(
                text = "Belum ada bookmark tersimpan.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(bookmarks, key = { "${it.surahId}:${it.ayahNumber}" }) { bm ->
                    val surahName = surahs.find { it.id == bm.surahId }?.name ?: "Surat ${bm.surahId}"

                    Card(
                        onClick = { onNavigateToAyah(bm.surahId, bm.ayahNumber) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier
                                .padding(16.dp)
                                .fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "$surahName (${bm.surahId}:${bm.ayahNumber})",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = if (bm.description.isNotBlank()) bm.description else "(Tanpa deskripsi)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (bm.description.isNotBlank()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                )
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { editingBookmark = bm }) {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = "Edit Deskripsi",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = {
                                    viewModel.deleteBookmark(bm.surahId, bm.ayahNumber)
                                }) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "Hapus",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editingBookmark?.let { bm ->
        val surahName = surahs.find { it.id == bm.surahId }?.name ?: "Surat ${bm.surahId}"
        BookmarkDialog(
            surahName = surahName,
            surahId = bm.surahId,
            ayahNumber = bm.ayahNumber,
            initialDescription = bm.description,
            isEditing = true,
            onSave = { newDesc ->
                viewModel.updateBookmark(bm.surahId, bm.ayahNumber, newDesc)
                editingBookmark = null
            },
            onDelete = {
                viewModel.deleteBookmark(bm.surahId, bm.ayahNumber)
                editingBookmark = null
            },
            onDismiss = { editingBookmark = null }
        )
    }
}
