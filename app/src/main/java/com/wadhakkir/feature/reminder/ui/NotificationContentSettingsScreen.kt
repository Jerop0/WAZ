package com.wadhakkir.feature.reminder.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.feature.content.data.ContentItemEntity
import com.wadhakkir.feature.content.data.ContentLibraryRepository
import com.wadhakkir.feature.content.data.ContentSection
import com.wadhakkir.feature.reminder.data.ContentNotificationSettings
import com.wadhakkir.feature.reminder.data.ReminderPreferencesRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class NotifContentUiState(
    val settings: ContentNotificationSettings = ContentNotificationSettings(),
    val items: List<ContentItemEntity> = emptyList(),
)

/**
 * Settings for blending offline content (Posts / Intention / Good Character) into the general
 * reminder stream. It only governs CONTENT selection; the 100-sentence catalog, prayer and adhkar
 * reminders, quiet hours, pause and schedules all live elsewhere and are untouched here.
 */
class NotificationContentSettingsViewModel(
    private val prefs: ReminderPreferencesRepository,
    private val content: ContentLibraryRepository,
) : ViewModel() {

    val state: StateFlow<NotifContentUiState> = combine(
        prefs.contentNotificationSettings,
        content.notifiableItems(),
    ) { s, items -> NotifContentUiState(s, items) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NotifContentUiState())

    fun setIncludeContent(v: Boolean) = viewModelScope.launch { prefs.setIncludeContentInReminders(v) }
    fun setSection(section: ContentSection, v: Boolean) = viewModelScope.launch { prefs.setContentSectionEnabled(section, v) }
    fun setEveryN(n: Int) = viewModelScope.launch { prefs.setContentEveryN(n) }
    fun setItemEligible(id: Long, v: Boolean) = viewModelScope.launch { content.setNotifyEligible(id, v) }
}

@Composable
fun NotificationContentSettingsScreen(
    viewModel: NotificationContentSettingsViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val s = state.settings

    WaScreen(title = "تذكيرات المحتوى", onBack = onBack) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = WaTheme.spacing.md, end = WaTheme.spacing.md, bottom = WaTheme.spacing.xl, top = WaTheme.spacing.sm),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.md),
        ) {
            item {
                WaCard {
                    SwitchRow(
                        title = "تضمين المنشورات في التذكيرات",
                        subtitle = "إلى جانب جُمل التذكير المئة. لا يؤثر على تذكيرات الصلاة أو الأذكار.",
                        checked = s.includeContent,
                        onCheckedChange = viewModel::setIncludeContent,
                    )
                }
            }

            item {
                WaCard {
                    Text("عدد التذكيرات لكل منشور", style = MaterialTheme.typography.titleSmall, color = WaTheme.colors.textPrimary)
                    Text(
                        "يظهر منشور واحد تقريبًا كل ${arabicNum(s.everyN)} تذكيرات، والباقي جُمل.",
                        style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary,
                    )
                    Spacer(Modifier.height(WaTheme.spacing.sm))
                    Row(horizontalArrangement = Arrangement.spacedBy(WaTheme.spacing.xs)) {
                        listOf(2, 3, 5, 7).forEach { n ->
                            FilterChip(
                                selected = s.everyN == n,
                                onClick = { viewModel.setEveryN(n) },
                                label = { Text("كل ${arabicNum(n)}") },
                            )
                        }
                    }
                }
            }

            item {
                WaCard {
                    Text("الأقسام", style = MaterialTheme.typography.titleSmall, color = WaTheme.colors.textPrimary)
                    Spacer(Modifier.height(WaTheme.spacing.xs))
                    SwitchRow("المنشورات", null, s.postsEnabled) { viewModel.setSection(ContentSection.POSTS, it) }
                    SwitchRow("النية", null, s.intentionEnabled) { viewModel.setSection(ContentSection.INTENTION, it) }
                    SwitchRow("حسن الخلق", null, s.characterEnabled) { viewModel.setSection(ContentSection.CHARACTER, it) }
                }
            }

            val grouped = state.items.groupBy { it.section }
            ContentSection.entries.forEach { section ->
                val items = grouped[section.name].orEmpty()
                if (items.isNotEmpty()) {
                    item(key = "hdr_${section.name}") {
                        Text(
                            sectionLabel(section),
                            style = MaterialTheme.typography.labelLarge,
                            color = WaTheme.colors.accent,
                            modifier = Modifier.padding(top = WaTheme.spacing.xs),
                        )
                    }
                    item(key = "card_${section.name}") {
                        WaCard {
                            items.forEachIndexed { i, item ->
                                if (i > 0) Spacer(Modifier.height(WaTheme.spacing.xs))
                                SwitchRow(item.titleAr, null, item.notifyEligible) { viewModel.setItemEligible(item.id, it) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SwitchRow(title: String, subtitle: String?, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

private fun sectionLabel(section: ContentSection): String = when (section) {
    ContentSection.POSTS -> "المنشورات"
    ContentSection.INTENTION -> "النية"
    ContentSection.CHARACTER -> "حسن الخلق"
    ContentSection.PRAYER_LEARNING -> "تعلّم الصلاة"
}

private fun arabicNum(n: Int): String = n.toString().map { "٠١٢٣٤٥٦٧٨٩"[it - '0'] }.joinToString("")
