@file:OptIn(ExperimentalMaterial3Api::class)

package com.wadhakkir.feature.prayer.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.WbTwilight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wadhakkir.core.designsystem.component.SectionHeader
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.prayer.data.Cities
import com.wadhakkir.feature.prayer.data.City
import com.wadhakkir.feature.prayer.data.CityRepository
import com.wadhakkir.feature.prayer.data.PrayerLocation
import com.wadhakkir.feature.prayer.data.PrayerLocationPrefs
import com.wadhakkir.feature.prayer.data.PrayerReminderScheduler
import com.wadhakkir.feature.prayer.data.PrayerRepository
import com.wadhakkir.feature.prayer.data.PrayerTimeEntity
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.prayer.domain.PrayerTimes
import com.wadhakkir.feature.worship.data.WorshipReminderScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import com.wadhakkir.core.notifications.keepRunning
import java.time.ZoneId

private const val TAG = "WaPrayer"

private fun formatMinute(minute: Int?): String =
    if (minute == null) "—" else String.format(java.util.Locale("ar"), "%02d:%02d", minute / 60, minute % 60)

data class PrayerTrackerState(
    val today: Long = WaDates.todayEpochDay(),
    val row: PrayerTimeEntity? = null,
    val location: PrayerLocation = PrayerLocation(),
    /** False until the saved settings have been read, so the screen never shows a "choose your place" that is not needed. */
    val loaded: Boolean = false,
)

class PrayerTrackerViewModel(
    private val repository: PrayerRepository,
    private val cityRepository: CityRepository,
    private val locationPrefs: PrayerLocationPrefs,
    private val reminderScheduler: PrayerReminderScheduler,
    private val adhanScheduler: com.wadhakkir.feature.prayer.data.AdhanScheduler,
    private val fastingScheduler: com.wadhakkir.feature.fasting.data.FastingReminderScheduler,
    private val worshipScheduler: WorshipReminderScheduler,
) : ViewModel() {

    private val today = WaDates.todayEpochDay()
    val cities: List<City> get() = cityRepository.all()

    val state: StateFlow<PrayerTrackerState> = combine(
        repository.observeToday(today),
        locationPrefs.location,
    ) { row, loc -> PrayerTrackerState(today, row, loc, loaded = true) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PrayerTrackerState())

    init {
        recalc()
        viewModelScope.launch(Dispatchers.IO) { cityRepository.all() } // a long list: read it before the picker needs it
    }

    private fun tzHours(): Double {
        val zone = ZoneId.systemDefault()
        return zone.rules.getOffset(LocalDate.ofEpochDay(today).atTime(12, 0).atZone(zone).toInstant()).totalSeconds / 3600.0
    }

    private fun recalc() {
        viewModelScope.launch {
            val loc = locationPrefs.location.first()
            if (loc.isConfigured) repository.autofillTimes(today, loc, tzHours())
        }
    }

    private suspend fun refreshAlarms() = kotlinx.coroutines.withContext(Dispatchers.IO) {
        // Each family on its own: one that fails leaves the others armed and the screen open.
        keepRunning(TAG, "prayer alarms") { reminderScheduler.scheduleNext() }
        keepRunning(TAG, "adhkar alarms") { com.wadhakkir.feature.azkar.data.AdhkarDependencies.scheduler?.scheduleNext() }
        keepRunning(TAG, "adhan alarms") { adhanScheduler.scheduleNext() }
        keepRunning(TAG, "fasting alarms") { fastingScheduler.scheduleNext() }
        keepRunning(TAG, "worship alarms") { worshipScheduler.scheduleNext() }
    }

    fun selectCity(city: City) = saveCity(city, false)

    fun selectDeviceFix(city: City) = saveCity(city, true)

    private fun saveCity(city: City, fromDevice: Boolean) = save {
        locationPrefs.setCity(city, fromDevice, Cities.methodFor(cityRepository.all(), city))
    }

    /** Saves, recalculates today's times, then re-arms every alarm that depends on them. */
    private fun save(change: suspend () -> Unit) {
        viewModelScope.launch {
            change()
            val loc = locationPrefs.location.first()
            if (loc.isConfigured) repository.autofillTimes(today, loc, tzHours())
            refreshAlarms()
        }
    }

    fun setDone(name: PrayerName, done: Boolean) {
        viewModelScope.launch { repository.setDone(today, name, done) }
    }
}

