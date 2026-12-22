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
import androidx.compose.ui.semantics.Role
import com.wadhakkir.core.designsystem.component.SectionHeader
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.prayer.data.CalculationMethod
import com.wadhakkir.feature.prayer.data.PrayerLocation
import com.wadhakkir.feature.prayer.data.PrayerLocationPrefs
import com.wadhakkir.feature.prayer.domain.AdhanSettings
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.worship.domain.NightAt
import com.wadhakkir.feature.worship.domain.WorshipReminderSettings
import com.wadhakkir.feature.worship.domain.WorshipTimes

fun methodLabel(m: CalculationMethod): String = when (m) {
    CalculationMethod.MWL -> "رابطة العالم الإسلامي"
    CalculationMethod.ISNA -> "أمريكا الشمالية (ISNA)"
    CalculationMethod.EGYPT -> "الهيئة المصرية العامة للمساحة"
    CalculationMethod.MAKKAH -> "أم القرى (مكة المكرمة)"
    CalculationMethod.KARACHI -> "جامعة العلوم الإسلامية (كراتشي)"
    CalculationMethod.TEHRAN -> "طهران"
    CalculationMethod.JAFARI -> "الجعفري"
    CalculationMethod.CUSTOM -> "مخصّص"
}

internal fun arNum(n: Int): String = WaDates.formatNumber(n.toLong())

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
fun SettingChoice(label: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .padding(vertical = WaTheme.spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(label, style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary,
            modifier = Modifier.padding(start = WaTheme.spacing.sm))
    }
}

@Composable
fun MethodChooser(location: PrayerLocation, onMethod: (CalculationMethod) -> Unit, onAsrHanafi: (Boolean) -> Unit) {
    WaCard {
        SectionHeader("طريقة الحساب")
        Text("اختر الجهة المعتمدة في بلدك.", style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
        CalculationMethod.entries.filter { it != CalculationMethod.CUSTOM }.forEach { m ->
            SettingChoice(methodLabel(m), location.calcMethod == m) { onMethod(m) }
        }
        HorizontalDivider(color = WaTheme.colors.border, modifier = Modifier.padding(vertical = WaTheme.spacing.sm))
        Text("وقت العصر", style = MaterialTheme.typography.titleSmall, color = WaTheme.colors.textPrimary)
        SettingChoice("الجمهور (المالكي والشافعي والحنبلي)", !location.asrHanafi) { onAsrHanafi(false) }
        SettingChoice("الحنفي", location.asrHanafi) { onAsrHanafi(true) }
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
            "تذكيرات الصلاة", location.remindersEnabled,
            subtitle = "قبل الصلاة: النية والتهيؤ واسم من أسماء الله وآية. وبعدها: الأذكار وفوائدها.",
            onChange = onEnabled,
        )
        if (location.remindersEnabled) {
            Text("قبل الصلاة بـ", style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textPrimary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm)) {
                WorshipTimes.PREPARATION_OPTIONS.forEach { m ->
                    FilterChip(selected = location.advanceMinutes == m, onClick = { onAdvance(m) },
                        label = { Text(WorshipTimes.minutesPhraseAr(m, WaDates::formatNumber)) })
                }
            }
            Text("بعد دخول الوقت بـ", style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textPrimary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm)) {
                PrayerLocationPrefs.AFTER_OPTIONS.forEach { m ->
                    FilterChip(selected = location.afterMinutes == m, onClick = { onAfter(m) },
                        label = { Text(WorshipTimes.minutesPhraseAr(m, WaDates::formatNumber)) })
                }
            }
        }
    }
}

/** What one prayer can change on its own. */
data class PrayerActions(
    val onAdhan: (PrayerName, Boolean) -> Unit,
    val onBefore: (PrayerName, Boolean) -> Unit,
    val onAfter: (PrayerName, Boolean) -> Unit,
    val onCorrection: (PrayerName, Int) -> Unit,
)

/** Per-prayer settings: Adhan, the reminder before, the reminder after, and a manual time correction. */
@Composable
fun EachPrayerCard(location: PrayerLocation, adhan: AdhanSettings, actions: PrayerActions) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    WaCard {
        SectionHeader("إعدادات كل صلاة")
        PrayerName.entries.forEachIndexed { i, prayer ->
            if (i > 0) HorizontalDivider(color = WaTheme.colors.border)
            val expanded = open == prayer.name
            val correction = location.corrections[prayer] ?: 0
            Row(
                Modifier.fillMaxWidth().clickable { open = if (expanded) null else prayer.name }.padding(vertical = WaTheme.spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(prayer.labelAr, style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary, modifier = Modifier.weight(1f))
                Text(if (expanded) "إغلاق" else "تعديل", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
            if (expanded) {
                SettingSwitch("الأذان عند دخول الوقت", adhan.isOn(prayer)) { actions.onAdhan(prayer, it) }
                SettingSwitch("التذكير قبل الصلاة", location.remindersEnabled && prayer !in location.beforeOff) { actions.onBefore(prayer, it) }
                SettingSwitch("التذكير بعد الصلاة", location.remindersEnabled && prayer !in location.afterOff) { actions.onAfter(prayer, it) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("تصحيح الوقت يدويًا", style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary)
                        Text(
                            when {
                                correction > 0 -> "متأخر ${WorshipTimes.minutesPhraseAr(correction, WaDates::formatNumber)}"
                                correction < 0 -> "متقدم ${WorshipTimes.minutesPhraseAr(-correction, WaDates::formatNumber)}"
                                else -> "بلا تصحيح"
                            },
                            style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary,
                        )
                    }
                    TextButton(onClick = { actions.onCorrection(prayer, correction - 1) }) { Text("− دقيقة") }
                    TextButton(onClick = { actions.onCorrection(prayer, correction + 1) }) { Text("+ دقيقة") }
                }
                Spacer(Modifier.height(WaTheme.spacing.sm))
            }
        }
    }
}

/** Sunrise and night prayer beside the five Adhans. They are alerts, not a call to an obligatory prayer. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SunriseNightAlertsCard(settings: WorshipReminderSettings, onPickTime: () -> Unit, onChange: ((WorshipReminderSettings) -> WorshipReminderSettings) -> Unit) {
    WaCard {
        SectionHeader("الشروق والقيام")
        SettingSwitch("الشروق", settings.sunrise, subtitle = "عند طلوع الشمس، مع ذكر وتنبيه إلى وقت الضحى") { on -> onChange { it.copy(sunrise = on) } }
        SettingSwitch("قيام الليل", settings.night) { on -> onChange { it.copy(night = on) } }
        if (settings.night) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm)) {
                NightAt.entries.forEach { at ->
                    FilterChip(
                        selected = settings.nightAt == at,
                        onClick = { onChange { it.copy(nightAt = at) }; if (at == NightAt.FIXED) onPickTime() },
                        label = { Text(if (at == NightAt.FIXED && settings.nightAt == at) minuteLabel(settings.nightMinute) else at.labelAr) },
                    )
                }
            }
        }
        SettingSwitch("الثلث الأخير من الليل", settings.lastThird, subtitle = "يُحسب كل ليلة من المغرب إلى الفجر") { on -> onChange { it.copy(lastThird = on) } }
    }
}

internal fun minuteLabel(minute: Int): String {
    val h = minute / 60
    val h12 = if (h % 12 == 0) 12 else h % 12
    return "${arNum(h12)}:${arNum(minute % 60).padStart(2, '٠')} ${if (h < 12) "ص" else "م"}"
}
