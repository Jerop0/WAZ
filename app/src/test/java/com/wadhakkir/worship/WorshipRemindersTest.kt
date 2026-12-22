package com.wadhakkir.worship

import com.wadhakkir.feature.worship.domain.DayTimes
import com.wadhakkir.feature.worship.domain.NightAt
import com.wadhakkir.feature.worship.domain.WorshipEvent
import com.wadhakkir.feature.worship.domain.WorshipReminderSettings
import com.wadhakkir.feature.worship.domain.WorshipReminders
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorshipRemindersTest {
    private val zone = ZoneId.of("Africa/Cairo")
    private val day = LocalDate.of(2026, 1, 6) // Tuesday
    // Cairo-like January times: sunrise 06:50, Dhuhr 12:05, Maghrib 17:15, Isha 18:35, Fajr 05:20
    private val times: (Long) -> DayTimes = { DayTimes(6 * 60 + 50, 12 * 60 + 5, 17 * 60 + 15, 18 * 60 + 35, 5 * 60 + 20) }
    private fun ms(d: LocalDate, h: Int, m: Int) = d.atTime(h, m).atZone(zone).toInstant().toEpochMilli()
    private fun local(msValue: Long) = ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(msValue), zone)

    @Test fun nothingWhenEverythingIsOff() {
        assertNull(WorshipReminders.next(WorshipReminderSettings(), ms(day, 5, 0), zone, times))
    }

    @Test fun duhaIsTheMiddleOfTheWindowNeverSunrise() {
        val due = WorshipReminders.next(WorshipReminderSettings(duha = true), ms(day, 6, 0), zone, times)!!
        assertEquals(WorshipEvent.DUHA, due.event)
        // window 07:05..11:55, middle 09:30
        assertEquals(9 * 60 + 30, local(due.atMs).let { it.hour * 60 + it.minute })
        assertTrue(local(due.atMs).hour * 60 + local(due.atMs).minute > 6 * 60 + 50)
    }

    @Test fun lastThirdFollowsTheNightNotMidnight() {
        val due = WorshipReminders.next(WorshipReminderSettings(lastThird = true), ms(day, 20, 0), zone, times)!!
        // night 17:15 -> 05:20 (12 h 05): a third is 4 h 01 min 40 s, so the last third starts 01:18
        val at = local(due.atMs)
        assertEquals(day.plusDays(1), at.toLocalDate())
        assertEquals(1 * 60 + 18, at.hour * 60 + at.minute)
    }

    @Test fun nightAndWitrTimesAfterMidnightBelongToThatNight() {
        val s = WorshipReminderSettings(witr = true, witrMinute = 23 * 60, night = true, nightMinute = 2 * 60)
        val first = WorshipReminders.next(s, ms(day, 22, 0), zone, times)!!
        assertEquals(WorshipEvent.WITR, first.event)
        val second = WorshipReminders.next(s, first.atMs + 60_000, zone, times)!!
        assertEquals(WorshipEvent.NIGHT, second.event)
        assertEquals(day.plusDays(1), local(second.atMs).toLocalDate())
    }

    @Test fun sunriseIsTheCalculatedSunrise() {
        val due = WorshipReminders.next(WorshipReminderSettings(sunrise = true), ms(day, 5, 0), zone, times)!!
        assertEquals(WorshipEvent.SUNRISE, due.event)
        assertEquals(6 * 60 + 50, local(due.atMs).let { it.hour * 60 + it.minute })
    }

    @Test fun nightPrayerFollowsIshaOrTheMiddleOfTheNight() {
        val after = WorshipReminders.next(WorshipReminderSettings(night = true, nightAt = NightAt.AFTER_ISHA), ms(day, 12, 0), zone, times)!!
        assertEquals(19 * 60 + 5, local(after.atMs).let { it.hour * 60 + it.minute })
        // 17:15 -> 05:20 is 12 h 05 min, so its middle is 23:17
        val middle = WorshipReminders.next(WorshipReminderSettings(night = true, nightAt = NightAt.MIDDLE), ms(day, 12, 0), zone, times)!!
        assertEquals(23 * 60 + 17, local(middle.atMs).let { it.hour * 60 + it.minute })
    }

    @Test fun workOnlyOnChosenDays() {
        val s = WorshipReminderSettings(work = true, workMinute = 8 * 60 + 30, workDays = setOf(DayOfWeek.THURSDAY))
        val due = WorshipReminders.next(s, ms(day, 9, 0), zone, times)!!
        assertEquals(DayOfWeek.THURSDAY, local(due.atMs).dayOfWeek)
        assertEquals(8 * 60 + 30, local(due.atMs).let { it.hour * 60 + it.minute })
    }

    @Test fun quietHoursSkipInsteadOfMoving() {
        val s = WorshipReminderSettings(lastThird = true, work = true, workMinute = 8 * 60, workDays = DayOfWeek.entries.toSet())
        val quietNight: (Long) -> Boolean = { local(it).hour < 6 }
        val due = WorshipReminders.next(s, ms(day, 20, 0), zone, times, quietNight)!!
        assertEquals(WorshipEvent.WORK, due.event)
        assertEquals(8 * 60, local(due.atMs).let { it.hour * 60 + it.minute })
    }

    @Test fun withoutPrayerTimesOnlyUserTimedRemindersRemain() {
        val none: (Long) -> DayTimes = { DayTimes(null, null, null, null, null) }
        val s = WorshipReminderSettings(duha = true, lastThird = true, witr = true, witrMinute = 22 * 60)
        val due = WorshipReminders.next(s, ms(day, 12, 0), zone, none)
        assertNotNull(due)
        assertEquals(WorshipEvent.WITR, due!!.event)
        assertEquals("witr:${day.toEpochDay()}", due.slot)
    }
}
