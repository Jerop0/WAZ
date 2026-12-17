package com.wadhakkir.feature.reminder.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.wadhakkir.WaDhakkirApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * The user granted exact-alarm access (Android 12+). Every enabled family is re-armed, so prayer and
 * adhkar reminders become exact as well, not only the general ones. Android does not send this
 * broadcast on revocation: it stops the app and cancels its exact alarms, and the next process start
 * re-arms them as inexact alarms (see [WaDhakkirApp.onCreate]).
 */
class ExactAlarmPermissionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED") return
        val container = (context.applicationContext as? WaDhakkirApp)?.container ?: return
        val pendingResult = goAsync()
        receiverScope.launch {
            try {
                container.notificationCoordinator.reconcile()
            } catch (e: java.io.IOException) {
                Log.e("WaReminder", "re-arming after the exact-alarm change failed", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private companion object {
        val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
