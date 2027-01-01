package com.wadhakkir.feature.reminder.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.wadhakkir.core.notifications.workInBackground

/**
 * Reschedules reminders when the system time zone or system time changes.
 *
 * TIMEZONE_CHANGED and TIME_SET are sent by the framework; a scheduled alarm that
 * was computed in the old zone/time may now be wrong, so we recompute the next
 * reminder and reschedule.
 */
class TimeZoneChangeReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_TIMEZONE_CHANGED && action != Intent.ACTION_TIME_CHANGED &&
            action != Intent.ACTION_DATE_CHANGED
        ) return

        val app = context.applicationContext
        val prefs = ReminderPreferencesRepository(app)
        val fallbackRepo = ReminderRepository(prefs, InMemoryReminderSentenceDao())
        val repository = ReminderDependencies.repository ?: fallbackRepo
        val scheduler = ReminderDependencies.scheduler ?: ReminderAlarmScheduler(app)

        workInBackground("WaReminder", "arming after a change of the clock") {
            repository.reconcileDayCounters(System.currentTimeMillis())
            scheduler.scheduleNext()
        }
    }
}
