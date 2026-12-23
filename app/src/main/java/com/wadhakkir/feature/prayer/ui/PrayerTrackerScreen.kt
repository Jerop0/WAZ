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
import com.wadhakkir.feature.prayer.data.AdhanPrefs
import com.wadhakkir.feature.prayer.data.CalculationMethod
import com.wadhakkir.feature.prayer.data.Cities
import com.wadhakkir.feature.prayer.data.City
import com.wadhakkir.feature.prayer.data.CityRepository
import com.wadhakkir.feature.prayer.data.PrayerLocation
import com.wadhakkir.feature.prayer.data.PrayerLocationPrefs
import com.wadhakkir.feature.prayer.data.PrayerReminderScheduler
import com.wadhakkir.feature.prayer.data.PrayerRepository
import com.wadhakkir.feature.prayer.data.PrayerTimeEntity
import com.wadhakkir.feature.prayer.domain.AdhanSettings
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
    val adhan: AdhanSettings = AdhanSettings(),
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
    private val adhanPrefs: AdhanPrefs,
    private val worshipScheduler: WorshipReminderScheduler,
) : ViewModel() {

    private val today = WaDates.todayEpochDay()
    val cities: List<City> get() = cityRepository.all()

    val state: StateFlow<PrayerTrackerState> = combine(
        repository.observeToday(today),
        locationPrefs.location,
        adhanPrefs.settings,
    ) { row, loc, adhan -> PrayerTrackerState(today, row, loc, adhan, loaded = true) }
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
        // The first place also picks the calculation authority of its country; later changes keep the user's choice.
        if (!locationPrefs.location.first().isConfigured) locationPrefs.setMethod(Cities.methodFor(cityRepository.all(), city))
        locationPrefs.setCity(city, fromDevice)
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

    fun setMethod(method: CalculationMethod) = save { locationPrefs.setMethod(method) }
    fun setAsrHanafi(hanafi: Boolean) = save { locationPrefs.setAsrHanafi(hanafi) }
    fun setRemindersEnabled(enabled: Boolean) = save { locationPrefs.setRemindersEnabled(enabled) }
    fun setAdvanceMinutes(minutes: Int) = save { locationPrefs.setAdvanceMinutes(minutes) }
    fun setAfterMinutes(minutes: Int) = save { locationPrefs.setAfterMinutes(minutes) }
    fun setCorrection(prayer: PrayerName, minutes: Int) = save { locationPrefs.setCorrection(prayer, minutes) }

    fun setAdhan(prayer: PrayerName, on: Boolean) = save {
        val current = adhanPrefs.settings.first()
        if (on && !current.enabled) {
            // Turning one prayer on while the Adhan is off starts with that prayer only.
            PrayerName.entries.forEach { adhanPrefs.setPrayer(it, it == prayer) }
            adhanPrefs.setEnabled(true)
        } else {
            adhanPrefs.setPrayer(prayer, on)
        }
    }

    fun setBefore(prayer: PrayerName, on: Boolean) = save { onlyThis(prayer, on) { p, v -> locationPrefs.setBefore(p, v) } }
    fun setAfter(prayer: PrayerName, on: Boolean) = save { onlyThis(prayer, on) { p, v -> locationPrefs.setAfter(p, v) } }

    /** One reminder switched on while all reminders are off: that one comes on alone. */
    private suspend fun onlyThis(prayer: PrayerName, on: Boolean, set: suspend (PrayerName, Boolean) -> Unit) {
        if (on && !locationPrefs.location.first().remindersEnabled) {
            PrayerName.entries.forEach {
                locationPrefs.setBefore(it, false)
                locationPrefs.setAfter(it, false)
            }
            locationPrefs.setRemindersEnabled(true)
        }
        set(prayer, on)
    }

    fun setDone(name: PrayerName, done: Boolean) {
        viewModelScope.launch { repository.setDone(today, name, done) }
    }
}

@Composable
fun PrayerTrackerScreen(viewModel: PrayerTrackerViewModel, onBack: () -> Unit, onOpenLearning: () -> Unit = {}, onOpenAdhan: () -> Unit = {}) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val actions = remember(viewModel) {
        PrayerActions(viewModel::setAdhan, viewModel::setBefore, viewModel::setAfter, viewModel::setCorrection)
    }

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
                        SectionHeader("الأذان والشروق والقيام")
                        Spacer(Modifier.height(WaTheme.spacing.xs))
                        Text("اختر الصلوات والصوت، وفعّل تنبيه الشروق وقيام الليل.",
                            style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary)
                    }
                }
                item(key = "reminders") {
                    PrayerRemindersCard(state.location, viewModel::setRemindersEnabled, viewModel::setAdvanceMinutes, viewModel::setAfterMinutes)
                }
                item(key = "each") { EachPrayerCard(state.location, state.adhan, actions) }
                item(key = "location") { LocationChooser(state.location, viewModel.cities, viewModel::selectCity, viewModel::selectDeviceFix) }
                item(key = "method") { MethodChooser(state.location, viewModel::setMethod, viewModel::setAsrHanafi) }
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

/** Today's sunrise and tonight's night, from the same place and method as the five prayers. */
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
