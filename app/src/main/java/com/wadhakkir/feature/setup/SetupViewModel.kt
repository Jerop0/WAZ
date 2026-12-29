package com.wadhakkir.feature.setup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.data.prefs.AppPrefs
import com.wadhakkir.core.notifications.NotificationCoordinator
import com.wadhakkir.core.notifications.keepRunning
import com.wadhakkir.feature.alerts.AlertChoices
import com.wadhakkir.feature.alerts.AlertExtra
import com.wadhakkir.feature.alerts.AlertState
import com.wadhakkir.feature.notice.domain.NoticeForm
import com.wadhakkir.feature.prayer.data.Cities
import com.wadhakkir.feature.prayer.data.City
import com.wadhakkir.feature.prayer.data.CityRepository
import com.wadhakkir.feature.prayer.data.PrayerLocation
import com.wadhakkir.feature.prayer.data.PrayerLocationPrefs
import com.wadhakkir.feature.prayer.domain.AdhanCatalog
import com.wadhakkir.feature.prayer.domain.AlertMode
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.prayer.domain.SoundChoice
import com.wadhakkir.feature.prayer.domain.SoundMoment
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The first opening. Whoever updates from an older version sees [ALERTS] and [SOUND] once, and nothing else. */
enum class SetupStep(val titleAr: String) {
    CITY("أين تصلي؟"),
    ALERTS("كم تنبيهًا تريد؟"),
    SOUND("كيف ننبّهك؟"),
    DONE("كل شيء جاهز"),
    ;

    companion object {
        fun of(onlyAlerts: Boolean): List<SetupStep> = if (onlyAlerts) listOf(ALERTS, SOUND) else entries
    }
}

/** «صلاة العصر اليوم في القاهرة: ٢:٤٢»: the next prayer of today, or the first when all have passed. */
data class CityTime(val prayer: PrayerName, val minute: Int, val city: String) {
    companion object {
        fun of(place: PrayerLocation, date: LocalDate, now: LocalTime, zone: ZoneId): CityTime? {
            val city = place.cityAr ?: return null
            val offset = date.atTime(12, 0).atZone(zone).offset.totalSeconds / 3600.0
            val times = place.timesOn(date, offset)
            val clock = now.hour * 60 + now.minute
            val prayer = PrayerName.entries.firstOrNull { (times[it] ?: -1) > clock } ?: PrayerName.FAJR
            return times[prayer]?.let { CityTime(prayer, it, city) }
        }
    }
}

/**
 * The first opening, reopened from the settings at any time. Every choice is saved at once in the same stores the settings
 * use, so leaving half-way loses nothing; the alarms are armed whenever it is left.
 */
class SetupViewModel(
    private val appPrefs: AppPrefs,
    private val locationPrefs: PrayerLocationPrefs,
    private val choices: AlertChoices,
    val catalog: AdhanCatalog,
    private val cityRepository: CityRepository,
    private val coordinator: NotificationCoordinator,
) : ViewModel() {
    init { viewModelScope.launch(Dispatchers.IO) { cityRepository.all() } } // a long list: read it before its page opens

    val cities: List<City> get() = cityRepository.all()

    /** Null until the saved choices have been read. */
    val state: StateFlow<AlertState?> = choices.state.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private fun save(block: suspend () -> Unit) {
        viewModelScope.launch { keepRunning(TAG, "saving a setup choice") { block() } }
    }

    fun pickCity(city: City, fromDevice: Boolean) = save {
        locationPrefs.setCity(city, fromDevice, Cities.methodFor(cityRepository.all(), city))
    }

    fun setMode(mode: AlertMode) = save { choices.setMode(mode) }
    fun setAt(prayer: PrayerName, on: Boolean) = save { choices.setAt(prayer, on) }
    fun setBefore(prayer: PrayerName, on: Boolean) = save { choices.setBefore(prayer, on) }
    fun setForm(form: NoticeForm) = save { choices.setForm(form) }
    fun setExtra(extra: AlertExtra, on: Boolean) = save { choices.setExtra(extra, on) }
    fun setBySun(extra: AlertExtra, on: Boolean) = save { choices.setBySun(extra, on) }

    /** Here one sound is for both alerts of every prayer; the settings can part them. */
    fun setSound(choice: SoundChoice) = save { SoundMoment.entries.forEach { choices.setSound(it, choice) } }
    fun setRise(on: Boolean) = save { choices.setRise(on) }
    fun setVolume(volume: Float) = save { choices.setVolume(volume) }

    fun permissionAsked() = save { appPrefs.setNotificationPermissionAsked(true) }

    /**
     * Arms every alarm the user chose. The screen calls it whenever it is left: finished, skipped, back or
     * Home. It runs to the end even though leaving clears this view model.
     */
    fun armAlarms() {
        viewModelScope.launch {
            // The next app start tries again.
            keepRunning(TAG, "arming the alarms") { withContext(NonCancellable) { coordinator.reconcile() } }
        }
    }

    /** Closes the setup and opens the app, even when the choice could not be saved; it is then offered again next time. */
    fun finish(onDone: () -> Unit) {
        viewModelScope.launch {
            keepRunning(TAG, "closing the setup") {
                appPrefs.setNotificationWelcomeSeen(true)
                appPrefs.setAlertStepsPending(false)
                appPrefs.setOnboardingCompleted(true)
            }
            onDone()
        }
    }

    private companion object { const val TAG = "WaSetup" }
}
