package com.michrohm.qqref.ui

import android.view.ViewGroup
import android.webkit.WebView
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.michrohm.qqref.DictHtml
import com.michrohm.qqref.ui.theme.LpmqFontFamily

@Composable
fun RootScreen(
    viewModel: RootViewModel,
    onNavigateToAyah: (surahId: Int, ayahNumber: Int, wordId: Int) -> Unit
) {
    val query by viewModel.query.collectAsState()
    val currentRoot by viewModel.currentRoot.collectAsState()
    val candidates by viewModel.candidates.collectAsState()
    val htmlContent by viewModel.htmlContent.collectAsState()
    val occurrences by viewModel.occurrences.collectAsState()
    val isCandidatesVisible by viewModel.isCandidatesVisible.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = { viewModel.search(it) },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Akar kata (mis. ر ح م), kata kamus, atau Latin (ramadhan)...") },
            trailingIcon = {
                IconButton(onClick = { viewModel.search(query) }) {
                    Icon(Icons.Default.Search, contentDescription = "Cari")
                }
            },
            singleLine = true
        )

        Spacer(modifier = Modifier.height(12.dp))

        if (isCandidatesVisible) {
            Text(
                text = if (candidates.isEmpty()) "Tidak ada akar kata yang cocok untuk \"$query\"."
                else "Kemungkinan akar kata untuk \"$query\" (ketuk untuk membuka):",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(8.dp))

            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(candidates) { cand ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.loadRoot(cand.root) }
                    ) {
                        Row(
                            modifier = Modifier
                                .padding(12.dp)
                                .fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = cand.root,
                                    fontFamily = LpmqFontFamily,
                                    fontSize = 22.sp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (cand.gloss.isNotEmpty()) {
                                    Text(
                                        text = cand.gloss,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                            Text(
                                text = "${cand.count} kali",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            }
        } else {
            if (!currentRoot.isNullOrEmpty()) {
                Text(
                    text = "Akar Kata: $currentRoot",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    fontFamily = LpmqFontFamily,
                    fontSize = 24.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
            }

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(280.dp)
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            DictHtml.handleWordLinks(this) { s, a, wid ->
                                onNavigateToAyah(s, a, wid)
                            }
                        }
                    },
                    update = { webView ->
                        if (htmlContent.isNotEmpty()) {
                            webView.loadDataWithBaseURL(
                                DictHtml.BASE_URL,
                                htmlContent,
                                "text/html",
                                "UTF-8",
                                null
                            )
                        }
                    }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Ditemukan: ${occurrences.size} kali di Al-Qur'an",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(8.dp))

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(occurrences, key = { it.id }) { word ->
                    Card(
                        onClick = { onNavigateToAyah(word.suraID, word.verseNumber, word.id) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .padding(12.dp)
                                .fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                            ) {
                                Text(
                                    text = "${word.suraID}:${word.verseNumber}:${word.wordPos}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }

                            Spacer(modifier = Modifier.weight(1f))

                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = word.wordAr ?: "",
                                    fontFamily = LpmqFontFamily,
                                    fontSize = 22.sp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = word.translateIndo ?: "",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
