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
    val fixedTimes: List<LocalTime> = listOf(LocalTime.of(7, 0), LocalTime.of(21, 0)),
    val weekdays: Set<DayOfWeek> = DayOfWeek.entries.toSet(),
    val categoryFilter: CategoryFilter = CategoryFilter.BOTH,
    val rotationMode: RotationMode = RotationMode.SEQUENTIAL,
    val intervalMinutes: Int = 60,
    val quietHoursStart: Int? = null, // minutes from midnight, null = disabled
    val quietHoursEnd: Int? = null,
    val activeHoursStart: Int? = null,
    val activeHoursEnd: Int? = null,
    /** Optional user-chosen daily cap. 0 = unlimited (default); the interval drives the cadence. */
    val dailyMax: Int = 0,
    val pausedUntilEpochMs: Long? = null,
    val lastReminderEpochMs: Long? = null,
    val todayShownCount: Int = 0,
    val todayCountEpochDay: Long? = null,
)

/** What a general-reminder alarm is for. Decided when it is scheduled, never guessed from the delivery time. */
enum class SlotKind { INTENTION, POST }

data class ReminderSlot(val atMs: Long, val kind: SlotKind)

object ReminderSchedule {
    /** The evening post slot. */
    val POST_TIME: LocalTime = LocalTime.of(21, 0)

    /** An hourly intention that would land this close before a fixed slot is dropped: the fixed one comes instead. */
    const val FIXED_SLOT_GUARD_MS = 60 * 60_000L

    val intervals = linkedMapOf(60 to "كل ساعة", 180 to "كل ٣ ساعات", 360 to "كل ٦ ساعات", 720 to "كل ١٢ ساعة")
    fun interval(value: Int?): Int = intervals.keys.firstOrNull { it >= (value ?: 60) } ?: 720

    fun isPostSlot(due: Long, zone: ZoneId): Boolean {
        val local = java.time.Instant.ofEpochMilli(due).atZone(zone)
        return local.hour == 21 && local.minute == 0
    }

    fun intention(due: Long, zone: ZoneId): String {
        val local = java.time.Instant.ofEpochMilli(due).atZone(zone)
        if (local.hour == 7) return "حوّل العادة إلى عبادة. انوِ بعملك الكسب الحلال ونفع الناس، وبطعامك التقوّي على الطاعة. وجدّد نيتك في الصلاة حتى لا تؤدّيها وأنت غافل."
        val lines = listOf(
            "قبل أن تبدأ عملك، انوِ أن تتقنه وتنفع به غيرك.",
            "عند طعامك سمِّ الله، وانوِ أن تتقوّى به على طاعته.",
            "في المواصلات أو وقت الانتظار، جرّب أن تقرأ صفحة من القرآن.",
            "قبل صلاتك توقّف لحظة واستحضر أنك تقف بين يدي الله.",
            "انوِ بكلمتك الطيبة أن تُدخل السرور على قلب إنسان.",
        )
        return lines[Math.floorMod(local.toLocalDate().toEpochDay() + local.hour, lines.size.toLong()).toInt()]
    }


    /**
     * Compute the next reminder wall-clock time in epoch millis, or `null` when:
     * - reminders are disabled,
     * - paused indefinitely,
     * - no valid time exists in the next 14 days (safety bound).
     * Temporary pauses and a reached daily cap move the candidate to resume/the next local day.
     *
     * [nowEpochMs] is injected for testability. [zone] defaults to the device zone.
     */
    fun nextReminder(settings: ReminderSettings, nowEpochMs: Long, zone: ZoneId = ZoneId.systemDefault()): Long? =
        nextSlot(settings, nowEpochMs, zone)?.atMs

