package com.wadhakkir.feature.availability.domain

import java.time.DayOfWeek

/**
 * The declared weekly free-time template as a set of (dayOfWeek 1..7, hour 0..23) cells.
 * Pure and JVM-tested. Keeps the 168-cell model (7 × 24). Absence of a cell is
 * UNSPECIFIED and never counts as free.
 */
data class WeeklyAvailability(val cells: Set<Pair<Int, Int>> = emptySet()) {

    fun isAvailable(day: DayOfWeek, hour: Int): Boolean = (day.value to hour) in cells

    fun hoursOf(day: DayOfWeek): List<Int> = cells.filter { it.first == day.value }.map { it.second }.sorted()

    /** Contiguous available hour ranges for a day, e.g. `18..21` shown as "18:00 – 22:00". */
    fun rangesOf(day: DayOfWeek): List<IntRange> = mergeHours(hoursOf(day))

    val totalHours: Int get() = cells.size

    fun isEmpty(): Boolean = cells.isEmpty()

    companion object {
        /** Merge sorted distinct hours into contiguous closed ranges (start..endInclusive). */
        fun mergeHours(hours: List<Int>): List<IntRange> {
            if (hours.isEmpty()) return emptyList()
            val sorted = hours.distinct().sorted()
            val out = ArrayList<IntRange>()
            var start = sorted.first()
            var prev = start
            for (h in sorted.drop(1)) {
                if (h == prev + 1) prev = h else { out.add(start..prev); start = h; prev = h }
            }
            out.add(start..prev)
            return out
        }

        /** "18:00 – 23:00" for the range 18..22 (end hour shown as the hour after the last cell). */
        fun formatRange(range: IntRange, formatHour: (Int) -> String): String =
            "${formatHour(range.first)} – ${formatHour((range.last + 1).coerceAtMost(24))}"
    }
}

/** A single half-open minute-of-day span `startMinute until endMinute` on one calendar day. */
data class MinuteSpan(val startMinute: Int, val endMinute: Int)

object AvailabilityMath {
    /**
     * Minutes of [day] that fall OUTSIDE declared availability for the task span
     * `startMinute until endMinute`. Empty means the task sits fully inside free time. Used to
     * warn (never block) when scheduling outside declared free time. If the day has NO
     * declared availability, nothing is flagged (the user simply hasn't declared any).
     */
    fun outsideAvailability(avail: WeeklyAvailability, day: DayOfWeek, startMinute: Int, endMinute: Int): Boolean {
        if (avail.hoursOf(day).isEmpty()) return false
        val freeMinutes = avail.hoursOf(day).flatMapTo(HashSet()) { h -> (h * 60 until (h + 1) * 60) }
        return (startMinute until endMinute).any { it !in freeMinutes }
    }

    /** Free hours of [day] with no overlap from the given busy hour-sets (e.g. scheduled tasks). */
    fun freeHoursNotBusy(avail: WeeklyAvailability, day: DayOfWeek, busyHours: Set<Int>): List<Int> =
        avail.hoursOf(day).filter { it !in busyHours }
}
