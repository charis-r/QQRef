package com.michrohm.qqref.ui

import android.view.ViewGroup
import android.webkit.WebView
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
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
    val isReadingMode by viewModel.isReadingMode.collectAsState()
    val scrollToEntryIndex by viewModel.scrollToEntryIndex.collectAsState()
    val focusManager = LocalFocusManager.current
    val isDark = isSystemInDarkTheme()

    androidx.compose.runtime.LaunchedEffect(isDark) {
        viewModel.updateDarkTheme(isDark)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { viewModel.search(it, isDark = isDark) },
                modifier = Modifier.weight(1f),
                placeholder = {
                    Text(
                        if (isReadingMode) "Loncat ke kata/akar..."
                        else "Akar kata (mis. ر ح م), kata kamus, atau Latin..."
                    )
                },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { viewModel.search("", isDark = isDark) }) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear")
                        }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        focusManager.clearFocus()
                        viewModel.search(query, isDark = isDark)
                    }
                )
            )
            Spacer(modifier = Modifier.width(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Reading Mode", style = MaterialTheme.typography.labelSmall)
                Spacer(modifier = Modifier.width(4.dp))
                androidx.compose.material3.Switch(
                    checked = isReadingMode,
                    onCheckedChange = { viewModel.toggleReadingMode(isDark = isDark) }
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (isCandidatesVisible) {
            Text(
                text = if (candidates.isEmpty()) "Tidak ada kata yang cocok untuk \"$query\"."
                else "Kemungkinan kata untuk \"$query\" (ketuk untuk membuka):",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(8.dp))

            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(candidates) { cand ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.loadRoot(cand.root, isDark = isDark) }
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
                val particleCat = DictHtml.getParticleCategory(currentRoot!!)
                val headerText = if (particleCat != null) {
                    "${particleCat.label} ${particleCat.arabic}"
                } else if (currentRoot!!.startsWith("-")) {
                    "Tata Bahasa: -"
                } else {
                    "Akar Kata: $currentRoot"
                }
                Text(
                    text = headerText,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    fontFamily = LpmqFontFamily,
                    fontSize = 22.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
            }

            val isDark = isSystemInDarkTheme()

            Card(
                modifier = if (isReadingMode) {
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                } else {
                    Modifier
                        .fillMaxWidth()
                        .height(280.dp)
                },
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isDark) androidx.compose.ui.graphics.Color.Black else androidx.compose.ui.graphics.Color.White
                )
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            setBackgroundColor(android.graphics.Color.TRANSPARENT)
                            settings.javaScriptEnabled = true
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
                                WebSettingsCompat.setAlgorithmicDarkeningAllowed(settings, isDark)
                            } else if (WebViewFeature.isFeatureSupported(WebViewFeature.FORCE_DARK)) {
                                @Suppress("DEPRECATION")
                                WebSettingsCompat.setForceDark(settings, if (isDark) WebSettingsCompat.FORCE_DARK_ON else WebSettingsCompat.FORCE_DARK_OFF)
                            }
                            DictHtml.handleWordLinks(this) { s, a, wid ->
                                onNavigateToAyah(s, a, wid)
                            }
                        }
                    },
                    update = { webView ->
                        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
                            WebSettingsCompat.setAlgorithmicDarkeningAllowed(webView.settings, isDark)
                        } else if (WebViewFeature.isFeatureSupported(WebViewFeature.FORCE_DARK)) {
                            @Suppress("DEPRECATION")
                            WebSettingsCompat.setForceDark(webView.settings, if (isDark) WebSettingsCompat.FORCE_DARK_ON else WebSettingsCompat.FORCE_DARK_OFF)
                        }
                        var reloaded = false
                        if (htmlContent.isNotEmpty() && webView.tag != htmlContent) {
                            webView.tag = htmlContent
                            webView.loadDataWithBaseURL(
                                DictHtml.BASE_URL,
                                htmlContent,
                                "text/html",
                                "UTF-8",
                                null
                            )
                            reloaded = true
                        }
                        val targetIdx = scrollToEntryIndex
                        if (isReadingMode && targetIdx != null) {
                            val js = "var el = document.getElementById('entry-$targetIdx'); if (el) el.scrollIntoView({behavior:'smooth'});"
                            if (reloaded) {
                                webView.postDelayed({ webView.evaluateJavascript(js, null) }, 350)
                            } else {
                                webView.evaluateJavascript(js, null)
                            }
                            viewModel.clearScrollTarget()
                        }
                    }
                )
            }

            if (!isReadingMode) {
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
}
