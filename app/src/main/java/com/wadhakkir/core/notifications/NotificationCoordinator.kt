package com.wadhakkir.core.notifications

import android.content.Context
import android.util.Log
import com.wadhakkir.core.data.prefs.AppPrefs
import com.wadhakkir.feature.azkar.data.AdhkarReminderNotifier
import com.wadhakkir.feature.azkar.data.AdhkarReminderScheduler
import com.wadhakkir.feature.prayer.data.PrayerNotifier
import com.wadhakkir.feature.prayer.data.PrayerReminderScheduler
import com.wadhakkir.feature.reminder.data.ReminderAlarmScheduler
import com.wadhakkir.feature.reminder.data.ReminderNotifier
import com.wadhakkir.feature.reminder.data.ReminderRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Single entry point that initializes channels and reconciles every enabled notification family.
 * Serialized reconciliation and stable scheduler PendingIntents prevent duplicate alarms.
 */
class NotificationCoordinator(
    context: Context,
    private val appPrefs: AppPrefs,
    private val reminderRepository: ReminderRepository,
    private val reminderScheduler: ReminderAlarmScheduler,
    private val reminderNotifier: ReminderNotifier,
    private val prayerScheduler: PrayerReminderScheduler,
    private val adhkarScheduler: AdhkarReminderScheduler,
) {
    private val appContext = context.applicationContext
    private val reconcileMutex = Mutex()

    suspend fun reconcile() = withContext(Dispatchers.IO) {
        reconcileMutex.withLock {
            NotificationGate.masterEnabled = appPrefs.settings.first().notificationsEnabled
            reminderNotifier.ensureChannels()
            PrayerNotifier(appContext).ensureChannel()
            AdhkarReminderNotifier.ensureChannel(appContext)

            // Each scheduler keeps its own saved on/off settings and cancels itself when disabled.
            // Isolate failures so one family cannot prevent the other two from being restored.
            runCatching { reminderScheduler.scheduleNext() }
                .onFailure { Log.w(TAG, "General reminder scheduling failed: ${it.javaClass.simpleName}") }
            runCatching { prayerScheduler.scheduleNext() }
                .onFailure { Log.w(TAG, "Prayer reminder scheduling failed: ${it.javaClass.simpleName}") }
            runCatching { adhkarScheduler.scheduleNext() }
                .onFailure { Log.w(TAG, "Adhkar reminder scheduling failed: ${it.javaClass.simpleName}") }
        }
    }

    /** First-launch activation: unmute notifications, enable general reminders, and schedule now. */
    suspend fun enableGeneralReminders() = withContext(Dispatchers.IO) {
        appPrefs.setNotificationsEnabled(true)
        NotificationGate.masterEnabled = true
        reminderRepository.updateSettings { it.copy(enabled = true) }
        reconcile()
    }

    private companion object {
        const val TAG = "WaNotifications"
    }
}
