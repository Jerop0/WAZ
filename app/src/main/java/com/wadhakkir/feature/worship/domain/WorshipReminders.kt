package com.wadhakkir.feature.worship.domain

import com.wadhakkir.feature.prayer.domain.PrayerTimes
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId

/** The worship reminders outside the five prayers. Every one is off until the user turns it on. */
enum class WorshipEvent(val occasion: String, val labelAr: String) {
    DUHA("duha", "الضحى"),
    NIGHT("night", "قيام الليل"),
    LAST_THIRD("last_third", "الثلث الأخير"),
    WITR("witr", "الوتر"),
    WORK("work", "العمل"),
}

data class WorshipReminderSettings(
    val duha: Boolean = false,
    val duhaStartAfterSunrise: Int = WorshipTimes.DUHA_START_AFTER_SUNRISE,
    val duhaEndBeforeDhuhr: Int = WorshipTimes.DUHA_END_BEFORE_DHUHR,
    val night: Boolean = false,
    val nightMinute: Int = 22 * 60 + 30,
    val lastThird: Boolean = false,
    val witr: Boolean = false,
    val witrMinute: Int = 22 * 60,
    val work: Boolean = false,
    val workMinute: Int = 8 * 60 + 30,
    val workDays: Set<DayOfWeek> = setOf(DayOfWeek.SUNDAY, DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY),
) {
    val anyEnabled: Boolean get() = duha || night || lastThird || witr || work
}

/** One day's own times in minutes from local midnight; null when unknown (no city, polar day/night). */
data class DayTimes(val sunrise: Int?, val dhuhr: Int?, val maghrib: Int?, val isha: Int?, val fajr: Int?)

data class WorshipDue(val event: WorshipEvent, val atMs: Long, val epochDay: Long) {
    /** Stable name for the delivery log and duplicate checks, e.g. `duha:20500`. */
    val slot: String get() = "${event.occasion}:$epochDay"
}

/**
 * The next worship reminder. Pure: prayer times come from [times], quiet hours from [quiet].
 *
 * Duha: the middle of the Duha window (the preferred time, "حين ترمض الفصال"), never at sunrise.
 * Last third: from the actual Maghrib-to-next-Fajr night ([PrayerTimes.night]), never a fixed hour.
 * Night and Witr: the user's time; a time before noon belongs to the night after that day's Maghrib.
 * Work: the user's time on the chosen weekdays. Anything inside quiet hours is skipped, not moved.
 */
object WorshipReminders {
    fun next(
        settings: WorshipReminderSettings,
        nowMs: Long,
        zone: ZoneId,
        times: (epochDay: Long) -> DayTimes,
        quiet: (epochMs: Long) -> Boolean = { false },
    ): WorshipDue? {
        if (!settings.anyEnabled) return null
        val today = LocalDate.ofInstant(java.time.Instant.ofEpochMilli(nowMs), zone).toEpochDay()
        val out = mutableListOf<WorshipDue>()
        for (day in today - 1..today + 2) out += candidates(settings, day, zone, times)
        return out.filter { it.atMs > nowMs + 1_000L && !quiet(it.atMs) }.minByOrNull { it.atMs }
    }

    fun candidates(settings: WorshipReminderSettings, day: Long, zone: ZoneId, times: (Long) -> DayTimes): List<WorshipDue> {
        val date = LocalDate.ofEpochDay(day)
        val t = times(day)
        fun at(d: LocalDate, minute: Int) = d.atTime(minute / 60, minute % 60).atZone(zone).toInstant().toEpochMilli()
        val out = mutableListOf<WorshipDue>()
        if (settings.duha) {
            WorshipTimes.duha(t.sunrise, t.dhuhr, settings.duhaStartAfterSunrise, settings.duhaEndBeforeDhuhr)?.let {
                out += WorshipDue(WorshipEvent.DUHA, at(date, it.middle), day)
            }
        }
        // Night-time events belong to the night that starts at this day's Maghrib.
        fun nightly(minute: Int) = if (minute < 12 * 60) at(date.plusDays(1), minute) else at(date, minute)
        if (settings.night) out += WorshipDue(WorshipEvent.NIGHT, nightly(settings.nightMinute), day)
        if (settings.witr) out += WorshipDue(WorshipEvent.WITR, nightly(settings.witrMinute), day)
        if (settings.lastThird) {
            val nextFajr = times(day + 1).fajr
            val night = if (t.maghrib != null && t.isha != null && nextFajr != null) {
                PrayerTimes.night(date, zone, t.maghrib, t.isha, nextFajr)
            } else null
            if (night != null) {
                val third = night.lastThird
                out += WorshipDue(WorshipEvent.LAST_THIRD, if (third < t.maghrib!!) at(date.plusDays(1), third) else at(date, third), day)
            }
        }
        if (settings.work && date.dayOfWeek in settings.workDays) {
            out += WorshipDue(WorshipEvent.WORK, at(date, settings.workMinute), day)
        }
        return out
    }
}
