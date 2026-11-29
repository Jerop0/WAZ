package com.wadhakkir.feature.reminder.ui

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.wadhakkir.feature.reminder.data.ReminderAlarmScheduler
import com.wadhakkir.feature.reminder.data.ReminderNotifier
import com.wadhakkir.feature.reminder.data.ReminderPreferencesRepository
import com.wadhakkir.feature.reminder.data.ReminderRepository
import com.wadhakkir.feature.reminder.data.ReminderSentenceDao
import com.wadhakkir.feature.reminder.domain.CategoryFilter
import com.wadhakkir.feature.reminder.domain.ReminderMode
import com.wadhakkir.feature.reminder.domain.ReminderSchedule
import com.wadhakkir.feature.reminder.domain.ReminderSettings
import com.wadhakkir.feature.reminder.domain.RotationMode
import com.wadhakkir.feature.reminder.domain.Sentence
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.ZoneId

/**
 * UI state for the Reminder settings screen.
 */
data class ReminderUiState(
    val settings: ReminderSettings = ReminderSettings(),
    val nextReminderMs: Long? = null,
    val notificationsEnabled: Boolean = true,
    val exactAlarmEnabled: Boolean = true,
    val channelsEnabled: Map<String, Boolean> = emptyMap(),
    val todayShownCount: Int = 0,
    val isPaused: Boolean = false,
)

class ReminderViewModel(
    application: Application,
    private val repository: ReminderRepository,
    private val scheduler: ReminderAlarmScheduler,
    private val notifier: ReminderNotifier,
) : AndroidViewModel(application) {

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    fun consumeMessage() { _message.value = null }

    init {
        viewModelScope.launch {
            runCatching { repository.reconcileDayCounters(System.currentTimeMillis()) }
        }
    }

    val uiState: StateFlow<ReminderUiState> = combine(
        repository.settings,
        repository.rotationState,
    ) { settings, _ ->
        val now = System.currentTimeMillis()
        val next = ReminderSchedule.nextReminder(settings, now, ZoneId.systemDefault())
        ReminderUiState(
            settings = settings,
            nextReminderMs = next,
            notificationsEnabled = notifier.areNotificationsEnabled(),
            exactAlarmEnabled = scheduler.canScheduleExactAlarms(),
            channelsEnabled = mapOf(
                ReminderNotifier.CHANNEL_SCHEDULED to notifier.isChannelEnabled(ReminderNotifier.CHANNEL_SCHEDULED),
                ReminderNotifier.CHANNEL_REPEATING to notifier.isChannelEnabled(ReminderNotifier.CHANNEL_REPEATING),
                ReminderNotifier.CHANNEL_LOW_INTERUPTION to notifier.isChannelEnabled(ReminderNotifier.CHANNEL_LOW_INTERUPTION),
            ),
            todayShownCount = settings.todayShownCount,
            isPaused = settings.pausedUntilEpochMs != null && settings.pausedUntilEpochMs > now,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReminderUiState())

    fun setEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(enabled = enabled) }
            if (enabled) scheduler.scheduleNext() else scheduler.cancel()
        }
    }

    fun setMode(mode: ReminderMode) {
        viewModelScope.launch {
            val next = repository.settings.first().copy(mode = mode)
            repository.updateSettings { next }
            repository.resetRotation(next)
            if (next.enabled) scheduler.scheduleNext()
        }
    }

    fun setFixedTimes(times: List<java.time.LocalTime>) {
        viewModelScope.launch {
            val next = repository.settings.first().copy(fixedTimes = times)
            repository.updateSettings { next }
            repository.resetRotation(next)
            if (next.enabled) scheduler.scheduleNext()
        }
    }

    fun toggleWeekday(day: java.time.DayOfWeek) {
        viewModelScope.launch {
            val current = repository.settings.first()
            val nextWeekdays = current.weekdays.toMutableSet().apply {
                if (contains(day)) remove(day) else add(day)
            }
            val next = current.copy(weekdays = nextWeekdays)
            repository.updateSettings { next }
            if (next.enabled) scheduler.scheduleNext()
        }
    }

    fun setCategoryFilter(filter: CategoryFilter) {
        viewModelScope.launch {
            val next = repository.settings.first().copy(categoryFilter = filter)
            repository.updateSettings { next }
            repository.resetRotation(next)
        }
    }

    fun setRotationMode(mode: RotationMode) {
        viewModelScope.launch {
            val next = repository.settings.first().copy(rotationMode = mode)
            repository.updateSettings { next }
            repository.resetRotation(next)
        }
    }

    fun setIntervalMinutes(minutes: Int) {
        viewModelScope.launch {
            val next = repository.settings.first().copy(intervalMinutes = minutes)
            repository.updateSettings { next }
            if (next.enabled) scheduler.scheduleNext()
        }
    }

    fun setQuietHours(start: Int?, end: Int?) {
        viewModelScope.launch {
            val next = repository.settings.first().copy(quietHoursStart = start, quietHoursEnd = end)
            repository.updateSettings { next }
            if (next.enabled) scheduler.scheduleNext()
        }
    }

    fun setActiveHours(start: Int?, end: Int?) {
        viewModelScope.launch {
            val next = repository.settings.first().copy(activeHoursStart = start, activeHoursEnd = end)
            repository.updateSettings { next }
            if (next.enabled) scheduler.scheduleNext()
        }
    }

    fun setDailyMax(max: Int) {
        viewModelScope.launch {
            val next = repository.settings.first().copy(dailyMax = max.coerceAtLeast(1))
            repository.updateSettings { next }
            if (next.enabled) scheduler.scheduleNext()
        }
    }

    fun pauseFor(hours: Int) {
        viewModelScope.launch {
            repository.pauseUntil(System.currentTimeMillis() + hours * 60 * 60 * 1000L)
            scheduler.scheduleNext()
            _message.value = "أُوقفت التذكيرات مؤقتًا."
        }
    }

    fun resume() {
        viewModelScope.launch {
            repository.resume()
            scheduler.scheduleNext()
            _message.value = "عُادت التذكيرات."
        }
    }

    fun stopForToday() {
        viewModelScope.launch {
            // Pause until start of tomorrow.
            val zone = ZoneId.systemDefault()
            val tomorrowStart = com.wadhakkir.core.time.WaDates.startOfDayMs(
                System.currentTimeMillis() + 24 * 60 * 60 * 1000L,
                zone,
            )
            repository.pauseUntil(tomorrowStart)
            scheduler.scheduleNext()
            _message.value = "أُوقفت التذكيرات حتى الغد."
        }
    }

    /**
     * Show one notification immediately for the user to preview the experience.
     * Does not count against the daily cap and does not reschedule.
     */
    fun testPreview() {
        viewModelScope.launch {
            try {
                val settings = repository.settings.first()
                val state = repository.rotationState.first()
                val sentence = repository.nextSentence(settings, state)
                notifier.showReminder(sentence, channel = ReminderNotifier.CHANNEL_REPEATING, isPreview = true)
                _message.value = "تم إرسال معاينة التذكير."
            } catch (e: Exception) {
                _message.value = "تعذّر إرسال المعاينة."
            }
        }
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                getApplication(),
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    /**
     * Open the system screen where the user can grant exact-alarm permission.
     * Only meaningful on Android 12+.
     */
    fun openExactAlarmSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            getApplication().startActivity(intent)
        }
    }

    fun openNotificationSettings() {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, getApplication().packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        getApplication().startActivity(intent)
    }

    /** Stable sentence stream for display/logging if needed. */
    val currentSentence: StateFlow<Sentence?> = MutableStateFlow(null)
}
