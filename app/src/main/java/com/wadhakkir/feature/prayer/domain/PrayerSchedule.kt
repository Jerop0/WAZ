package com.wadhakkir.feature.prayer.domain

/**
 * Pure domain logic for prayer tracking. No Android imports.
 *
 * Rules:
 * - A prayer is overdue when its scheduled time has passed, it is not marked done,
 *   and the reminder is enabled.
 * - We never infer completion; the user marks every prayer themselves.
 * - The list of daily prayers is fixed: Fajr, Dhuhr, Asr, Maghrib, Isha.
 */
enum class PrayerName(val labelAr: String) {
    FAJR("الفجر"),
    DHUHR("الظهر"),
    ASR("العصر"),
    MAGHRIB("المغرب"),
    ISHA("العشاء"),
}

/** Prayer configuration independent of any single day. */
data class PrayerConfig(
    val method: String,
    val city: String?,
    val country: String?,
    val latitude: Double?,
    val longitude: Double?,
)

/** Per-prayer status used by the UI. */
data class PrayerStatus(
    val name: PrayerName,
    val scheduledMinute: Int?,
    val done: Boolean,
    val overdue: Boolean,
)

object PrayerSchedule {

    /** All five daily prayers in order. */
    val all: List<PrayerName> = PrayerName.entries.toList()

    /**
     * Compute the status for each prayer at [nowMinute]. A prayer is overdue when it has
     * a scheduled time, that time has passed, the prayer is not done, and reminders are on.
     */
    fun status(
        times: Map<PrayerName, Int?>,
        done: Set<PrayerName>,
        reminderEnabled: Boolean,
        nowMinute: Int,
    ): List<PrayerStatus> = all.map { name ->
        val scheduled = times[name]
        val isDone = name in done
        val isOverdue = reminderEnabled &&
            !isDone &&
            scheduled != null &&
            nowMinute > scheduled
        PrayerStatus(name, scheduled, isDone, isOverdue)
    }

    /** First prayer that is overdue right now, or null. */
    fun firstOverdue(
        times: Map<PrayerName, Int?>,
        done: Set<PrayerName>,
        reminderEnabled: Boolean,
        nowMinute: Int,
    ): PrayerName? = status(times, done, reminderEnabled, nowMinute)
        .firstOrNull { it.overdue }
        ?.name
}
