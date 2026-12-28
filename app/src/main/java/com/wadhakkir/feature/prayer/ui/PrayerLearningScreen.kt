package com.wadhakkir.feature.prayer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.wadhakkir.core.designsystem.component.CardPaddingWithActions
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaCards
import com.wadhakkir.core.designsystem.component.WaEmptyState
import com.wadhakkir.core.designsystem.component.WaHint
import com.wadhakkir.core.designsystem.component.WaIcons
import com.wadhakkir.core.designsystem.component.WaLinkRow
import com.wadhakkir.core.designsystem.component.WaRows
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.theme.WaReadingStyle
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.prayer.data.PrayerLearningRepository
import com.wadhakkir.feature.share.domain.ShareText
import com.wadhakkir.feature.share.ui.CopyShareRow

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
        WaCards(padding) {
            WaHint("أربعة أبواب منفصلة. القوائم وفق المذهب الحنبلي؛ وقد تختلف الأحكام والأعداد بين المذاهب.")
            WaRows { PRAYER_CATEGORIES.forEach { (id, title) -> WaLinkRow(title) { onOpenCategory(id) } } }
        }
    }
}

@Composable
fun PrayerLearningCategoryScreen(repository: PrayerLearningRepository, categoryId: String, onBack: () -> Unit) {
    val lesson = remember(categoryId) { repository.lesson(categoryId) }
    WaScreen(title = lesson?.title ?: "أحكام الصلاة", onBack = onBack) { padding ->
        if (lesson == null || lesson.items.isEmpty()) {
            WaEmptyState(icon = WaIcons.Mosque, title = "غير متوفر", body = "تعذّر تحميل هذا الدرس.", modifier = Modifier.padding(padding))
            return@WaScreen
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = WaTheme.spacing.screenGutter, end = WaTheme.spacing.screenGutter, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.cards),
        ) {
            item(key = "head") {
                WaCard(label = lesson.title, aside = WaDates.formatNumber(lesson.items.size.toLong())) {
                    if (lesson.school.isNotBlank()) {
                        Text("المذهب: ${lesson.school}", style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary, modifier = Modifier.padding(top = 4.dp))
                    }
                    if (lesson.note.isNotBlank()) WaHint(lesson.note, Modifier.padding(top = 4.dp))
                }
            }
            items(lesson.items.size, key = { it }) { i ->
                WaCard(padding = CardPaddingWithActions) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(WaDates.formatNumber(i + 1L), style = WaReadingStyle, color = WaTheme.colors.accent)
                        Text(lesson.items[i], style = WaReadingStyle, color = WaTheme.colors.textPrimary, modifier = Modifier.weight(1f))
                    }
                    CopyShareRow(lesson.items[i]) {
                        ShareText.of(lesson.title, lesson.items[i], listOf(listOf(lesson.source, lesson.school).filter { it.isNotBlank() }.joinToString(" — ")))
                    }
                }
            }
            if (lesson.source.isNotBlank()) item(key = "src") { WaHint("المصدر: ${WaDates.textDigits(lesson.source)}") }
        }
    }
}
