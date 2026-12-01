package com.wadhakkir.feature.azkar.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.Brightness3
import androidx.compose.material.icons.outlined.Mosque
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.WbTwilight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaEmptyState
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.azkar.data.AzkarItem
import com.wadhakkir.feature.azkar.data.AzkarRepository
import com.wadhakkir.feature.azkar.data.AzkarSection

private fun sectionIcon(id: String): ImageVector = when (id) {
    "morning" -> Icons.Outlined.WbSunny
    "evening" -> Icons.Outlined.WbTwilight
    "sleep" -> Icons.Outlined.NightsStay
    "mosque_enter", "mosque_exit" -> Icons.Outlined.Mosque
    else -> Icons.Outlined.Brightness3
}

@Composable
fun AzkarListScreen(repository: AzkarRepository, onBack: () -> Unit, onOpenSection: (String) -> Unit) {
    val sections = remember { repository.sections() }
    WaScreen(title = "الأذكار", onBack = onBack) { padding ->
        if (sections.isEmpty()) {
            WaEmptyState(title = "تعذّر تحميل الأذكار", body = "لم يُعثر على ملف الأذكار المرفق.", modifier = Modifier.padding(padding))
            return@WaScreen
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = WaTheme.spacing.md, end = WaTheme.spacing.md, bottom = WaTheme.spacing.xl, top = WaTheme.spacing.sm),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm),
        ) {
            items(sections, key = { it.id }) { s ->
                WaCard(modifier = Modifier.clickable { onOpenSection(s.id) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(sectionIcon(s.id), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                        Spacer(Modifier.size(WaTheme.spacing.md))
                        Column(Modifier.weight(1f)) {
                            Text(s.title, style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
                            Text("${WaDates.formatNumber(s.items.size.toLong())} ذكر", style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
                        }
                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = null, tint = WaTheme.colors.textSecondary)
                    }
                }
            }
            item(key = "source") {
                Text(
                    "المصدر: حصن المسلم.",
                    style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary,
                    modifier = Modifier.fillMaxWidth().padding(top = WaTheme.spacing.sm), textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
fun AzkarSectionScreen(repository: AzkarRepository, sectionId: String, onBack: () -> Unit) {
    val section = remember(sectionId) { repository.section(sectionId) }
    WaScreen(title = section?.title ?: "الأذكار", onBack = onBack) { padding ->
        if (section == null) {
            WaEmptyState(title = "غير متوفر", body = "لم يُعثر على هذا القسم.", modifier = Modifier.padding(padding))
            return@WaScreen
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = WaTheme.spacing.md, end = WaTheme.spacing.md, bottom = WaTheme.spacing.xl, top = WaTheme.spacing.sm),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.md),
        ) {
            if (section.note.isNotBlank()) {
                item(key = "note") {
                    Text(section.note, style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
                }
            }
            items(section.items.size, key = { it }) { i -> AzkarItemCard(section.items[i]) }
            item(key = "src") {
                Text("المصدر: ${section.source}", style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun AzkarItemCard(item: AzkarItem) {
    // Optional in-session counter: tap to count up to the source-stated repeat count.
    var done by remember { mutableStateOf(0) }
    val complete = done >= item.count
    WaCard(modifier = Modifier.clickable { if (!complete) done++ }) {
        Text(
            item.text,
            style = MaterialTheme.typography.titleMedium,
            color = if (complete) WaTheme.colors.textSecondary else WaTheme.colors.textPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(WaTheme.spacing.sm))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (item.count > 1) "التكرار: ${WaDates.formatNumber(item.count.toLong())}" else "مرة واحدة",
                style = MaterialTheme.typography.labelMedium, color = WaTheme.colors.accent, modifier = Modifier.weight(1f),
            )
            Text(
                if (complete) "تم" else "${WaDates.formatNumber(done.toLong())} / ${WaDates.formatNumber(item.count.toLong())}",
                style = MaterialTheme.typography.labelLarge,
                color = if (complete) WaTheme.colors.accent else MaterialTheme.colorScheme.primary,
            )
        }
    }
}
