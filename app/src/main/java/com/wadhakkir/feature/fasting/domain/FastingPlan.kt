package com.wadhakkir.feature.fasting.domain

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

enum class FastingAlertKind { EVE, BEFORE_FAJR, MIDDAY, BEFORE_MAGHRIB }

/** One fasting notification: [date] is the fasting day it is about. */
data class FastingAlert(val kind: FastingAlertKind, val date: LocalDate, val atMs: Long) {
    /** Stable within a day, so a repeated alarm is recognised and two kinds never replace each other. */
    val slot: String get() = "${kind.name}:$date"
}

data class FastingSettings(
    val enabled: Boolean = true,
    val groups: Set<OccasionGroup> = OccasionGroup.entries.toSet(),
    val beforeFajr: Boolean = false,
)

/** The user's own answers, by epoch day. Nothing is assumed without one. */
data class FastingAnswers(val intended: Set<Long> = emptySet(), val declined: Set<Long> = emptySet(),
    val askDay: Long? = null, val askAt: Long? = null,
    /** «ذكّرني مساء قبلها» on single days of the calendar, also while the reminder of all days is off. */
    val reminded: Set<Long> = emptySet())

/** Prayer minutes of one day, when the city is configured. */
data class DayTimes(val fajr: Int?, val dhuhr: Int?, val maghrib: Int?, val isha: Int?)

/**
 * When to remind, at most once per kind per day:
 * - the evening before a suggested day (after Isha, or 21:30 without prayer times), unless the user already answered;
 * - only for a day the user said they will fast: before Fajr (optional), a gentle line after Dhuhr, and before Maghrib.
 */
object FastingPlan {
    private val EVE_FALLBACK: LocalTime = LocalTime.of(21, 30)
    const val MAX_LATE_MS = 90 * 60_000L

    fun next(
        nowMs: Long,
        zone: ZoneId,
        settings: FastingSettings,
        answers: FastingAnswers,
        dayOf: (LocalDate) -> FastingDay,
        timesOf: (LocalDate) -> DayTimes?,
    ): FastingAlert? {
        if (!settings.enabled && answers.reminded.isEmpty()) return null
        val today = java.time.Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        fun at(date: LocalDate, minute: Int) = date.atStartOfDay().plusMinutes(minute.toLong()).atZone(zone).toInstant().toEpochMilli()
        val alerts = mutableListOf<FastingAlert>()
        // Annual-only selections can be dormant for most of a Hijri year.
        for (offset in 0L..370L) {
            if (offset > 1 && alerts.any { it.atMs > nowMs + 1_000L }) break
            val date = today.plusDays(offset)
            val key = date.toEpochDay()
            val day = dayOf(date)
            if (isAsked(day, settings, answers) && key !in answers.intended && key !in answers.declined) {
                val eve = date.minusDays(1)
                val requested = answers.askAt?.takeIf { answers.askDay == key }
                val due = requested ?: timesOf(eve)?.isha?.let { at(eve, it + 30) }
                    ?: at(eve, EVE_FALLBACK.hour * 60 + EVE_FALLBACK.minute)
                if (due < date.atStartOfDay(zone).toInstant().toEpochMilli()) {
                    alerts += FastingAlert(FastingAlertKind.EVE, date, due)
                }
            }
            if (settings.enabled && key in answers.intended && day.noFast == null) {
                val times = timesOf(date)
                times?.fajr?.let { if (settings.beforeFajr) alerts += FastingAlert(FastingAlertKind.BEFORE_FAJR, date, at(date, it - 45)) }
                alerts += FastingAlert(FastingAlertKind.MIDDAY, date, at(date, (times?.dhuhr ?: 12 * 60) + 90))
                times?.maghrib?.let { alerts += FastingAlert(FastingAlertKind.BEFORE_MAGHRIB, date, at(date, it - 20)) }
            }
        }
        return alerts.filter { it.atMs > nowMs + 1_000L }.minByOrNull { it.atMs }
    }

    /** Whether the evening before [day] speaks of it. */
    fun isAsked(day: FastingDay, settings: FastingSettings, answers: FastingAnswers): Boolean =
        settings.enabled && FastingCalendar.wanted(day, settings.groups).isNotEmpty() || day.suggested && day.date.toEpochDay() in answers.reminded

    /** An alert that arrives too late, or after the fast ended, is dropped rather than shown out of place. */
    fun isStale(alert: FastingAlert, nowMs: Long, zone: ZoneId, current: DayTimes? = null): Boolean {
        if (nowMs < alert.atMs || nowMs - alert.atMs > MAX_LATE_MS) return true
        val date = alert.date
        fun at(minute: Int) = date.atStartOfDay().plusMinutes(minute.toLong()).atZone(zone).toInstant().toEpochMilli()
        val end = when (alert.kind) {
            FastingAlertKind.EVE -> at(0)
            FastingAlertKind.BEFORE_FAJR -> current?.fajr?.let(::at) ?: alert.atMs + 45 * 60_000L
            FastingAlertKind.BEFORE_MAGHRIB -> current?.maghrib?.let(::at) ?: alert.atMs + 20 * 60_000L
            FastingAlertKind.MIDDAY -> current?.maghrib?.let(::at) ?: at(1440)
        }
        return nowMs >= end
    }
}
