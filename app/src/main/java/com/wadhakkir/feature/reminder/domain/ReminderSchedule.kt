package com.wadhakkir.feature.reminder.domain

import com.wadhakkir.core.time.WaDates
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * How the user wants reminders to be scheduled.
 */
enum class ReminderMode {
    /** Fire at a fixed list of times each selected weekday. */
    FIXED_TIMES,

    /** Fire repeatedly every [intervalMinutes] minutes while enabled. */
    INTERVAL,
}

enum class CategoryFilter {
    INTENTION,
    HEREAFTER,
    BOTH,
}

/**
 * User-controlled reminder settings persisted by [ReminderPreferencesRepository].
 * All times are stored as minutes-from-midnight so the model stays serializable and
 * pure (no Android imports).
 */
data class ReminderSettings(
    val enabled: Boolean = false,
    val mode: ReminderMode = ReminderMode.FIXED_TIMES,
    val fixedTimes: List<LocalTime> = listOf(LocalTime.of(9, 0), LocalTime.of(21, 0)),
    val weekdays: Set<DayOfWeek> = DayOfWeek.entries.toSet(),
    val categoryFilter: CategoryFilter = CategoryFilter.BOTH,
    val rotationMode: RotationMode = RotationMode.SEQUENTIAL,
    val intervalMinutes: Int = 5,
    val quietHoursStart: Int? = null, // minutes from midnight, null = disabled
    val quietHoursEnd: Int? = null,
    val activeHoursStart: Int? = null,
    val activeHoursEnd: Int? = null,
    val dailyMax: Int = 20,
    val pausedUntilEpochMs: Long? = null,
    val lastReminderEpochMs: Long? = null,
    val todayShownCount: Int = 0,
    val todayCountEpochDay: Long? = null,
)

object ReminderSchedule {

    /**
     * Compute the next reminder wall-clock time in epoch millis, or `null` when:
     * - reminders are disabled,
     * - paused,
     * - the daily cap is reached,
     * - no valid time exists in the next 14 days (safety bound).
     *
     * [nowEpochMs] is injected for testability. [zone] defaults to the device zone.
     */
    fun nextReminder(settings: ReminderSettings, nowEpochMs: Long, zone: ZoneId = ZoneId.systemDefault()): Long? {
        if (!settings.enabled) return null
        if (settings.pausedUntilEpochMs != null && settings.pausedUntilEpochMs > nowEpochMs) return null
        if (isDailyCapReached(settings, nowEpochMs, zone)) return null

        val from = nowEpochMs + 5_000L // small safety margin so we do not reschedule the past
        val limitDay = LocalDate.ofEpochDay(WaDates.epochDayOf(nowEpochMs, zone)).plusDays(14)

        return when (settings.mode) {
            ReminderMode.FIXED_TIMES -> nextFixedTime(settings, from, limitDay, zone)
            ReminderMode.INTERVAL -> nextIntervalTime(settings, from, limitDay, zone)
        }
    }

    /** True when today's shown count has reached the daily maximum. */
    fun isDailyCapReached(settings: ReminderSettings, nowEpochMs: Long, zone: ZoneId): Boolean {
        val today = WaDates.epochDayOf(nowEpochMs, zone)
        return settings.todayCountEpochDay == today && settings.todayShownCount >= settings.dailyMax
    }

    /** Advance counters when a reminder is shown. */
    fun recordShown(settings: ReminderSettings, shownAtEpochMs: Long, zone: ZoneId = ZoneId.systemDefault()): ReminderSettings {
        val today = WaDates.epochDayOf(shownAtEpochMs, zone)
        val count = if (settings.todayCountEpochDay == today) settings.todayShownCount + 1 else 1
        return settings.copy(
            lastReminderEpochMs = shownAtEpochMs,
            todayShownCount = count,
            todayCountEpochDay = today,
        )
    }

    /** Pause reminders until [untilEpochMs]. Use Long.MAX_VALUE for indefinite. */
    fun pauseUntil(settings: ReminderSettings, untilEpochMs: Long): ReminderSettings =
        settings.copy(pausedUntilEpochMs = untilEpochMs)

    /** Clear any active pause. */
    fun resume(settings: ReminderSettings): ReminderSettings =
        settings.copy(pausedUntilEpochMs = null)