@Composable
fun PrayerTrackerScreen(viewModel: PrayerTrackerViewModel, onBack: () -> Unit, onOpenLearning: () -> Unit = {}, onOpenAdhan: () -> Unit = {}) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    WaScreen(title = "الصلاة", onBack = onBack) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = WaTheme.spacing.md, end = WaTheme.spacing.md, bottom = WaTheme.spacing.xl, top = WaTheme.spacing.sm),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.md),
        ) {
            if (!state.loaded) return@LazyColumn
            if (!state.location.isConfigured) {
                item(key = "location") { LocationChooser(state.location, viewModel.cities, viewModel::selectCity, viewModel::selectDeviceFix) }
            }
            if (state.location.isConfigured) {
                item(key = "times") { TimesCard(state, viewModel) }
                item(key = "adhan") {
                    WaCard(modifier = Modifier.clickable(onClick = onOpenAdhan)) {
                        SectionHeader("تنبيهات الصلاة")
                        Spacer(Modifier.height(WaTheme.spacing.xs))
                        Text("التذكير قبل الصلاة وبعدها، وصوت الأذان، والتنبيه والهاتف صامت.",
                            style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary)
                    }
                }
                item(key = "location") { LocationChooser(state.location, viewModel.cities, viewModel::selectCity, viewModel::selectDeviceFix) }
            }
            item(key = "learning") {
                WaCard(modifier = Modifier.clickable(onClick = onOpenLearning)) {
                    SectionHeader("تعلّم أحكام الصلاة")
                    Spacer(Modifier.height(WaTheme.spacing.xs))
                    Text(
                        "شروط الصلاة، أركانها، واجباتها، وسننها — مع ذكر المصدر والمذهب.",
                        style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary,
                    )
                }
            }
        }
    }
}

/** Today's sunrise and tonight's night, from the same place as the five prayers. */
private data class DayExtras(val sunrise: Int?, val night: PrayerTimes.Night?)

private fun extrasOf(state: PrayerTrackerState): DayExtras {
    val loc = state.location
    val lat = loc.lat ?: return DayExtras(null, null)
    val lon = loc.lon ?: return DayExtras(null, null)
    val zone = ZoneId.systemDefault()
    val date = LocalDate.ofEpochDay(state.today)
    fun offset(day: LocalDate) = day.atTime(12, 0).atZone(zone).offset.totalSeconds / 3600.0
    val tomorrow = date.plusDays(1)
    val dawn = loc.timesOn(tomorrow, offset(tomorrow))[PrayerName.FAJR]
    val sunset = state.row?.minuteOf(PrayerName.MAGHRIB)
    val isha = state.row?.minuteOf(PrayerName.ISHA)
    return DayExtras(
        sunrise = PrayerTimes.sunrise(date, lat, lon, offset(date)),
        night = if (sunset != null && isha != null && dawn != null) PrayerTimes.night(date, zone, sunset, isha, dawn) else null,
    )
}

@Composable
private fun TimesCard(state: PrayerTrackerState, viewModel: PrayerTrackerViewModel) {
    val extras = remember(state) { extrasOf(state) }
    WaCard {
        SectionHeader("مواقيت اليوم")
        Text("${state.location.cityAr}، ${state.location.countryAr}", style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
        Spacer(Modifier.height(WaTheme.spacing.sm))
        PrayerName.entries.forEachIndexed { i, p ->
            if (i > 0) HorizontalDivider(color = WaTheme.colors.border)
            val done = state.row?.isDone(p) == true
            Row(
                Modifier.fillMaxWidth().clickable { viewModel.setDone(p, !done) }.padding(vertical = WaTheme.spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    if (done) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                    contentDescription = if (done) "تمت" else "لم تتم",
                    tint = if (done) WaTheme.colors.accent else WaTheme.colors.textSecondary,
                )
                Spacer(Modifier.size(WaTheme.spacing.sm))
                Text(p.labelAr, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f), color = WaTheme.colors.textPrimary)
                Text(formatMinute(state.row?.minuteOf(p)), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            }
            if (p == PrayerName.FAJR) {
                HorizontalDivider(color = WaTheme.colors.border)
                TimeOnlyRow("الشروق", extras.sunrise)
            }
        }
        HorizontalDivider(color = WaTheme.colors.border)
        TimeOnlyRow("منتصف الليل", extras.night?.middle)
        HorizontalDivider(color = WaTheme.colors.border)
        TimeOnlyRow("القيام: الثلث الأخير", extras.night?.lastThird)
    }
}

/** A time that is not one of the five prayers, so there is nothing to tick. */
@Composable
private fun TimeOnlyRow(label: String, minute: Int?) {
    Row(Modifier.fillMaxWidth().padding(vertical = WaTheme.spacing.sm), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.WbTwilight, contentDescription = null, tint = WaTheme.colors.textSecondary)
        Spacer(Modifier.size(WaTheme.spacing.sm))
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f), color = WaTheme.colors.textSecondary)
        Text(formatMinute(minute), style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textSecondary)
    }
}
