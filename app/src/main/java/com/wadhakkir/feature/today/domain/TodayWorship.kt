package com.wadhakkir.feature.today.domain

import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.quran.data.DailyQuranEntity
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

    /** The daily adhkar section that fits the hour. Uses the user's prayer times when they are known. */
    fun sectionFor(nowMinute: Int, fajr: Int?, asr: Int?): String = when {
        nowMinute < (fajr ?: DEFAULT_FAJR) || nowMinute >= NIGHT -> "sleep"
        nowMinute < (asr ?: DEFAULT_ASR) -> "morning"
        else -> "evening"
    }

    /** An item counts as done only when its full count was tapped. */
    fun progress(sectionId: String, titleAr: String, counts: List<Int>, tapped: Map<Int, Int>): SectionProgress =
        SectionProgress(sectionId, titleAr, counts.indices.count { (tapped[it] ?: 0) >= counts[it] }, counts.size)

    /** What is left of the target the user set for the day: «بقيت صفحتان». Null without a target, or when it is reached. */
    fun leftToRead(quran: DailyQuranEntity): String? = when {
        quran.pagesRemaining > 0 -> "بقيت " + counted(quran.pagesRemaining, "صفحة", "صفحتان", "صفحات")
        quran.ayahsRemaining > 0 -> "بقيت " + counted(quran.ayahsRemaining, "آية", "آيتان", "آيات")
        else -> null
    }

    private fun counted(n: Int, one: String, two: String, few: String): String = when (n) {
        1 -> one
        2 -> two
        else -> WaDates.formatNumber(n.toLong()) + " " + if (n % 100 in 3..10) few else one
    }

    /** One stable choice per local day; null for an empty list. */
    fun <T> ofTheDay(items: List<T>, epochDay: Long): T? =
        if (items.isEmpty()) null else items[Math.floorMod(epochDay, items.size.toLong()).toInt()]

    /** The adhkar and the Quran of one day, each done or not. The next one is what fits the hour, else the first that is left. */
    fun wird(done: Set<WirdPart>, sectionNow: String): Wird {
        val left = WirdPart.entries.filter { it !in done }
        return Wird(done, left.firstOrNull { it.sectionId == sectionNow } ?: left.firstOrNull())
    }
}

/** The four parts of the day's wird. [sectionId] is the adhkar section, null for the Quran. */
enum class WirdPart(val sectionId: String?) { MORNING("morning"), QURAN(null), EVENING("evening"), SLEEP("sleep") }

data class Wird(val done: Set<WirdPart> = emptySet(), val next: WirdPart? = WirdPart.MORNING)

/** The line of the day: five prayers at equal distances, and the sun between them where the time stands now. Pure. */
object DayPath {
    /** Where prayer [i] stands, 0 at the start of the day and 1 at its end: the middle of its column. */
    fun node(i: Int): Float = (2 * i + 1) / 10f

    /** Null until the five times are known. */
    fun sun(times: Map<PrayerName, Int>, nowMinute: Int): Float? {
        val t = PrayerName.entries.map { times[it] ?: return null }
        val passed = t.count { it <= nowMinute }
        fun part(from: Int, to: Int) = if (to <= from) 0f else ((nowMinute - from).toFloat() / (to - from)).coerceIn(0f, 1f)
        return when (passed) {
            0 -> node(0) * part(0, t.first())
            t.size -> node(t.lastIndex) + (1f - node(t.lastIndex)) * part(t.last(), 24 * 60)
            else -> node(passed - 1) + (node(passed) - node(passed - 1)) * part(t[passed - 1], t[passed])
        }
    }

    /** What a screen reader says for the picture. */
    fun words(times: Map<PrayerName, Int>, nowMinute: Int): String {
        val passed = PrayerName.entries.filter { (times[it] ?: Int.MAX_VALUE) <= nowMinute }
        return "خط اليوم: " + when {
            passed.isEmpty() -> "الوقت قبل الفجر"
            passed.size == PrayerName.entries.size -> "الوقت بعد العشاء"
            else -> "الشمس بين ${passed.last().labelAr} و${PrayerName.entries[passed.size].labelAr}"
        }
    }
}
