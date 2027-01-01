package com.wadhakkir.feature.reminder.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.wadhakkir.core.notifications.workInBackground

/**
 * Reschedules the next reminder alarm after the device boots or the app is updated.
 *
 * Android does not persist AlarmManager alarms across reboots (nor across an app update, which
 * cancels them), so we listen for BOOT_COMPLETED / LOCKED_BOOT_COMPLETED / MY_PACKAGE_REPLACED
 * and reschedule. The actual schedule still respects the master switch and the user's own
 * reminder on/off state inside [ReminderAlarmScheduler.scheduleNext].
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != "android.intent.action.LOCKED_BOOT_COMPLETED" &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            return
        }
        val app = context.applicationContext

        val prefs = ReminderPreferencesRepository(app)
        val fallbackRepo = ReminderRepository(prefs, InMemoryReminderSentenceDao())
        val repository = ReminderDependencies.repository ?: fallbackRepo
        val notifier = ReminderDependencies.notifier ?: ReminderNotifier(app)
        val scheduler = ReminderDependencies.scheduler ?: ReminderAlarmScheduler(app)

        workInBackground("WaReminder", "arming after the start of the phone") {
            notifier.ensureChannels()
            repository.reconcileDayCounters(System.currentTimeMillis())
            // Also reconciles disabled state, cancelling any stale alarm left by the old process.
            scheduler.scheduleNext()
        }
    }
}
