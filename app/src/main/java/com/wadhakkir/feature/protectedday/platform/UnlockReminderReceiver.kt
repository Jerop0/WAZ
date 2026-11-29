package com.wadhakkir.feature.protectedday.platform

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.Intent.ACTION_SCREEN_OFF
import android.content.Intent.ACTION_SCREEN_ON
import android.content.Intent.ACTION_USER_PRESENT
import com.wadhakkir.WaDhakkirApp
import com.wadhakkir.feature.protectedday.data.ProtectedDayRepository
import com.wadhakkir.feature.protectedday.domain.ProtectedDay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalTime

/**
 * Listens for screen lock/unlock events and posts at most one Protected Day reminder
 * per genuine lock→unlock cycle.
 *
 * - [ACTION_SCREEN_OFF] records that the device was locked and clears the "shown" flag.
 * - [ACTION_SCREEN_ON] / [ACTION_USER_PRESENT] posts a reminder if work remains and the
 *   previous lock was recent enough.
 *
 * This receiver does not poll. A static flag is used for in-process duplicate suppression;
 * if the process is killed between events, the worst case is a single extra reminder on
 * the next unlock, which still uses the stable notification ID so it updates rather than
 * accumulates.
 */
class UnlockReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val container = (context.applicationContext as? WaDhakkirApp)?.container ?: return
        val manager = container.unlockReminderManager
        val settingsRepo = container.appSelectionRepository
        val repo = container.protectedDayRepository

        when (action) {
            ACTION_SCREEN_OFF -> {
                lastScreenOffMs = System.currentTimeMillis()
                reminderShownForCycle = false
            }

            ACTION_SCREEN_ON, ACTION_USER_PRESENT -> {
                val lockedAgo = System.currentTimeMillis() - (lastScreenOffMs ?: 0L)
                val genuineLock = lastScreenOffMs != null && lockedAgo >= MIN_LOCKED_MS
                if (!genuineLock && reminderShownForCycle) return

                val pendingResult = goAsync()
                CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
                    try {
                        val plan = repo.getOrCreateSnapshot(repo.todayEpochDay())
                        val settings = settingsRepo.settings.first()
                        val shown = manager.showIfNeeded(plan, settings)
                        if (shown) reminderShownForCycle = true

                        // Dismiss stale reminder if the gate has released.
                        if (ProtectedDay.isReleased(plan)) manager.cancel()
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        }
    }

    companion object {
        private const val MIN_LOCKED_MS = 3_000L

        @Volatile
        private var lastScreenOffMs: Long? = null

        @Volatile
        private var reminderShownForCycle: Boolean = false
    }
}
