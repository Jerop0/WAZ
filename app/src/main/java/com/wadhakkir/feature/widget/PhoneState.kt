package com.wadhakkir.feature.widget

import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.prayer.data.PrayerLocation
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.prayer.domain.PrayerTimes
import com.wadhakkir.feature.tasks.domain.TaskSchedule
import com.wadhakkir.feature.today.domain.DayTime
import com.wadhakkir.feature.today.domain.NextTime
import com.wadhakkir.feature.today.domain.TodayWorship
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** What the widgets and the lock screen show at one moment. [next] is null without a city. */
data class PhoneState(
    val day: Long,
    val hijri: String,
    val ramadan: String?,
    val line: String,
    val dhikr: String,
    val use24h: Boolean = false,
    val times: Map<DayTime, Int> = emptyMap(),
    val nowMinute: Int = 0,
    val next: NextTime? = null,
    val nextAtMs: Long = 0,
    val done: Set<PrayerName> = emptySet(),
) {
    /** «العصر ٢:٤٧». */
    val nextAr: String? get() = next?.let { "${it.nameAr} ${TaskSchedule.formatClock(it.minuteOfDay, use24h)}" }
    /** Under sunrise, which is not a prayer. */
    val prayerAfterAr: String? get() = next?.takeIf { it.isSunrise }?.let { "الصلاة القادمة: ${it.prayer.prayer.labelAr}" }
    val countAr: String get() = "${WaDates.formatNumber(done.size.toLong())} من ${WaDates.formatNumber(PrayerName.entries.size.toLong())}"

    /** A prayer is marked only after its time has come. */
    fun canMark(prayer: PrayerName): Boolean = DayTime.entries.first { it.prayer == prayer }.let { t -> times[t]?.let { it <= nowMinute } } == true

    companion object {
        /** The next time of a place, with its moment; the clock may have changed in between, so the moment comes from the calendar. */
        fun next(place: PrayerLocation, nowMs: Long, zone: ZoneId): Triple<Map<DayTime, Int>, NextTime, Long>? {
            val lat = place.lat ?: return null
            val lon = place.lon ?: return null
            val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
            fun of(date: LocalDate): Map<DayTime, Int> {
                val offset = date.atTime(12, 0).atZone(zone).offset.totalSeconds / 3600.0
                return DayTime.of(place.timesOn(date, offset), PrayerTimes.sunrise(date, lat, lon, offset))
            }
            val times = of(today)
            val next = TodayWorship.next(times, of(today.plusDays(1)), nowMs, zone) ?: return null
            val at = today.plusDays(if (next.tomorrow) 1 else 0).atTime(next.minuteOfDay / 60, next.minuteOfDay % 60).atZone(zone).toInstant().toEpochMilli()
            return Triple(times, next, at)
        }

        /** The next moment to write the widgets again: five minutes, or the time itself, whichever comes first. */
        fun nextRefresh(nowMs: Long, nextAtMs: Long?): Long {
            val five = nowMs - nowMs % EVERY_MS + EVERY_MS
            return if (nextAtMs != null && nextAtMs > nowMs) minOf(five, nextAtMs + 1_000L) else five
        }

        const val MINUTES = 5L
        private const val EVERY_MS = MINUTES * 60_000L
    }
}
