package com.wadhakkir.feature.prayer.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.School
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaEmptyState
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.feature.content.data.ContentItemEntity
import com.wadhakkir.feature.content.data.ContentLibraryRepository
import com.wadhakkir.feature.content.data.ContentSection
import com.wadhakkir.feature.library.ui.ContentItemCard
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

/** The four distinct concepts, kept separate and in order (never merged into one list). */
val PRAYER_CATEGORIES: List<Pair<String, String>> = listOf(
    "prayer_conditions" to "شروط الصلاة",
    "prayer_pillars" to "أركان الصلاة",
    "prayer_obligations" to "واجبات الصلاة",
    "prayer_sunan" to "سنن الصلاة",
)

fun prayerCategoryTitle(id: String): String = PRAYER_CATEGORIES.firstOrNull { it.first == id }?.second ?: "أحكام الصلاة"

@Composable
fun PrayerLearningScreen(onBack: () -> Unit, onOpenCategory: (String) -> Unit) {
    WaScreen(title = "تعلّم أحكام الصلاة", onBack = onBack) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = WaTheme.spacing.md, end = WaTheme.spacing.md, bottom = WaTheme.spacing.xl, top = WaTheme.spacing.sm),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm),
        ) {
            item(key = "intro") {
                Text(
                    "أربعة أبواب منفصلة. يُذكر المصدر والمذهب المعتمد مع كل درس؛ وقد تختلف الأحكام بين المذاهب.",
                    style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary,
                    modifier = Modifier.padding(bottom = WaTheme.spacing.xs),
                )
            }
            items(PRAYER_CATEGORIES, key = { it.first }) { (id, title) ->
                WaCard(modifier = Modifier.clickable { onOpenCategory(id) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.School, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                        Spacer(Modifier.size(WaTheme.spacing.md))
                        Text(title, style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary, modifier = Modifier.weight(1f))
                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = null, tint = WaTheme.colors.textSecondary)
                    }
                }
            }
        }
    }
}

class PrayerLearningCategoryViewModel(repo: ContentLibraryRepository, topicId: String) : ViewModel() {
    val items: StateFlow<List<ContentItemEntity>> =
        repo.itemsByTopic(ContentSection.PRAYER_LEARNING, topicId)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}

@Composable
fun PrayerLearningCategoryScreen(
    viewModel: PrayerLearningCategoryViewModel,
    title: String,
    onBack: () -> Unit,
    onOpenItem: (Long) -> Unit,
) {
    val items by viewModel.items.collectAsStateWithLifecycle()
    WaScreen(title = title, onBack = onBack) { padding ->
        if (items.isEmpty()) {
            WaEmptyState(
                icon = Icons.Outlined.School,
                title = "لم تُضَف الدروس بعد",
                body = "سيضيف المشرف دروس «$title» مع ذكر المصدر والمذهب المعتمد.",
                modifier = Modifier.padding(padding),
            )
            return@WaScreen
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = WaTheme.spacing.md, end = WaTheme.spacing.md, bottom = WaTheme.spacing.xl, top = WaTheme.spacing.sm),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm),
        ) {
            items(items, key = { it.id }) { item -> ContentItemCard(item, onClick = { onOpenItem(item.id) }) }
        }
    }
}
