package com.wadhakkir.feature.prayer.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import com.wadhakkir.core.designsystem.component.SectionHeader
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.prayer.data.PrayerLocation
import com.wadhakkir.feature.prayer.data.PrayerLocationPrefs
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.prayer.domain.QuietAlert
import com.wadhakkir.feature.worship.domain.WorshipTimes

/** One labelled switch, used across the prayer, Adhan and setup screens. */
@Composable
fun SettingSwitch(title: String, checked: Boolean, modifier: Modifier = Modifier, subtitle: String? = null, onChange: (Boolean) -> Unit) {
    Row(
        modifier.fillMaxWidth().toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = WaTheme.spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
fun SettingChoice(label: String, selected: Boolean, modifier: Modifier = Modifier, about: String? = null, onSelect: () -> Unit) {
    Row(
        modifier.fillMaxWidth().selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .padding(vertical = WaTheme.spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Column(Modifier.padding(start = WaTheme.spacing.sm)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary)
            if (about != null) Text(about, style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
        }
    }
}

/** Minutes before and after the prayer for the two long reminders. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PrayerRemindersCard(
    location: PrayerLocation,
    onEnabled: (Boolean) -> Unit,
    onAdvance: (Int) -> Unit,
    onAfter: (Int) -> Unit,
) {
    WaCard {
        SettingSwitch(
            "التذكير قبل الصلاة وبعدها", location.remindersEnabled,
            subtitle = "قبل الصلاة: النية والتهيؤ واسم من أسماء الله وآية. وبعدها: الأذكار وفوائدها.",
            onChange = onEnabled,
        )
        if (location.remindersEnabled) {
            Text("كم دقيقة قبل الأذان؟", style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textPrimary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm)) {
                WorshipTimes.PREPARATION_OPTIONS.forEach { m ->
                    FilterChip(selected = location.advanceMinutes == m, onClick = { onAdvance(m) },
                        label = { Text(WorshipTimes.minutesPhraseAr(m, WaDates::formatNumber)) })
                }
            }
            Text("كم دقيقة بعد الأذان؟", style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textPrimary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm)) {
                PrayerLocationPrefs.AFTER_OPTIONS.forEach { m ->
                    FilterChip(selected = location.afterMinutes == m, onClick = { onAfter(m) },
                        label = { Text(WorshipTimes.minutesPhraseAr(m, WaDates::formatNumber)) })
                }
            }
        }
    }
}

/** What the reminder before the Adhan does while the phone is silent or in Do Not Disturb. */
@Composable
fun QuietAlertCard(selected: QuietAlert, onListen: () -> Unit, onSelect: (QuietAlert) -> Unit) {
    WaCard {
        SectionHeader("قبل الأذان والهاتف صامت")
        Text(
            "إذا كان هاتفك على الصامت أو «عدم الإزعاج» قبل الأذان، فكيف ننبّهك؟",
            style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary,
        )
        QuietAlert.entries.forEach { choice ->
            SettingChoice(choice.labelAr, selected == choice, Modifier.testTag("quiet_${choice.name}"), about = choice.aboutAr) { onSelect(choice) }
        }
        TextButton(onClick = onListen) { Text("استمع إلى النغمة") }
        Text(
            "في «عدم الإزعاج» تعمل النغمة ويعمل الاهتزاز ما دمت تسمح فيه بالمنبّهات، ولا يعملان في «الصمت التام».",
            style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary,
        )
    }
}

/** What one prayer can change on its own. */
data class PrayerActions(
    val onBefore: (PrayerName, Boolean) -> Unit,
    val onAfter: (PrayerName, Boolean) -> Unit,
)

/** The reminder before and after each prayer, for whoever wants them for some prayers only. */
@Composable
fun EachPrayerCard(location: PrayerLocation, actions: PrayerActions) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    WaCard {
        SectionHeader("تذكير صلاة بعينها")
        Text("كل الصلوات مفعّلة. افتح صلاة لإيقاف تذكيرها وحدها.",
            style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
        PrayerName.entries.forEachIndexed { i, prayer ->
            if (i > 0) HorizontalDivider(color = WaTheme.colors.border)
            val expanded = open == prayer.name
            Row(
                Modifier.fillMaxWidth().testTag("each_${prayer.name}").clickable { open = if (expanded) null else prayer.name }.padding(vertical = WaTheme.spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(prayer.labelAr, style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary, modifier = Modifier.weight(1f))
                Text(if (expanded) "إغلاق" else "تعديل", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
            if (expanded) {
                SettingSwitch("التذكير قبل الصلاة", location.remindersEnabled && prayer !in location.beforeOff) { actions.onBefore(prayer, it) }
                SettingSwitch("التذكير بعد الصلاة", location.remindersEnabled && prayer !in location.afterOff) { actions.onAfter(prayer, it) }
                Spacer(Modifier.height(WaTheme.spacing.sm))
            }
        }
    }
}
