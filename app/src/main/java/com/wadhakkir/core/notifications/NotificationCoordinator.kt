package com.wadhakkir.core.notifications

import android.content.Context
import android.util.Log
import com.wadhakkir.core.data.prefs.AppPrefs
import com.wadhakkir.feature.azkar.data.AdhkarReminderNotifier
import com.wadhakkir.feature.azkar.data.AdhkarReminderScheduler
import com.wadhakkir.feature.prayer.data.AdhanNotifier
import com.wadhakkir.feature.prayer.data.AdhanScheduler
import com.wadhakkir.feature.prayer.data.PrayerNotifier
import com.wadhakkir.feature.prayer.data.PrayerReminderScheduler
import com.wadhakkir.feature.reminder.data.ReminderAlarmScheduler
import com.wadhakkir.feature.reminder.data.ReminderNotifier
import com.wadhakkir.feature.reminder.data.ReminderRepository
import com.wadhakkir.feature.reminder.platform.OverlayPresenter
import kotlinx.coroutines.CancellationException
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
    private val adhanScheduler: AdhanScheduler,
    private val fastingScheduler: com.wadhakkir.feature.fasting.data.FastingReminderScheduler,
    private val worshipScheduler: com.wadhakkir.feature.worship.data.WorshipReminderScheduler,
) {
    private val appContext = context.applicationContext
    private val reconcileMutex = Mutex()

    suspend fun reconcile() = withContext(Dispatchers.IO) {
        reconcileMutex.withLock {
            NotificationGate.masterEnabled = appPrefs.settings.first().notificationsEnabled
            reminderNotifier.ensureChannels()
            PrayerNotifier(appContext).ensureChannel()
            AdhkarReminderNotifier.ensureChannel(appContext)
            AdhanNotifier.ensureChannels(appContext)
            com.wadhakkir.feature.fasting.data.FastingNotifier.ensureChannel(appContext)
            com.wadhakkir.feature.worship.data.WorshipReminderNotifier.ensureChannel(appContext)

            // Each scheduler keeps its own saved on/off settings and cancels itself when disabled.
            // The families are independent: one failing is logged with its stack trace and must
            // not prevent the others from being restored. Cancellation is never swallowed.
            isolate("general") { reminderScheduler.scheduleNext() }
            isolate("prayer") { prayerScheduler.scheduleNext() }
            isolate("adhkar") { adhkarScheduler.scheduleNext() }
            isolate("adhan") { adhanScheduler.scheduleNext() }
            isolate("fasting") { fastingScheduler.scheduleNext() }
            isolate("worship") { worshipScheduler.scheduleNext() }

            // A revoked "display over other apps" access must not leave a floating card behind.
            OverlayPresenter.dismissIfNotPermitted(appContext)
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
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "$family reminder scheduling failed", e)
        }
    }

    private companion object {
        const val TAG = "WaNotifications"
    }
}
