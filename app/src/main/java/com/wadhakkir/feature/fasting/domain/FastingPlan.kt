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
data class FastingAnswers(val intended: Set<Long> = emptySet(), val declined: Set<Long> = emptySet())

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
        if (!settings.enabled) return null
        val today = java.time.Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        fun at(date: LocalDate, minute: Int) = date.atTime(minute / 60, minute % 60).atZone(zone).toInstant().toEpochMilli()
        val alerts = mutableListOf<FastingAlert>()
        for (offset in 0L..8L) {
            val date = today.plusDays(offset)
            val key = date.toEpochDay()
            val wanted = FastingCalendar.wanted(dayOf(date), settings.groups)
            val times = timesOf(date)
            if (wanted.isNotEmpty() && key !in answers.intended && key !in answers.declined) {
                val eve = date.minusDays(1)
                val isha = timesOf(eve)?.isha
                alerts += FastingAlert(FastingAlertKind.EVE, date, if (isha != null) at(eve, isha + 30) else at(eve, EVE_FALLBACK.hour * 60 + EVE_FALLBACK.minute))
            }
            if (key in answers.intended && dayOf(date).noFast == null) {
                times?.fajr?.let { if (settings.beforeFajr) alerts += FastingAlert(FastingAlertKind.BEFORE_FAJR, date, at(date, it - 45)) }
                alerts += FastingAlert(FastingAlertKind.MIDDAY, date, at(date, (times?.dhuhr ?: 12 * 60) + 90))
                times?.maghrib?.let { alerts += FastingAlert(FastingAlertKind.BEFORE_MAGHRIB, date, at(date, it - 20)) }
            }
        }
        return alerts.filter { it.atMs > nowMs + 1_000L }.minByOrNull { it.atMs }
    }

    /** An alert that arrives too late, or after the fast ended, is dropped rather than shown out of place. */
    fun isStale(alert: FastingAlert, nowMs: Long, zone: ZoneId): Boolean =
        nowMs - alert.atMs > MAX_LATE_MS || java.time.Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate().isAfter(alert.date)
}
