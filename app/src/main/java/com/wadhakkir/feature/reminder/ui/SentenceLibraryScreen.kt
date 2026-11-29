@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.wadhakkir.feature.reminder.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wadhakkir.core.designsystem.component.SectionHeader
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.component.WaSecondaryButton
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.feature.reminder.domain.Sentence
import com.wadhakkir.feature.reminder.domain.SentenceCategory

/**
 * Library of all reminder sentences: built-in catalog, favorites, and user-created
 * sentences. User sentences can be added and deleted; catalog sentences can be
 * favorited.
 */
@Composable
fun SentenceLibraryScreen(viewModel: SentenceLibraryViewModel, onBack: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showAddDialog by remember { mutableStateOf(false) }

    WaScreen(
        title = "مكتبة الجمل",
        onBack = onBack,
        floatingActionButton = {
            FloatingActionButton(onClick = { showAddDialog = true }) {
                Icon(Icons.Outlined.Add, contentDescription = "إضافة جملة")
            }
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = WaTheme.spacing.md, end = WaTheme.spacing.md, bottom = WaTheme.spacing.xl),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.md),
        ) {
            item { FilterBar(state, viewModel) }
            item {
                SectionHeader(
                    when (state.filter) {
                        SentenceCategory.INTENTION -> "جمل النية"
                        SentenceCategory.HEREAFTER -> "جمل الآخرة"
                        null -> "كل الجمل"
                    }
                )
            }

            val sentences = buildList {
                addAll(state.catalog)
                addAll(state.userSentences)
            }.filter { sentence ->
                state.filter?.let { sentence.category == it } ?: true
            }.filter { sentence ->
                if (state.showOnlyFavorites) state.favorites.contains(sentence.ref) else true
            }

            if (sentences.isEmpty()) {
                item {
                    WaCard {
                        Text(
                            "لا توجد جمل مطابقة.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = WaTheme.colors.textSecondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            } else {
                items(sentences, key = { it.ref }) { sentence ->
                    SentenceCard(
                        sentence = sentence,
                        isFavorite = state.favorites.contains(sentence.ref),
                        onToggleFavorite = { viewModel.toggleFavorite(sentence) },
                        onDelete = if (sentence.source == com.wadhakkir.feature.reminder.domain.SentenceSource.USER) {
                            { viewModel.deleteUserSentence(sentence) }
                        } else null,
                    )
                }
            }
        }
    }

    if (showAddDialog) {
        AddSentenceDialog(
            onDismiss = { showAddDialog = false },
            onAdd = { text, category ->
                viewModel.addUserSentence(text, category)
                showAddDialog = false
            },
        )
    }
}

@Composable
private fun FilterBar(state: SentenceLibraryUiState, viewModel: SentenceLibraryViewModel) {
    WaCard {
        Text("التصفية", style = MaterialTheme.typography.labelLarge, color = WaTheme.colors.textSecondary)
        Spacer(Modifier.height(WaTheme.spacing.xs))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = state.filter == null,
                onClick = { viewModel.setFilter(null) },
                label = { Text("الكل") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = WaTheme.colors.surfaceSecondary,
                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                ),
            )
            FilterChip(
                selected = state.filter == SentenceCategory.INTENTION,
                onClick = { viewModel.setFilter(SentenceCategory.INTENTION) },
                label = { Text("النية") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = WaTheme.colors.surfaceSecondary,
                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                ),
            )
            FilterChip(
                selected = state.filter == SentenceCategory.HEREAFTER,
                onClick = { viewModel.setFilter(SentenceCategory.HEREAFTER) },
                label = { Text("الآخرة") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = WaTheme.colors.surfaceSecondary,
                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                ),
            )
            FilterChip(
                selected = state.showOnlyFavorites,
                onClick = { viewModel.toggleFavoritesOnly() },
                label = { Text("المفضلة فقط") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = WaTheme.colors.surfaceSecondary,
                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                ),
            )
        }
    }
}

@Composable
private fun SentenceCard(
    sentence: Sentence,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onDelete: (() -> Unit)?,
) {
    WaCard {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(
                    sentence.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = WaTheme.colors.textPrimary,
                    textAlign = TextAlign.Start,
                )
                Spacer(Modifier.height(WaTheme.spacing.xs))
                Text(
                    when (sentence.category) {
                        SentenceCategory.INTENTION -> "نية"
                        SentenceCategory.HEREAFTER -> "آخرة"
                    } + if (sentence.source == com.wadhakkir.feature.reminder.domain.SentenceSource.USER) " · منك" else " · تذكير تحريري",
                    style = MaterialTheme.typography.labelSmall,
                    color = WaTheme.colors.textSecondary,
                )
            }
            IconButton(onClick = onToggleFavorite) {
                Icon(
                    if (isFavorite) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
                    contentDescription = if (isFavorite) "إزالة من المفضلة" else "إضافة إلى المفضلة",
                    tint = if (isFavorite) WaTheme.colors.error else WaTheme.colors.textSecondary,
                )
            }
            if (onDelete != null) {
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.Delete, contentDescription = "حذف", tint = WaTheme.colors.error)
                }
            }
        }
    }
}

@Composable
private fun AddSentenceDialog(onDismiss: () -> Unit, onAdd: (String, SentenceCategory) -> Unit) {
    var text by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(SentenceCategory.INTENTION) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("جملة جديدة", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("نص الجملة") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    shape = MaterialTheme.shapes.medium,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = category == SentenceCategory.INTENTION, onClick = { category = SentenceCategory.INTENTION })
                    Text("نية", modifier = Modifier.padding(start = WaTheme.spacing.sm))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = category == SentenceCategory.HEREAFTER, onClick = { category = SentenceCategory.HEREAFTER })
                    Text("آخرة", modifier = Modifier.padding(start = WaTheme.spacing.sm))
                }
                Text(
                    "أضف تذكيرًا تحريريًا خاصًا بك. لا تنسخ نصوص دينية محمية دون التحقق من المصدر.",
                    style = MaterialTheme.typography.bodySmall,
                    color = WaTheme.colors.textSecondary,
                )
            }
        },
        confirmButton = {
            WaPrimaryButton(
                text = "إضافة",
                onClick = { if (text.isNotBlank()) onAdd(text, category) },
                enabled = text.isNotBlank(),
            )
        },
        dismissButton = { WaSecondaryButton(text = "إلغاء", onClick = onDismiss) },
        containerColor = MaterialTheme.colorScheme.surface,
    )
}
