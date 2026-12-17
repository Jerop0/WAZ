package com.wadhakkir.core.notifications

import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Plain-text evidence for the physical reminder test (docs/DEVICE_TEST_REMINDERS.md). */
object ReminderDiagnostics {

    /** Pure, so its content (and what it leaves out) is covered by a JVM test. */
    fun report(facts: Map<String, String>, entries: List<DeliveryLogEntry>, zone: ZoneId): String = buildString {
        appendLine("WaZaker reminder delivery report")
        facts.forEach { (key, value) -> appendLine("$key: $value") }
        appendLine()
        appendLine("family | slot | scheduled | received | late_s | finished | outcome | exact")
        entries.sortedByDescending { it.receivedMs }.forEach { e ->
            appendLine(
                listOf(
                    e.family.name, e.slot, stamp(e.scheduledMs, zone), stamp(e.receivedMs, zone),
                    (e.latenessMs / 1000).toString(), stamp(e.finishedMs, zone), e.outcome.name, e.exactAllowed.toString(),
                ).joinToString(" | "),
            )
        }
    }

    fun stamp(ms: Long, zone: ZoneId): String =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.US).format(Instant.ofEpochMilli(ms).atZone(zone))

    /** Device and permission state right now. Cheap synchronous reads. */
    fun facts(context: Context, channelIds: List<String>, nextAlarms: Map<String, Long?>): Map<String, String> {
        val zone = ZoneId.systemDefault()
        val power = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val info = runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull()
        return linkedMapOf(
            "created" to stamp(System.currentTimeMillis(), zone),
            "device" to "${Build.MANUFACTURER} ${Build.MODEL}",
            "android" to "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            "app" to "${context.packageName} ${info?.versionName}",
            "time_zone" to zone.id,
            "notifications_allowed" to NotificationAccess.areNotificationsEnabled(context).toString(),
            "channels" to channelIds.joinToString { "$it=${NotificationAccess.isChannelEnabled(context, it)}" },
            "master_switch" to NotificationGate.masterEnabled.toString(),
            "exact_alarms" to NotificationAccess.canScheduleExactAlarms(context).toString(),
            "battery_unrestricted" to BackgroundRestrictions.isIgnoringBatteryOptimizations(context).toString(),
            "background_restricted" to NotificationAccess.isBackgroundRestricted(context).toString(),
            "battery_saver" to (power?.isPowerSaveMode ?: false).toString(),
            "standby_bucket" to standbyBucket(context),
        ) + nextAlarms.map { (family, ms) -> "next_$family" to (ms?.let { stamp(it, zone) } ?: "none") }
    }

    private fun standbyBucket(context: Context): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return "n/a"
        // An app may read its own bucket without Usage Access.
        val manager = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return "n/a"
        return manager.appStandbyBucket.toString()
    }
}
