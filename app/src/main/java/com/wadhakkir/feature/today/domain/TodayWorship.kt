package com.wadhakkir.feature.today.domain

import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.prayer.domain.PrayerName
import java.time.LocalDate
import java.time.ZoneId

/** The next prayer time from the user's own configured times. [minutesLeft] is rounded up. */
data class UpcomingPrayer(val prayer: PrayerName, val minuteOfDay: Int, val minutesLeft: Int, val tomorrow: Boolean)

/** Today's counters of one adhkar section, exactly as the user tapped them. */
data class SectionProgress(val sectionId: String, val titleAr: String, val done: Int, val total: Int)

/** Pure rules of the worship part of Today. Nothing here marks an act of worship as done. */
object TodayWorship {
    private const val DEFAULT_ASR = 15 * 60 + 30
    private const val DEFAULT_FAJR = 4 * 60
    private const val NIGHT = 22 * 60

    fun upcoming(
        today: Map<PrayerName, Int>,
        tomorrow: Map<PrayerName, Int>,
        nowMs: Long,
        zone: ZoneId,
    ): UpcomingPrayer? {
        val day = WaDates.epochDayOf(nowMs, zone)
        fun onDay(times: Map<PrayerName, Int>, offset: Long) = times.map { (prayer, minute) ->
            val at = LocalDate.ofEpochDay(day + offset).atTime(minute / 60, minute % 60).atZone(zone).toInstant().toEpochMilli()
            UpcomingPrayer(prayer, minute, ((at - nowMs + 59_999L) / 60_000L).toInt(), offset > 0L)
        }
        return (onDay(today, 0L) + onDay(tomorrow, 1L)).filter { it.minutesLeft > 0 }.minByOrNull { it.minutesLeft }
    }

    fun remainingAr(minutes: Int): String {
        val hours = WaDates.formatNumber((minutes / 60).toLong())
        val rest = WaDates.formatNumber((minutes % 60).toLong())
        return when {
            minutes < 60 -> "متبقٍّ $rest د"
            minutes % 60 == 0 -> "متبقٍّ $hours س"
            else -> "متبقٍّ $hours س و$rest د"
        }
    }

    /** The daily adhkar section that fits the hour. Uses the user's prayer times when they are known. */
    fun sectionFor(nowMinute: Int, fajr: Int?, asr: Int?): String = when {
        nowMinute < (fajr ?: DEFAULT_FAJR) || nowMinute >= NIGHT -> "sleep"
        nowMinute < (asr ?: DEFAULT_ASR) -> "morning"
        else -> "evening"
    }

    /** An item counts as done only when its full count was tapped. */
    fun progress(sectionId: String, titleAr: String, counts: List<Int>, tapped: Map<Int, Int>): SectionProgress =
        SectionProgress(sectionId, titleAr, counts.indices.count { (tapped[it] ?: 0) >= counts[it] }, counts.size)

    /** One stable choice per local day; null for an empty list. */
    fun <T> ofTheDay(items: List<T>, epochDay: Long): T? =
        if (items.isEmpty()) null else items[Math.floorMod(epochDay, items.size.toLong()).toInt()]
}
