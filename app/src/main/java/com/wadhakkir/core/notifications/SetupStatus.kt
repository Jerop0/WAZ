package com.wadhakkir.core.notifications

import android.content.Context

/**
 * Snapshot of every capability that affects reminder delivery. Notification permission is the only
 * essential one; the others improve presentation or reliability and never block reading content.
 */
data class SetupStatus(
    /** Runtime permission (Android 13+) AND the app-level switch are both on. */
    val notificationsAllowed: Boolean,
    /** Every reminder channel is enabled in system settings. */
    val channelsEnabled: Boolean,
    /** "Display over other apps" special access. */
    val overlayGranted: Boolean,
    /** Exempt from battery optimization. */
    val batteryUnrestricted: Boolean,
    /** The user put the app under Android's background restriction. */
    val backgroundRestricted: Boolean,
    /** Exact alarms may be scheduled (reminders still work without it, with small delays). */
    val exactAlarmAllowed: Boolean,
)

object SetupStatusReader {
    /** Cheap synchronous reads only; call on resume, never in a tight loop. */
    fun read(context: Context, channelIds: List<String>): SetupStatus = SetupStatus(
        notificationsAllowed = NotificationAccess.areNotificationsEnabled(context),
        channelsEnabled = channelIds.all { NotificationAccess.isChannelEnabled(context, it) },
        overlayGranted = OverlayAccess.canDrawOverlays(context),
        batteryUnrestricted = BackgroundRestrictions.isIgnoringBatteryOptimizations(context),
        backgroundRestricted = NotificationAccess.isBackgroundRestricted(context),
        exactAlarmAllowed = NotificationAccess.canScheduleExactAlarms(context),
    )
}
