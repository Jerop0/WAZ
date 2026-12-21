package com.wadhakkir.feature.worship.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.component.WaTimePickerDialog
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.worship.data.WorshipReminderPrefs
import com.wadhakkir.feature.worship.domain.WorshipReminderSettings
import java.time.DayOfWeek

private val WEEKDAYS = listOf(
    DayOfWeek.SATURDAY to "السبت", DayOfWeek.SUNDAY to "الأحد", DayOfWeek.MONDAY to "الاثنين", DayOfWeek.TUESDAY to "الثلاثاء",
    DayOfWeek.WEDNESDAY to "الأربعاء", DayOfWeek.THURSDAY to "الخميس", DayOfWeek.FRIDAY to "الجمعة",
)

private fun timeAr(minute: Int): String {
    val h = minute / 60
    val m = minute % 60
    val h12 = if (h % 12 == 0) 12 else h % 12
    return "${WaDates.formatNumber(h12.toLong())}:${WaDates.formatNumber(m.toLong()).padStart(2, '٠')} ${if (h < 12) "ص" else "م"}"
}

/**
 * تذكيرات العبادات: Duha, night prayer, the last third, Witr and the work intention. All off by default.
 * Duha and the last third follow the city's prayer times; the others use the user's own times. Quiet hours
 * from the notifications settings are respected. [onChanged] re-arms the alarm.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorshipRemindersScreen(prefs: WorshipReminderPrefs, cityConfigured: Boolean, onChanged: () -> Unit, onBack: () -> Unit) {
    val s by prefs.settings.collectAsState(initial = prefs.current())
    var picking by remember { mutableStateOf<String?>(null) }
    fun set(change: (WorshipReminderSettings) -> WorshipReminderSettings) { prefs.update(change); onChanged() }

    WaScreen(title = "تذكيرات العبادات", onBack = onBack) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(WaTheme.spacing.md),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.md),
        ) {
            Text("كل التذكيرات مطفأة حتى تفعّلها. تحترم أوقات الهدوء في إعدادات الإشعارات.",
                style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
            if (!cityConfigured) {
                Text("حدّد مدينتك في الصلاة ليُحسب وقت الضحى والثلث الأخير.", style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.warning)
            }
            Toggle("صلاة الضحى", "في منتصف وقت الضحى: بعد الشروق بـ${WaDates.formatNumber(s.duhaStartAfterSunrise.toLong())} دقيقة إلى قبل الظهر بـ${WaDates.formatNumber(s.duhaEndBeforeDhuhr.toLong())} دقائق. لا تذكير عند الشروق.", s.duha) { on -> set { it.copy(duha = on) } }
            if (s.duha) {
                Row(horizontalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm)) {
                    listOf(15, 20, 30).forEach { m ->
                        FilterChip(selected = s.duhaStartAfterSunrise == m, onClick = { set { it.copy(duhaStartAfterSunrise = m) } },
                            label = { Text("بعد الشروق ${WaDates.formatNumber(m.toLong())} د") })
                    }
                }
            }
            Toggle("قيام الليل", "الساعة ${timeAr(s.nightMinute)}", s.night, onTime = { picking = "night" }) { on -> set { it.copy(night = on) } }
            Toggle("الثلث الأخير من الليل", "يُحسب كل ليلة من المغرب إلى الفجر في مدينتك.", s.lastThird) { on -> set { it.copy(lastThird = on) } }
            Toggle("صلاة الوتر", "الساعة ${timeAr(s.witrMinute)}", s.witr, onTime = { picking = "witr" }) { on -> set { it.copy(witr = on) } }
            Toggle("نية العمل", "الساعة ${timeAr(s.workMinute)} في الأيام المختارة", s.work, onTime = { picking = "work" }) { on -> set { it.copy(work = on) } }
            if (s.work) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm)) {
                    WEEKDAYS.forEach { (day, label) ->
                        FilterChip(selected = day in s.workDays, label = { Text(label) }, onClick = {
                            set { it.copy(workDays = if (day in it.workDays) it.workDays - day else it.workDays + day) }
                        })
                    }
                }
            }
        }
    }
    picking?.let { which ->
        val initial = when (which) { "night" -> s.nightMinute; "witr" -> s.witrMinute; else -> s.workMinute }
        WaTimePickerDialog(
            title = when (which) { "night" -> "وقت قيام الليل"; "witr" -> "وقت الوتر"; else -> "وقت نية العمل" },
            initialMinute = initial, use24h = false,
            onConfirm = { minute ->
                set { when (which) { "night" -> it.copy(nightMinute = minute); "witr" -> it.copy(witrMinute = minute); else -> it.copy(workMinute = minute) } }
                picking = null
            },
            onDismiss = { picking = null },
        )
    }
}

@Composable
private fun Toggle(title: String, subtitle: String, checked: Boolean, onTime: (() -> Unit)? = null, onToggle: (Boolean) -> Unit) {
    WaCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).let { if (onTime != null && checked) it.clickable(onClick = onTime) else it }) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
                Text(subtitle + if (onTime != null && checked) " · اضغط لتغيير الوقت" else "",
                    style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
            }
            Switch(checked = checked, onCheckedChange = onToggle)
        }
    }
}
