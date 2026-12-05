package com.wadhakkir.core.notifications

/**
 * Process-wide master switch for ALL of the app's locally scheduled notifications
 * (general editorial reminders, prayer reminders, adhkar reminders).
 *
 * It mirrors the user's "الإشعارات العامة" switch, persisted in
 * [com.wadhakkir.core.data.prefs.AppPrefs.notificationsEnabled]. It is a plain volatile flag so
 * schedulers and broadcast receivers — which have no dependency injection and must decide
 * synchronously — can consult it without a DataStore read. [com.wadhakkir.WaDhakkirApp] seeds it
 * synchronously at process start (before the first alarm is scheduled) and keeps it in step with
 * the stored preference afterwards.
 *
 * When false: every family's `scheduleNext()` cancels its alarm and refuses to schedule, and every
 * alarm receiver refuses to post. Each family still keeps its own saved on/off state, so turning
 * the master back on restores exactly what the user had enabled.
 */
object NotificationGate {
    @Volatile
    var masterEnabled: Boolean = true
}
