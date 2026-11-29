package com.wadhakkir.feature.reminder.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first

/**
 * Reschedules the next reminder alarm after the device boots.
 *
 * Android does not persist AlarmManager alarms across reboots, so every app that
 * schedules exact/inexact alarms must listen for BOOT_COMPLETED and reschedule.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val app = context.applicationContext

        val prefs = ReminderPreferencesRepository(app)
        val fallbackRepo = ReminderRepository(prefs, InMemoryReminderSentenceDao())
        val repository = ReminderDependencies.repository ?: fallbackRepo
        val notifier = ReminderDependencies.notifier ?: ReminderNotifier(app)
        val scheduler = ReminderDependencies.scheduler ?: ReminderAlarmScheduler(app, repository)

        notifier.ensureChannels()
        runBlocking {
            repository.reconcileDayCounters(System.currentTimeMillis())
            val settings = repository.settings.first()
            if (settings.enabled) {
                scheduler.scheduleNext()
            }
        }
    }
}
