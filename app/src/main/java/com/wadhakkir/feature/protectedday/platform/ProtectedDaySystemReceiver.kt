package com.wadhakkir.feature.protectedday.platform

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.wadhakkir.WaDhakkirApp
import com.wadhakkir.feature.protectedday.domain.ProtectedDay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalTime

/**
 * Reacts to boot, time-zone and exact-alarm permission changes so Protected Day can
 * resume its service and clear stale unlock reminders.
 *
 * This is honest about Android limits: some OEMs prevent boot receivers or kill the
 * foreground service; the app falls back to resuming the service the next time the user
 * opens it.
 */
class ProtectedDaySystemReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val container = (context.applicationContext as? WaDhakkirApp)?.container ?: return
        val repo = container.protectedDayRepository
        val settingsRepo = container.appSelectionRepository
        val reminderManager = container.unlockReminderManager

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                val plan = repo.getOrCreateSnapshot(repo.todayEpochDay())
                settingsRepo.settings.first()
                val nowMinute = LocalTime.now().hour * 60 + LocalTime.now().minute

                when (action) {
                    Intent.ACTION_BOOT_COMPLETED,
                    Intent.ACTION_LOCKED_BOOT_COMPLETED,
                    Intent.ACTION_TIMEZONE_CHANGED,
                    Intent.ACTION_TIME_CHANGED,
                    -> {
                        if (ProtectedDay.isRestricting(plan, nowMinute)) {
                            RestrictionService.start(context)
                        } else {
                            reminderManager.cancel()
                        }
                    }

                    android.app.AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> {
                        // Nothing to reschedule here (unlock reminders are event-driven), but we
                        // ensure the service state matches the current gate.
                        if (ProtectedDay.isRestricting(plan, nowMinute)) {
                            RestrictionService.start(context)
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
