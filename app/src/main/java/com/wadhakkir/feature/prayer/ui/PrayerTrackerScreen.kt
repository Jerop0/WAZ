package com.wadhakkir.feature.prayer.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.data.prefs.AppSettings
import com.wadhakkir.core.designsystem.component.WaCheckRow
import com.wadhakkir.core.designsystem.component.WaHint
import com.wadhakkir.core.designsystem.component.WaLinkRow
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.component.WaValueRow
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.notifications.keepRunning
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
import com.wadhakkir.feature.tasks.domain.TaskSchedule
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "WaPrayer"

data class PrayerTrackerState(
    val today: Long = WaDates.todayEpochDay(),
    val row: PrayerTimeEntity? = null,
    val location: PrayerLocation = PrayerLocation(),
    val use24h: Boolean = false,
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
    settings: Flow<AppSettings>,
) : ViewModel() {

    private val today = WaDates.todayEpochDay()
    val cities: List<City> get() = cityRepository.all()

    val state: StateFlow<PrayerTrackerState> = combine(
        repository.observeToday(today),
        locationPrefs.location,
        settings,
    ) { row, loc, s -> PrayerTrackerState(today, row, loc, s.use24hTime, loaded = true) }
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
        keepRunning(TAG, "adhan alarms") { adhanScheduler.scheduleNext() }
        keepRunning(TAG, "fasting alarms") { fastingScheduler.scheduleNext() }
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

/** «الصلاة»: today's times with the user's own marks, then the alerts, the rulings and the place. */
@Composable
fun PrayerTrackerScreen(viewModel: PrayerTrackerViewModel, onBack: () -> Unit, onOpenLearning: () -> Unit = {}, onOpenAdhan: () -> Unit = {}) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var changePlace by rememberSaveable { mutableStateOf(false) }
    WaScreen(title = "الصلاة", onBack = onBack) { padding ->
        if (!state.loaded) return@WaScreen
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = WaTheme.spacing.screenGutter)) {
            val known = state.location.isConfigured
            if (known) {
                Times(state, viewModel::setDone)
                Spacer(Modifier.height(18.dp))
                WaValueRow("المدينة", state.location.cityAr.orEmpty(), Modifier.testTag("change_place")) { changePlace = !changePlace }
            }
            if (!known || changePlace) {
                fun picked(save: () -> Unit) { save(); changePlace = false }
                LocationChooser(state.location, viewModel.cities, { c -> picked { viewModel.selectCity(c) } }, { c -> picked { viewModel.selectDeviceFix(c) } })
            }
            WaLinkRow("الأذان والإشعارات", about = "كم تنبيهًا، وصوته، والهاتف صامت", onClick = onOpenAdhan)
            WaLinkRow("تعلّم أحكام الصلاة", about = "الشروط والأركان والواجبات والسنن، مع المصدر والمذهب", onClick = onOpenLearning)
            Spacer(Modifier.height(32.dp))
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
private fun Times(state: PrayerTrackerState, onDone: (PrayerName, Boolean) -> Unit) {
    val extras = remember(state) { extrasOf(state) }
    WaHint(WaDates.formatDayFull(state.today) + "، اضغط الصلاة بعد أن تصليها.", Modifier.padding(vertical = 6.dp))
    fun clock(minute: Int?) = minute?.let { TaskSchedule.formatClock(it, state.use24h) } ?: "—"
    PrayerName.entries.forEach { p ->
        WaCheckRow(
            p.labelAr, state.row?.isDone(p) == true, Modifier.testTag("prayer_${p.name}"),
            trailing = { Text(clock(state.row?.minuteOf(p)), style = MaterialTheme.typography.titleLarge, color = WaTheme.colors.textPrimary) },
        ) { onDone(p, it) }
        if (p == PrayerName.FAJR) TimeOnly("الشروق", clock(extras.sunrise))
    }
    TimeOnly("منتصف الليل", clock(extras.night?.middle))
    TimeOnly("القيام: الثلث الأخير", clock(extras.night?.lastThird))
}

/** A time that is not one of the five prayers, so there is nothing to tick. */
@Composable
private fun TimeOnly(label: String, time: String) {
    Row(Modifier.fillMaxWidth().padding(start = 36.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary, modifier = Modifier.weight(1f))
        Text(time, style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary)
    }
    HorizontalDivider(color = WaTheme.colors.border)
}