    /**
     * The next alarm and what it is for. A slot moved by quiet hours keeps its kind, so a delayed evening
     * post stays a post. In interval mode an intention due less than [FIXED_SLOT_GUARD_MS] before a fixed
     * slot gives way to it, so two reminders never arrive minutes apart.
     */
    fun nextSlot(settings: ReminderSettings, nowEpochMs: Long, zone: ZoneId = ZoneId.systemDefault()): ReminderSlot? {
        if (!settings.enabled) return null
        if (settings.pausedUntilEpochMs == Long.MAX_VALUE) return null
        if (settings.weekdays.isEmpty()) return null

        // Do not cancel the engine during a temporary pause or after reaching today's cap: schedule
        // the resume/next-local-day alarm instead, otherwise reminders would never restart alone.
        var from = nowEpochMs + 5_000L // small safety margin so we do not reschedule the past
        settings.pausedUntilEpochMs?.let { pausedUntil ->
            if (pausedUntil > nowEpochMs) from = maxOf(from, pausedUntil + 5_000L)
        }
        if (isDailyCapReached(settings, nowEpochMs, zone)) {
            val tomorrow = LocalDate.ofEpochDay(WaDates.epochDayOf(nowEpochMs, zone)).plusDays(1)
            val tomorrowStart = tomorrow.atStartOfDay(zone).toInstant().toEpochMilli()
            from = maxOf(from, tomorrowStart + 5_000L)
        }
        val limitDay = LocalDate.ofEpochDay(WaDates.epochDayOf(nowEpochMs, zone)).plusDays(14)

        return when (settings.mode) {
            ReminderMode.FIXED_TIMES -> nextFixed(settings, from, limitDay, zone)
            ReminderMode.INTERVAL -> {
                val fixed = nextFixed(settings.copy(fixedTimes = ReminderSettings().fixedTimes), from, limitDay, zone)
                val interval = nextIntervalTime(settings, from, limitDay, zone)
                when {
                    interval == null -> fixed
                    fixed == null -> ReminderSlot(interval, SlotKind.INTENTION)
                    fixed.atMs <= interval || fixed.atMs - interval < FIXED_SLOT_GUARD_MS -> fixed
                    else -> ReminderSlot(interval, SlotKind.INTENTION)
                }
            }
        }
    }

    /** True when the user set a daily cap (> 0) and today's shown count has reached it. */
    fun isDailyCapReached(settings: ReminderSettings, nowEpochMs: Long, zone: ZoneId): Boolean {
        if (settings.dailyMax <= 0) return false
        val today = WaDates.epochDayOf(nowEpochMs, zone)
        return settings.todayCountEpochDay == today && settings.todayShownCount >= settings.dailyMax
    }

    /** Advance counters when a reminder is shown. */
    fun recordShown(
        settings: ReminderSettings,
        shownAtEpochMs: Long,
        zone: ZoneId = ZoneId.systemDefault(),
        /** False when Android blocked it: the cadence moves on, but the daily cap counts only what was seen. */
        delivered: Boolean = true,
    ): ReminderSettings {
        val today = WaDates.epochDayOf(shownAtEpochMs, zone)
        val before = if (settings.todayCountEpochDay == today) settings.todayShownCount else 0
        val count = if (delivered) before + 1 else before
        return settings.copy(
            lastReminderEpochMs = shownAtEpochMs,
            todayShownCount = count,
            todayCountEpochDay = today,
        )
    }

    /** True when [epochMs] is inside the user's quiet hours (start inclusive, end exclusive). */
    fun isQuiet(settings: ReminderSettings, epochMs: Long, zone: ZoneId): Boolean {
        val start = settings.quietHoursStart ?: return false
        val end = settings.quietHoursEnd ?: return false
        if (start == end) return false
        val minute = minuteOfDay(epochMs, zone)
        return if (start < end) minute in start until end else minute >= start || minute < end
    }

    /** Pause reminders until [untilEpochMs]. Use Long.MAX_VALUE for indefinite. */
    fun pauseUntil(settings: ReminderSettings, untilEpochMs: Long): ReminderSettings =
        settings.copy(pausedUntilEpochMs = untilEpochMs)

    /** Clear any active pause. */
    fun resume(settings: ReminderSettings): ReminderSettings =
        settings.copy(pausedUntilEpochMs = null)

