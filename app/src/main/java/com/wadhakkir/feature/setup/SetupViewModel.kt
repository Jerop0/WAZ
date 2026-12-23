package com.wadhakkir.feature.setup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.data.prefs.AppPrefs
import com.wadhakkir.core.data.prefs.AppSettings
import com.wadhakkir.core.data.prefs.ThemeMode
import com.wadhakkir.core.notifications.NotificationCoordinator
import com.wadhakkir.core.notifications.keepRunning
import com.wadhakkir.feature.azkar.data.AdhkarReminderPrefs
import com.wadhakkir.feature.azkar.data.AdhkarReminderSettings
import com.wadhakkir.feature.prayer.data.AdhanPrefs
import com.wadhakkir.feature.prayer.data.CalculationMethod
import com.wadhakkir.feature.prayer.data.Cities
import com.wadhakkir.feature.prayer.data.City
import com.wadhakkir.feature.prayer.data.CityRepository
import com.wadhakkir.feature.prayer.data.PrayerLocation
import com.wadhakkir.feature.prayer.data.PrayerLocationPrefs
import com.wadhakkir.feature.prayer.domain.AdhanSettings
import com.wadhakkir.feature.prayer.domain.AdhanSound
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.reminder.data.ReminderRepository
import com.wadhakkir.feature.worship.data.WorshipReminderPrefs
import com.wadhakkir.feature.worship.domain.NightAt
import com.wadhakkir.feature.worship.domain.WorshipReminderSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The setup pages, in order. [LOCATION] to [LOOK] can be skipped one by one. */
enum class SetupStep(val titleAr: String) {
    WELCOME("مرحبًا بك في وَذَكِّر"),
    LOCATION("موقعك"),
    METHOD("طريقة حساب المواقيت"),
    PRAYERS("الأذان والتنبيهات"),
    PERMISSIONS("ليصلك الأذان في وقته"),
    SOUND("صوت التنبيه"),
    REMINDERS("تذكيراتك"),
    LOOK("المظهر والوقت"),
    DONE("كل شيء جاهز"),
    ;

    val next: SetupStep get() = entries[(ordinal + 1).coerceAtMost(entries.lastIndex)]
    val previous: SetupStep get() = entries[(ordinal - 1).coerceAtLeast(0)]
}

data class SetupState(
    val app: AppSettings = AppSettings(),
    val location: PrayerLocation = PrayerLocation(),
    val adhan: AdhanSettings = AdhanSettings(),
    val worship: WorshipReminderSettings = WorshipReminderSettings(),
    val adhkar: AdhkarReminderSettings = AdhkarReminderSettings(),
    val generalOn: Boolean = false,
)

/**
 * First-launch setup, reopened from Settings at any time. Every choice is saved at once in the same stores
 * the settings screens use, so leaving half-way loses nothing; the alarms are armed whenever it is left.
 */
class SetupViewModel(
    private val appPrefs: AppPrefs,
    private val locationPrefs: PrayerLocationPrefs,
    private val adhanPrefs: AdhanPrefs,
    private val worshipPrefs: WorshipReminderPrefs,
    private val adhkarPrefs: AdhkarReminderPrefs,
    private val reminders: ReminderRepository,
    private val cityRepository: CityRepository,
    private val coordinator: NotificationCoordinator,
) : ViewModel() {
    init { viewModelScope.launch(Dispatchers.IO) { cityRepository.all() } } // a long list: read it before its page opens

    val cities: List<City> get() = cityRepository.all()
    val hasRecording: Boolean get() = adhanPrefs.catalog.recordings.isNotEmpty()

    val state: StateFlow<SetupState> = combine(
        appPrefs.settings, locationPrefs.location, adhanPrefs.settings, worshipPrefs.settings, adhkarPrefs.settings,
    ) { app, location, adhan, worship, adhkar -> SetupState(app, location, adhan, worship, adhkar) }
        .combine(reminders.settings.map { it.enabled }) { s, general -> s.copy(generalOn = general) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SetupState())

    private fun save(block: suspend () -> Unit) {
        viewModelScope.launch { keepRunning(TAG, "saving a setup choice") { block() } }
    }

    fun pickCity(city: City, fromDevice: Boolean) = save {
        if (!locationPrefs.location.first().isConfigured) locationPrefs.setMethod(Cities.methodFor(cityRepository.all(), city))
        locationPrefs.setCity(city, fromDevice)
    }

    fun setMethod(m: CalculationMethod) = save { locationPrefs.setMethod(m) }
    fun setAsrHanafi(v: Boolean) = save { locationPrefs.setAsrHanafi(v) }

    /**
     * The first time the alerts page opens, the usual choices are switched on so that the user only turns
     * off what they do not want. Never repeated, and never on a phone that already has its own choices.
     */
    fun offerDefaults() = save {
        val s = state.first()
        val untouched = !s.app.onboardingCompleted && !s.adhan.enabled && !s.location.remindersEnabled && !s.worship.anyEnabled
        if (!untouched || !s.location.isConfigured) return@save
        adhanPrefs.setEnabled(true)
        locationPrefs.setRemindersEnabled(true)
        worshipPrefs.update { it.copy(sunrise = true, night = true, nightAt = NightAt.MIDDLE) }
        adhkarPrefs.setAll(true)
        reminders.updateSettings { it.copy(enabled = true) }
    }

    fun setAdhan(prayer: PrayerName, on: Boolean) = save {
        if (on && !adhanPrefs.settings.first().enabled) {
            PrayerName.entries.forEach { adhanPrefs.setPrayer(it, it == prayer) }
            adhanPrefs.setEnabled(true)
        } else {
            adhanPrefs.setPrayer(prayer, on)
        }
    }

    fun setSound(sound: AdhanSound) = save { adhanPrefs.setSound(sound) }
    fun updateWorship(change: (WorshipReminderSettings) -> WorshipReminderSettings) = worshipPrefs.update(change)
    fun setPrayerReminders(on: Boolean) = save { locationPrefs.setRemindersEnabled(on) }
    fun setAdvance(minutes: Int) = save { locationPrefs.setAdvanceMinutes(minutes) }
    fun setAfter(minutes: Int) = save { locationPrefs.setAfterMinutes(minutes) }
    fun setMorning(on: Boolean) = save { adhkarPrefs.setMorning(on) }
    fun setEvening(on: Boolean) = save { adhkarPrefs.setEvening(on) }
    fun setSleep(on: Boolean) = save { adhkarPrefs.setSleep(on) }
    fun setGeneral(on: Boolean) = save { reminders.updateSettings { it.copy(enabled = on) } }
    fun setTheme(mode: ThemeMode) = save { appPrefs.setThemeMode(mode) }
    fun setUse24h(v: Boolean) = save { appPrefs.setUse24hTime(v) }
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

    /** Closes the setup for good and opens the app. */
    fun finish(onDone: () -> Unit) = leave(onDone) {
        appPrefs.setNotificationWelcomeSeen(true)
        appPrefs.setOnboardingCompleted(true)
    }

    /** Skipping the whole setup changes nothing except that it is not shown again. */
    fun skipAll(onDone: () -> Unit) = leave(onDone) { appPrefs.setOnboardingCompleted(true) }

    /** Opens the app even when the choice could not be saved; the setup is then offered again next time. */
    private fun leave(onDone: () -> Unit, block: suspend () -> Unit) {
        viewModelScope.launch {
            keepRunning(TAG, "closing the setup") { block() }
            onDone()
        }
    }

    private companion object { const val TAG = "WaSetup" }
}
