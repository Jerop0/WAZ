package com.wadhakkir.feature.today.domain

import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.quran.data.DailyQuranEntity
import java.time.LocalDate
import java.time.ZoneId

/** The next prayer time from the user's own configured times. [minutesLeft] is rounded up. */
data class UpcomingPrayer(val prayer: PrayerName, val minuteOfDay: Int, val minutesLeft: Int, val tomorrow: Boolean)

/** The times of a day as the first page shows them. Sunrise is a time and not a prayer. */
enum class DayTime(val labelAr: String, val prayer: PrayerName?) {
    FAJR(PrayerName.FAJR.labelAr, PrayerName.FAJR), SUNRISE("الشروق", null), DHUHR(PrayerName.DHUHR.labelAr, PrayerName.DHUHR), ASR(PrayerName.ASR.labelAr, PrayerName.ASR),
    MAGHRIB(PrayerName.MAGHRIB.labelAr, PrayerName.MAGHRIB), ISHA(PrayerName.ISHA.labelAr, PrayerName.ISHA);

    companion object {
        /** The five prayers of a place and its sunrise, which has no time near the poles. */
        fun of(prayers: Map<PrayerName, Int>, sunrise: Int?): Map<DayTime, Int> =
            entries.mapNotNull { t -> (if (t.prayer == null) sunrise.takeIf { prayers.isNotEmpty() } else prayers[t.prayer])?.let { t to it } }.toMap()
    }
}

/** The next time of the day, sunrise included, and the [prayer] after it, which is the same one unless sunrise comes first. */
data class NextTime(val time: DayTime, val minuteOfDay: Int, val minutesLeft: Int, val tomorrow: Boolean, val prayer: UpcomingPrayer) {
    val isSunrise: Boolean get() = time == DayTime.SUNRISE

    /** «القادم بعد الفجر». */
    val headAr: String get() = when {
        isSunrise -> "القادم بعد الفجر"
        time == DayTime.FAJR && !tomorrow -> "الصلاة القادمة"
        time == DayTime.FAJR -> "القادم بعد العشاء"
        else -> "القادم بعد " + DayTime.entries[time.ordinal - 1].labelAr
    }
    val nameAr: String get() = if (tomorrow) "فجر الغد" else time.labelAr
}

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

    /** As [upcoming], with sunrise between الفجر and الظهر. */
    fun next(today: Map<DayTime, Int>, tomorrow: Map<DayTime, Int>, nowMs: Long, zone: ZoneId): NextTime? {
        fun prayers(t: Map<DayTime, Int>) = t.mapNotNull { (k, v) -> k.prayer?.let { it to v } }.toMap()
        val prayer = upcoming(prayers(today), prayers(tomorrow), nowMs, zone) ?: return null
        val sunrise = today[DayTime.SUNRISE]
        if (sunrise != null && prayer.prayer == PrayerName.DHUHR && !prayer.tomorrow) {
            val at = LocalDate.ofEpochDay(WaDates.epochDayOf(nowMs, zone)).atTime(sunrise / 60, sunrise % 60).atZone(zone).toInstant().toEpochMilli()
            val left = ((at - nowMs + 59_999L) / 60_000L).toInt()
            if (left > 0) return NextTime(DayTime.SUNRISE, sunrise, left, tomorrow = false, prayer)
        }
        return NextTime(DayTime.entries.first { it.prayer == prayer.prayer }, prayer.minuteOfDay, prayer.minutesLeft, prayer.tomorrow, prayer)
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

/** What a screen reader says for the line of the day. Pure. */
object DayPath {
    fun words(times: Map<DayTime, Int>, next: NextTime): String = if (next.tomorrow) "مضت صلوات اليوم. القادم فجر الغد" else
        times.keys.filter { it < next.time }.lastOrNull().let { passed -> (if (passed == null) "" else "مضى ${passed.labelAr}. ") + "القادم ${next.time.labelAr}" }
}
