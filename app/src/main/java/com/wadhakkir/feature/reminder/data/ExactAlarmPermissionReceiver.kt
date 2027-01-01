package com.wadhakkir.feature.reminder.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.wadhakkir.WaDhakkirApp
import com.wadhakkir.core.notifications.workInBackground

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
        workInBackground("WaReminder", "arming after the exact-alarm change") { container.notificationCoordinator.reconcile() }
    }
}
