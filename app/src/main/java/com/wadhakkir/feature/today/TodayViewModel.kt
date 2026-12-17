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
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * V1 اليوم, below the worship cards ([TodayWorshipViewModel]): آية اليوم, حديث اليوم,
 * غايتنا كلنا (static), تذكير اليوم (rotating from the Hereafter half of the 100 editorial
 * sentences), and حاسب نفسك (5 worship items; the 5 prayers are on the prayer card). Prayer/worship state is only ever set by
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

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class TodayViewModel(
    private val content: ContentRepository,
    private val prayerRepository: PrayerRepository,
    private val accountabilityRepository: AccountabilityRepository,
    private val hadithRepository: HadithRepository,
    private val settings: Flow<AppSettings>,
    private val appPrefs: AppPrefs,
    private val notificationCoordinator: NotificationCoordinator,
) : ViewModel() {

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    fun consumeMessage() { _message.value = null }

    private fun hadithOf(today: Long): Flow<HadithEntity?> = flow {
        emit(null)
        emit(runCatching { hadithRepository.hadithForDay(today) }.getOrNull())
    }

    val state: StateFlow<TodayState> = localDay().flatMapLatest { today -> observe(today) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodayState())

    private fun observe(today: Long): Flow<TodayState> = combine(
        content.observeSavedRefs(),
        prayerRepository.observeToday(today),
        accountabilityRepository.observeToday(today),
        settings,
        hadithOf(today),
    ) { savedRefs, prayerRow, accountability, s, dailyHadith ->
        val ayah = DailyContent.ayahFor(today)
        // The intention has its own card, so this one always speaks of the Hereafter.
        val reminder = HEREAFTER_PROMPTS[Math.floorMod(today, HEREAFTER_PROMPTS.size.toLong()).toInt()]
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
    }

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
        val today = state.value.today
        viewModelScope.launch {
            runCatching { prayerRepository.setDone(today, name, !done) }
            if (!done) _message.value = "تقبّل الله"
        }
    }

    fun toggleAccountability(item: AccountabilityItem) {
        val current = state.value.accountability
        val done = current != null && current.isDone(item)
        val today = state.value.today
        viewModelScope.launch { runCatching { accountabilityRepository.setDone(today, item, !done) } }
    }

    private companion object {
        val HEREAFTER_PROMPTS = SentenceCatalog.all.filter {
            it.category == com.wadhakkir.feature.reminder.domain.SentenceCategory.HEREAFTER
        }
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
