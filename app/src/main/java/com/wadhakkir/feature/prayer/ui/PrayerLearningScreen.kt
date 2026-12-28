package com.wadhakkir.feature.prayer.ui

import com.wadhakkir.feature.share.domain.ShareText
import com.wadhakkir.feature.share.ui.CopyShareRow
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wadhakkir.core.designsystem.component.SectionHeader
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaEmptyState
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.prayer.data.PrayerLearningRepository

/** The four distinct concepts, kept separate and in order (never merged into one list). */
val PRAYER_CATEGORIES: List<Pair<String, String>> = listOf(
    "prayer_conditions" to "شروط الصلاة",
    "prayer_pillars" to "أركان الصلاة",
    "prayer_obligations" to "واجبات الصلاة",
    "prayer_sunan" to "سنن الصلاة",
)

@Composable
fun PrayerLearningScreen(onBack: () -> Unit, onOpenCategory: (String) -> Unit) {
    WaScreen(title = "تعلّم أحكام الصلاة", onBack = onBack) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = WaTheme.spacing.screenGutter, end = WaTheme.spacing.screenGutter, bottom = WaTheme.spacing.xl, top = WaTheme.spacing.sm),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm),
        ) {
            item(key = "intro") {
                Text(
                    "أربعة أبواب منفصلة. القوائم وفق المذهب الحنبلي؛ وقد تختلف الأحكام والأعداد بين المذاهب.",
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

@Composable
fun PrayerLearningCategoryScreen(repository: PrayerLearningRepository, categoryId: String, onBack: () -> Unit) {
    val lesson = remember(categoryId) { repository.lesson(categoryId) }
    WaScreen(title = lesson?.title ?: "أحكام الصلاة", onBack = onBack) { padding ->
        if (lesson == null || lesson.items.isEmpty()) {
            WaEmptyState(icon = Icons.Outlined.School, title = "غير متوفر", body = "تعذّر تحميل هذا الدرس.", modifier = Modifier.padding(padding))
            return@WaScreen
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = WaTheme.spacing.screenGutter, end = WaTheme.spacing.screenGutter, bottom = WaTheme.spacing.xl, top = WaTheme.spacing.sm),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm),
        ) {
            item(key = "head") {
                WaCard {
                    SectionHeader("${lesson.title} (${WaDates.formatNumber(lesson.items.size.toLong())})")
                    if (lesson.school.isNotBlank()) {
                        Spacer(Modifier.height(WaTheme.spacing.xs))
                        Text("المذهب: ${lesson.school}", style = MaterialTheme.typography.labelMedium, color = WaTheme.colors.accent)
                    }
                    if (lesson.note.isNotBlank()) {
                        Spacer(Modifier.height(WaTheme.spacing.xs))
                        Text(lesson.note, style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
                    }
                }
            }
            items(lesson.items.size, key = { it }) { i ->
                WaCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(28.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(WaDates.formatNumber((i + 1).toLong()), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        }
                        Spacer(Modifier.size(WaTheme.spacing.md))
                        Text(lesson.items[i], style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary, modifier = Modifier.weight(1f))
                    }
                    CopyShareRow(lesson.items[i]) {
                        ShareText.of(lesson.title, lesson.items[i], listOf(listOf(lesson.source, lesson.school).filter { it.isNotBlank() }.joinToString(" — ")))
                    }
                }
            }
            item(key = "src") {
                if (lesson.source.isNotBlank()) {
                    Text(
                        "المصدر: ${lesson.source}",
                        style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary,
                        modifier = Modifier.fillMaxSize().padding(top = WaTheme.spacing.sm), textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}
