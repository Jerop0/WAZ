package com.wadhakkir.feature.reminder.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first

/**
 * Reacts to exact-alarm permission state changes on Android 12+.
 *
 * When the user grants or revokes [android.Manifest.permission.SCHEDULE_EXACT_ALARM]
 * from system settings, the framework sends SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED.
 * We recompute the next alarm so the app uses exact delivery when allowed and falls
 * back to inexact delivery when denied.
 */
class ExactAlarmPermissionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED") return

        val app = context.applicationContext
        val prefs = ReminderPreferencesRepository(app)
        val fallbackRepo = ReminderRepository(prefs, InMemoryReminderSentenceDao())
        val repository = ReminderDependencies.repository ?: fallbackRepo
        val scheduler = ReminderDependencies.scheduler ?: ReminderAlarmScheduler(app, repository)

        runBlocking {
            if (repository.settings.first().enabled) {
                scheduler.scheduleNext()
            }
        }
    }
}
