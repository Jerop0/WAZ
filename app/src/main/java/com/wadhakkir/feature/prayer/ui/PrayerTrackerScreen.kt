package com.wadhakkir.feature.prayer.ui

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wadhakkir.core.designsystem.component.SectionHeader
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.prayer.data.CalculationMethod
import com.wadhakkir.feature.prayer.data.PrayerRepository
import com.wadhakkir.feature.prayer.data.PrayerTimeEntity
import com.wadhakkir.feature.prayer.domain.PrayerConfig
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.prayer.domain.PrayerSchedule
import com.wadhakkir.feature.prayer.domain.PrayerStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** UI state for the prayer tracker. */
data class PrayerTrackerState(
    val today: Long = WaDates.todayEpochDay(),
    val nowMinute: Int = 0,
    val prayerRow: PrayerTimeEntity? = null,
    val status: List<PrayerStatus> = emptyList(),
    val method: String = CalculationMethod.MWL.name,
    val city: String = "",
    val country: String = "",
    val reminderEnabled: Boolean = true,
)

class PrayerTrackerViewModel(
    private val repository: PrayerRepository,
) : ViewModel() {

    private val nowFlow = MutableStateFlow(System.currentTimeMillis())

    val state: StateFlow<PrayerTrackerState> = combine(
        nowFlow,
        repository.observeToday(WaDates.todayEpochDay()),
    ) { now, row ->
        val today = WaDates.todayEpochDay()
        val zone = java.time.ZoneId.systemDefault()
        val localTime = java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalTime()
        val minute = localTime.hour * 60 + localTime.minute
        val times = PrayerName.entries.associateWith { row?.minuteOf(it) }
        val done = PrayerName.entries.filter { row?.isDone(it) == true }.toSet()
        val status = PrayerSchedule.status(times, done, row?.reminderEnabled ?: true, minute)
        PrayerTrackerState(
            today = today,
            nowMinute = minute,
            prayerRow = row,
            status = status,
            method = row?.method ?: CalculationMethod.MWL.name,
            city = row?.city ?: "",
            country = row?.country ?: "",
            reminderEnabled = row?.reminderEnabled ?: true,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PrayerTrackerState())

    fun refreshNow() { nowFlow.value = System.currentTimeMillis() }

    fun togglePrayer(name: PrayerName, done: Boolean) {
        viewModelScope.launch { repository.setDone(state.value.today, name, done) }
    }

    fun setConfig(method: String, city: String, country: String) {
        viewModelScope.launch {
            repository.setConfig(
                state.value.today,
                PrayerConfig(method = method, city = city.takeIf { it.isNotBlank() }, country = country.takeIf { it.isNotBlank() }, latitude = null, longitude = null),
                state.value.reminderEnabled,
            )
        }
    }

    fun setReminderEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setReminderEnabled(state.value.today, enabled) }
    }

    fun setTime(name: PrayerName, minute: Int?) {
        viewModelScope.launch { repository.setTime(state.value.today, name, minute) }
    }
}

@Composable
fun PrayerTrackerScreen(
    viewModel: PrayerTrackerViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    WaScreen(
        title = "صلاة اليوم",
        onBack = onBack,
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = WaTheme.spacing.md, end = WaTheme.spacing.md, bottom = WaTheme.spacing.xl),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.md),
        ) {
            item(key = "summary") {
                WaCard {
                    val done = state.prayerRow?.doneCount ?: 0
                    Text(
                        "أُدّيت ${WaDates.formatNumber(done.toLong())} من ٥ صلوات",
                        style = MaterialTheme.typography.titleMedium,
                        color = WaTheme.colors.textPrimary,
                    )
                    Spacer(Modifier.height(WaTheme.spacing.xs))
                    Text(
                        "سجّل كل صلاة بنفسك. لا نفترض صلاةً نيابةً عنك.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = WaTheme.colors.textSecondary,
                    )
                }
            }

            item(key = "prayers") {
                WaCard {
                    SectionHeader("الصلوات")
                    Spacer(Modifier.height(WaTheme.spacing.sm))
                    PrayerName.entries.forEachIndexed { index, name ->
                        if (index > 0) HorizontalDivider(color = WaTheme.colors.border)
                        val status = state.status.firstOrNull { it.name == name }
                        val done = status?.done ?: (state.prayerRow?.isDone(name) == true)
                        PrayerRow(
                            name = name,
                            scheduledMinute = status?.scheduledMinute ?: state.prayerRow?.minuteOf(name),
                            done = done,
                            overdue = status?.overdue ?: false,
                            onToggle = { viewModel.togglePrayer(name, !done) },
                            onTimeClick = { viewModel.setTime(name, (it + 30) % (24 * 60)) }, // simple rotate; real UI would use picker
                        )
                    }
                }
            }

            item(key = "settings") {
                WaCard {
                    SectionHeader("الإعدادات")
                    Spacer(Modifier.height(WaTheme.spacing.sm))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.LocationOn, contentDescription = null, tint = WaTheme.colors.textSecondary)
                        Spacer(Modifier.size(WaTheme.spacing.sm))
                        OutlinedTextField(
                            value = state.city,
                            onValueChange = { viewModel.setConfig(state.method, it, state.country) },
                            label = { Text("المدينة") },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(WaTheme.spacing.sm))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.LocationOn, contentDescription = null, tint = WaTheme.colors.textSecondary)
                        Spacer(Modifier.size(WaTheme.spacing.sm))
                        OutlinedTextField(
                            value = state.country,
                            onValueChange = { viewModel.setConfig(state.method, state.city, it) },
                            label = { Text("الدولة") },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(WaTheme.spacing.sm))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (state.reminderEnabled) Icons.Outlined.Notifications else Icons.Outlined.NotificationsOff,
                            contentDescription = null,
                            tint = WaTheme.colors.textSecondary,
                        )
                        Spacer(Modifier.size(WaTheme.spacing.sm))
                        Text("تذكير بالصلاة الفائتة", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        Switch(checked = state.reminderEnabled, onCheckedChange = { viewModel.setReminderEnabled(it) })
                    }
                }
            }
        }
    }
}

@Composable
private fun PrayerRow(
    name: PrayerName,
    scheduledMinute: Int?,
    done: Boolean,
    overdue: Boolean,
    onToggle: () -> Unit,
    onTimeClick: (Int) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(vertical = WaTheme.spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm),
    ) {
        IconButton(onClick = onToggle) {
            Icon(
                if (done) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                contentDescription = if (done) "تمت" else "لم تُؤدَّ بعد",
                tint = if (done) WaTheme.colors.accent else if (overdue) WaTheme.colors.error else WaTheme.colors.textSecondary,
                modifier = Modifier.size(28.dp),
            )
        }
        Column(Modifier.weight(1f)) {
            Text(name.labelAr, style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary)
            if (scheduledMinute != null) {
                Text(formatMinute(scheduledMinute), style = MaterialTheme.typography.labelMedium, color = if (overdue) WaTheme.colors.error else WaTheme.colors.textSecondary)
            }
        }
        IconButton(onClick = { scheduledMinute?.let { onTimeClick(it) } }) {
            Icon(Icons.Outlined.Schedule, contentDescription = "تعديل الوقت", tint = WaTheme.colors.textSecondary)
        }
    }
}

private fun formatMinute(minute: Int): String {
    val h = minute / 60
    val m = minute % 60
    return String.format("%02d:%02d", h, m)
}
