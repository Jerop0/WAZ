package com.wadhakkir.feature.reminder.domain

import com.wadhakkir.feature.prayer.data.PrayerLocation
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.prayer.domain.PrayerTimes
import com.wadhakkir.feature.worship.domain.Moment
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * The two notifications outside the prayers: «إشعار الشروق» and «إشعار الليل». [time] is their fixed hour, and [pool] the
 * dashboard's name for it. The names in the code are those that alarms and the delivery log have carried since 1.0.
 */
enum class DailyPost(
    val time: LocalTime, val pool: String, val moment: Moment, val adhkarLabel: String, val adhkarRoute: String,
    /** The choice of the time that follows the sun, and the fixed one. */
    val sunLabelAr: String, val clockLabelAr: String,
) {
    MORNING(LocalTime.of(7, 0), "07:00", Moment.MORNING, "أذكار الصباح", "adhkar/morning", "وقت الشروق", "٧ صباحًا"),
    EVENING(LocalTime.of(21, 0), "21:00", Moment.EVENING, "أذكار النوم", "adhkar/sleep", "وقت القيام", "٩ مساءً"),
}

/** [bySun]: it comes at sunrise, or at the start of the last third of the night, and not at the fixed hour. */
data class DailyPostDue(val post: DailyPost, val atMs: Long, val bySun: Boolean) {
    val titleAr: String get() = when {
        post == DailyPost.MORNING -> if (bySun) "وقت الشروق" else "منشور الصباح"
        else -> if (bySun) "وقت القيام" else "قبل أن تنام"
    }
}

/** When they come. Pure. */
object DailyPosts {
    /** The next chosen one strictly after [nowMs]; null when none is chosen. [bySun] holds those that follow the sun. */
    fun next(nowMs: Long, zone: ZoneId, chosen: Set<DailyPost>, bySun: Set<DailyPost> = emptySet(), place: PrayerLocation = PrayerLocation()): DailyPostDue? {
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        // The last third of a night belongs to the evening before it.
        return (-1L..2L).flatMap { offset -> chosen.map { at(today.plusDays(offset), it, zone, it in bySun, place) } }
            .filter { it.atMs > nowMs + 1_000L }.minByOrNull { it.atMs }
    }

    /** The one of [date]. Without a city, or where the sun does not rise, it comes at its fixed hour. */
    fun at(date: LocalDate, post: DailyPost, zone: ZoneId, bySun: Boolean = false, place: PrayerLocation = PrayerLocation()): DailyPostDue {
        val sun = if (!bySun) null else if (post == DailyPost.MORNING) sunrise(date, zone, place) else lastThird(date, zone, place)
        return DailyPostDue(post, sun ?: date.atTime(post.time).atZone(zone).toInstant().toEpochMilli(), sun != null)
    }

    private fun offset(date: LocalDate, zone: ZoneId) = date.atTime(12, 0).atZone(zone).offset.totalSeconds / 3600.0
    private fun ms(date: LocalDate, minute: Int, zone: ZoneId) = date.atTime(minute / 60, minute % 60).atZone(zone).toInstant().toEpochMilli()

    private fun sunrise(date: LocalDate, zone: ZoneId, place: PrayerLocation): Long? {
        val lat = place.lat ?: return null
        val lon = place.lon ?: return null
        return PrayerTimes.sunrise(date, lat, lon, offset(date, zone))?.let { ms(date, it, zone) }
    }

    private fun lastThird(date: LocalDate, zone: ZoneId, place: PrayerLocation): Long? {
        val evening = place.timesOn(date, offset(date, zone))
        val next = date.plusDays(1)
        val dawn = place.timesOn(next, offset(next, zone))[PrayerName.FAJR] ?: return null
        val sunset = evening[PrayerName.MAGHRIB] ?: return null
        val third = PrayerTimes.night(date, zone, sunset, evening[PrayerName.ISHA] ?: return null, dawn)?.lastThird ?: return null
        return ms(if (third < sunset) next else date, third, zone)
    }

    /** The one that an alarm of a version before 1.2.1 belongs to, by its hour; null for the hourly alarms of still older ones. */
    fun of(dueMs: Long, zone: ZoneId): DailyPost? {
        val time = Instant.ofEpochMilli(dueMs).atZone(zone).toLocalTime()
        return DailyPost.entries.firstOrNull { it.time == time }
    }
}