    private fun nextFixed(
        settings: ReminderSettings,
        fromMs: Long,
        limitDay: LocalDate,
        zone: ZoneId,
    ): ReminderSlot? {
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
                if (adjusted != null) return ReminderSlot(adjusted, if (time == POST_TIME) SlotKind.POST else SlotKind.INTENTION)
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
        val intervalMs = interval(settings.intervalMinutes) * 60_000L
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
    private fun clampAndSkip(settings: ReminderSettings, candidateMs: Long, zone: ZoneId, jumps: Int = 0): Long? {
        // Quiet hours may cover the entire active window.
        if (jumps > 32) return null
        val date = WaDates.localDate(candidateMs, zone)
        if (date.dayOfWeek !in settings.weekdays) {
            val next = nextWeekday(date.plusDays(1), settings.weekdays) ?: return null
            return clampAndSkip(settings, next.atStartOfDay(zone).toInstant().toEpochMilli(), zone, jumps + 1)
        }
        val minuteOfDay = minuteOfDay(candidateMs, zone)

        // Quiet hours: skip to the end (handles overnight windows).
        val quietStart = settings.quietHoursStart
        val quietEnd = settings.quietHoursEnd
        // Equal endpoints are treated as "no quiet window"; otherwise jumping to the end would
        // recurse forever when a reminder lands exactly on that minute.
        if (quietStart != null && quietEnd != null && quietStart != quietEnd) {
            // Start is inclusive and end is exclusive: at quietEnd the reminder is allowed.
            // Inclusive-end arithmetic previously jumped to the same timestamp forever.
            val insideQuiet = if (quietStart <= quietEnd) {
                minuteOfDay in quietStart until quietEnd
            } else {
                minuteOfDay >= quietStart || minuteOfDay < quietEnd
            }
            if (insideQuiet) {
                val nextMs = if (quietStart <= quietEnd) {
                    ZonedDateTime.of(date, LocalTime.of(quietEnd / 60, quietEnd % 60), zone).toInstant().toEpochMilli()
                } else if (minuteOfDay >= quietStart) {
                    date.plusDays(1).atTime(quietEnd / 60, quietEnd % 60).atZone(zone).toInstant().toEpochMilli()
                } else {
                    ZonedDateTime.of(date, LocalTime.of(quietEnd / 60, quietEnd % 60), zone).toInstant().toEpochMilli()
                }
                return clampAndSkip(settings, nextMs, zone, jumps + 1)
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
                return clampAndSkip(settings, startMs, zone, jumps + 1)
            }
            if (minuteOfDay > activeEnd) {
                val nextDate = nextWeekday(date.plusDays(1), settings.weekdays) ?: return null
                val startMs = ZonedDateTime.of(nextDate, LocalTime.of(activeStart / 60, activeStart % 60), zone)
                    .toInstant().toEpochMilli()
                return clampAndSkip(settings, startMs, zone, jumps + 1)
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

/**
 * One-time reading rule for the daily cap. Older builds persisted `reminder_daily_max` on every
 * settings write (default 20) and the only control was a 1..60 slider, so 20 and 60 were the
 * values users ended up with without ever choosing a limit - the reported hidden "60 a day" cap.
 * The new key holds the resolved value; until it exists the legacy value is mapped:
 * absent, 20 (old silent default) or >= 60 (old slider ceiling) -> unlimited (0); any other
 * legacy value was moved deliberately and is preserved.
 */
object DailyCapMigration {
    const val UNLIMITED = 0
    private const val LEGACY_DEFAULT = 20
    private const val LEGACY_CEILING = 60

    fun resolve(current: Int?, legacy: Int?): Int {
        if (current != null) return current.coerceAtLeast(0)
        return when {
            legacy == null -> UNLIMITED
            legacy == LEGACY_DEFAULT -> UNLIMITED
            legacy >= LEGACY_CEILING -> UNLIMITED
            legacy <= 0 -> UNLIMITED
            else -> legacy
        }
    }
}