    private fun nextFixedTime(
        settings: ReminderSettings,
        fromMs: Long,
        limitDay: LocalDate,
        zone: ZoneId,
    ): Long? {
        if (settings.fixedTimes.isEmpty()) return null
        val sortedTimes = settings.fixedTimes.sorted()
        var candidateDate = WaDates.localDate(fromMs, zone)
        var safety = 0
        while (safety++ < 15 && !candidateDate.isAfter(limitDay)) {
            for (time in sortedTimes) {
                val candidateMs = ZonedDateTime.of(candidateDate, time, zone).toInstant().toEpochMilli()
                if (candidateMs < fromMs) continue
                if (!settings.weekdays.contains(candidateDate.dayOfWeek)) continue
                val adjusted = clampAndSkip(settings, candidateMs, zone)
                if (adjusted != null) return adjusted
            }
            candidateDate = candidateDate.plusDays(1)
        }
        return null
    }

    private fun nextIntervalTime(
        settings: ReminderSettings,
        fromMs: Long,
        limitDay: LocalDate,
        zone: ZoneId,
    ): Long? {
        val intervalMs = settings.intervalMinutes.coerceAtLeast(1) * 60_000L
        val base = settings.lastReminderEpochMs?.let { it + intervalMs } ?: fromMs
        var candidateMs = base.coerceAtLeast(fromMs)
        var candidateDate = WaDates.localDate(candidateMs, zone)
        var safety = 0
        while (safety++ < 15 * 24 * 60 && !candidateDate.isAfter(limitDay)) {
            if (!settings.weekdays.contains(candidateDate.dayOfWeek)) {
                candidateDate = candidateDate.plusDays(1)
                candidateMs = candidateDate.atStartOfDay(zone).toInstant().toEpochMilli()
                continue
            }
            val adjusted = clampAndSkip(settings, candidateMs, zone)
            if (adjusted != null) return adjusted
            candidateMs += intervalMs
            candidateDate = WaDates.localDate(candidateMs, zone)
        }
        return null
    }

    /**
     * Apply quiet hours and active-hours constraints to [candidateMs]. If the
     * candidate falls inside quiet hours, jump to the end of quiet hours. If it
     * falls outside active hours, jump to the start of active hours on the next
     * valid day. Returns null when no valid time exists within the search bound.
     */
    private fun clampAndSkip(settings: ReminderSettings, candidateMs: Long, zone: ZoneId): Long? {
        val date = WaDates.localDate(candidateMs, zone)
        val minuteOfDay = minuteOfDay(candidateMs, zone)

        // Quiet hours: skip to the end (handles overnight windows).
        val quietStart = settings.quietHoursStart
        val quietEnd = settings.quietHoursEnd
        if (quietStart != null && quietEnd != null) {
            val insideQuiet = if (quietStart <= quietEnd) {
                minuteOfDay in quietStart..quietEnd
            } else {
                minuteOfDay >= quietStart || minuteOfDay <= quietEnd
            }
            if (insideQuiet) {
                val nextMs = if (quietStart <= quietEnd) {
                    ZonedDateTime.of(date, LocalTime.of(quietEnd / 60, quietEnd % 60), zone).toInstant().toEpochMilli()
                } else if (minuteOfDay >= quietStart) {
                    date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() + quietEnd * 60_000L
                } else {
                    ZonedDateTime.of(date, LocalTime.of(quietEnd / 60, quietEnd % 60), zone).toInstant().toEpochMilli()
                }
                return clampAndSkip(settings, nextMs, zone)
            }
        }

        // Active hours: clamp to window. If candidate is before active start, jump to start today.
        // If after active end, jump to start next valid weekday.
        val activeStart = settings.activeHoursStart
        val activeEnd = settings.activeHoursEnd
        if (activeStart != null && activeEnd != null) {
            if (minuteOfDay < activeStart) {
                val startMs = ZonedDateTime.of(date, LocalTime.of(activeStart / 60, activeStart % 60), zone)
                    .toInstant().toEpochMilli()
                return clampAndSkip(settings, startMs, zone)
            }
            if (minuteOfDay > activeEnd) {
                val nextDate = nextWeekday(date.plusDays(1), settings.weekdays) ?: return null
                val startMs = ZonedDateTime.of(nextDate, LocalTime.of(activeStart / 60, activeStart % 60), zone)
                    .toInstant().toEpochMilli()
                return clampAndSkip(settings, startMs, zone)
            }
        }

        return candidateMs
    }

    private fun minuteOfDay(epochMs: Long, zone: ZoneId): Int {
        val zdt = java.time.Instant.ofEpochMilli(epochMs).atZone(zone)
        return zdt.hour * 60 + zdt.minute
    }

    private fun nextWeekday(from: LocalDate, allowed: Set<DayOfWeek>): LocalDate? {
        var d = from
        repeat(8) {
            if (allowed.contains(d.dayOfWeek)) return d
            d = d.plusDays(1)
        }
        return null
    }
}
