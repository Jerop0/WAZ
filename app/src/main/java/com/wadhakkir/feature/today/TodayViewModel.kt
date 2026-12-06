package com.wadhakkir.feature.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.data.prefs.AppPrefs
import com.wadhakkir.core.data.prefs.AppSettings
import com.wadhakkir.core.notifications.NotificationCoordinator
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.accountability.data.AccountabilityEntity
import com.wadhakkir.feature.accountability.data.AccountabilityItem
import com.wadhakkir.feature.accountability.data.AccountabilityRepository
import com.wadhakkir.feature.accountability.data.isDone
import com.wadhakkir.feature.content.data.Ayah
import com.wadhakkir.feature.content.data.ContentRepository
import com.wadhakkir.feature.content.domain.DailyContent
import com.wadhakkir.feature.hadith.data.HadithEntity
import com.wadhakkir.feature.hadith.data.HadithRepository
import com.wadhakkir.feature.prayer.data.PrayerRepository
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.reminder.data.SentenceCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * V1 اليوم. Shows (in order): greeting + Gregorian + Hijri, آية اليوم, حديث اليوم,
 * غايتنا كلنا (static), تذكير اليوم (rotating from the 100 editorial sentences), and
 * حاسب نفسك (5 prayers + 5 worship items). Prayer/worship state is only ever set by
 * explicit user action. The daily ayah/hadith/reminder are deterministic per local day.
 */
data class TodayState(
    val loading: Boolean = true,
    val nowMs: Long = System.currentTimeMillis(),
    val today: Long = WaDates.todayEpochDay(),
    val hijriAdjustment: Int = 0,
    val ayah: Ayah? = null,
    val ayahSaved: Boolean = false,
    val hadith: HadithEntity? = null,
    val reminderText: String = "",
    val prayerDone: Set<PrayerName> = emptySet(),
    val accountability: AccountabilityEntity? = null,
    /** First-launch "enable notifications" welcome: shown until the user enables or dismisses it. */
    val showNotificationWelcome: Boolean = false,
    val notificationPermissionAsked: Boolean = false,
)

class TodayViewModel(
    private val content: ContentRepository,
    private val prayerRepository: PrayerRepository,
    private val accountabilityRepository: AccountabilityRepository,
    private val hadithRepository: HadithRepository,
    settings: Flow<AppSettings>,
    private val appPrefs: AppPrefs,
    private val notificationCoordinator: NotificationCoordinator,
) : ViewModel() {

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    fun consumeMessage() { _message.value = null }

    private val today = WaDates.todayEpochDay()
    private val hadith = MutableStateFlow<HadithEntity?>(null)

    init {
        viewModelScope.launch { hadith.value = runCatching { hadithRepository.hadithForDay(today) }.getOrNull() }
    }

    val state: StateFlow<TodayState> = combine(
        content.observeSavedRefs(),
        prayerRepository.observeToday(today),
        accountabilityRepository.observeToday(today),
        settings,
        hadith,
    ) { savedRefs, prayerRow, accountability, s, dailyHadith ->
        val ayah = DailyContent.ayahFor(today)
        val reminder = SentenceCatalog.all[Math.floorMod(today, SentenceCatalog.all.size.toLong()).toInt()]
        TodayState(
            loading = false,
            nowMs = System.currentTimeMillis(),
            today = today,
            hijriAdjustment = s.hijriAdjustment,
            ayah = ayah,
            ayahSaved = ayah.ref in savedRefs,
            hadith = dailyHadith,
            reminderText = reminder.text,
            prayerDone = PrayerName.entries.filter { prayerRow?.isDone(it) == true }.toSet(),
            accountability = accountability,
            showNotificationWelcome = !s.notificationWelcomeSeen,
            notificationPermissionAsked = s.notificationPermissionAsked,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodayState())

    /** Dismiss the first-launch welcome without changing anything (the "لاحقًا" path). */
    fun dismissNotificationWelcome() {
        viewModelScope.launch { runCatching { appPrefs.setNotificationWelcomeSeen(true) } }
    }

    /**
     * The user accepted the welcome: make sure notifications are not muted at the master switch,
     * turn on the general editorial reminders so they actually start arriving, schedule them, and
     * stop showing the welcome. The system POST_NOTIFICATIONS prompt is handled by the UI.
     */
    fun enableRemindersFromWelcome() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                notificationCoordinator.enableGeneralReminders()
                appPrefs.setNotificationWelcomeSeen(true)
            }
        }
    }

    /** The user granted the floating-card special access during setup: use it for presentation. */
    fun useFloatingReminders() {
        viewModelScope.launch {
            appPrefs.setPresentationMode(com.wadhakkir.core.notifications.PresentationMode.OVERLAY)
        }
    }

    fun markOverlayOffered() {
        viewModelScope.launch { appPrefs.setOverlayOffered(true) }
    }

    /** Persist before every system-prompt launch so process death cannot re-trigger it forever. */
    suspend fun markNotificationPermissionAsked() = withContext(Dispatchers.IO) {
        appPrefs.setNotificationPermissionAsked(true)
    }

    fun togglePrayer(name: PrayerName) {
        val done = name in state.value.prayerDone
        viewModelScope.launch {
            runCatching { prayerRepository.setDone(today, name, !done) }
            if (!done) _message.value = "تقبّل الله"
        }
    }

    fun toggleAccountability(item: AccountabilityItem) {
        val current = state.value.accountability
        val done = current != null && current.isDone(item)
        viewModelScope.launch { runCatching { accountabilityRepository.setDone(today, item, !done) } }
    }

    fun toggleSaveAyah() {
        val ayah = state.value.ayah ?: return
        viewModelScope.launch {
            try {
                val saved = content.toggleSaved(ayah)
                _message.value = if (saved) "حُفظت الآية" else "أُزيلت من المحفوظات"
            } catch (e: Exception) { _message.value = "تعذّر الحفظ" }
        }
    }
}
