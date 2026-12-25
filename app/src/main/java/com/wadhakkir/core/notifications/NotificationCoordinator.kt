package com.wadhakkir.core.notifications

import android.content.Context
import com.wadhakkir.core.data.prefs.AppPrefs
import com.wadhakkir.feature.hijri.data.DayDisplay
import com.wadhakkir.feature.prayer.data.AdhanNotifier
import com.wadhakkir.feature.prayer.data.AdhanScheduler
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
    private val adhanScheduler: AdhanScheduler,
    private val fastingScheduler: com.wadhakkir.feature.fasting.data.FastingReminderScheduler,
    private val dayDisplay: DayDisplay,
) {
    private val appContext = context.applicationContext
    private val reconcileMutex = Mutex()

    suspend fun reconcile() = withContext(Dispatchers.IO) {
        reconcileMutex.withLock {
            NotificationGate.masterEnabled = appPrefs.settings.first().notificationsEnabled
            reminderNotifier.ensureChannels()
            PrayerNotifier(appContext).ensureChannel()
            AdhanNotifier.ensureChannels(appContext)
            com.wadhakkir.feature.fasting.data.FastingNotifier.ensureChannel(appContext)

            // Each scheduler keeps its own saved on/off settings and cancels itself when disabled.
            // The families are independent: one failing is logged with its stack trace and must
            // not prevent the others from being restored. Cancellation is never swallowed.
            isolate("general") { reminderScheduler.scheduleNext() }
            isolate("prayer") { prayerScheduler.scheduleNext() }
            isolate("adhan") { adhanScheduler.scheduleNext() }
            isolate("fasting") { fastingScheduler.scheduleNext() }
            isolate("day line") { dayDisplay.refresh() }
        }
    }

    /** First-launch activation: unmute notifications, enable general reminders, and schedule now. */
    suspend fun enableGeneralReminders() = withContext(Dispatchers.IO) {
        appPrefs.setNotificationsEnabled(true)
        NotificationGate.masterEnabled = true
        reminderRepository.updateSettings { it.copy(enabled = true) }
        reconcile()
    }

    private inline fun isolate(family: String, block: () -> Unit) {
        keepRunning(TAG, "$family reminder scheduling", block)
    }

    private companion object {
        const val TAG = "WaNotifications"
    }
}
