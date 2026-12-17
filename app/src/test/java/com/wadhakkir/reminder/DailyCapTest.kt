package com.wadhakkir.reminder

import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.reminder.domain.DailyCapMigration
import com.wadhakkir.feature.reminder.domain.ReminderMode
import com.wadhakkir.feature.reminder.domain.ReminderSchedule
import com.wadhakkir.feature.reminder.domain.ReminderSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class DailyCapTest {
    private val zone: ZoneId = ZoneId.of("UTC")
    private fun at(day: Long, h: Int, m: Int) =
        ZonedDateTime.of(LocalDate.ofEpochDay(day), LocalTime.of(h, m), zone).toInstant().toEpochMilli()

    @Test
    fun defaultIsUnlimited() {
        assertEquals(0, ReminderSettings().dailyMax)
    }

    @Test
    fun legacyHiddenDefaultsResolveToUnlimitedButDeliberateCapsArePreserved() {
        assertEquals(0, DailyCapMigration.resolve(current = null, legacy = null))
        assertEquals(0, DailyCapMigration.resolve(current = null, legacy = 20)) // old silent default
        assertEquals(0, DailyCapMigration.resolve(current = null, legacy = 60)) // old slider ceiling
        assertEquals(35, DailyCapMigration.resolve(current = null, legacy = 35)) // chosen by the user
        // Once resolved, the new key wins and is never re-migrated.
        assertEquals(0, DailyCapMigration.resolve(current = 0, legacy = 35))
        assertEquals(120, DailyCapMigration.resolve(current = 120, legacy = 20))
    }

    @Test
    fun legacyMinuteIntervalRunsHourlyAcrossDaysWithoutHiddenCaps() {
        var now = at(0, 6, 0)
        var s = ReminderSettings(enabled = true, mode = ReminderMode.INTERVAL, intervalMinutes = 1, lastReminderEpochMs = now)
        repeat(300) {
            val next = ReminderSchedule.nextReminder(s, now, zone)!!
            assertEquals("hourly tick $it", now + 3_600_000L, next)
            now = next
            s = ReminderSchedule.recordShown(s, now, zone)
        }
        assertEquals(19, s.todayShownCount) // day 12 at 18:00, including midnight
        assertFalse(ReminderSchedule.isDailyCapReached(s, now, zone))
    }

    @Test
    fun userSelectedIntervalsDriveTheCadence() {
        for (legacy in listOf(1, 3, 5, 10, 15, 30)) assertEquals(60, ReminderSchedule.interval(legacy))
        for (minutes in listOf(60, 180, 360, 720)) {
            val last = at(0, 7, 0)
            val s = ReminderSettings(
                enabled = true, mode = ReminderMode.INTERVAL, intervalMinutes = minutes,
                lastReminderEpochMs = last, todayShownCount = 500, todayCountEpochDay = 0,
            )
            assertEquals(last + minutes * 60_000L, ReminderSchedule.nextReminder(s, last, zone))
        }
    }

    @Test
    fun anExplicitUserCapIsStillHonoured() {
        val now = at(0, 12, 0)
        val s = ReminderSettings(
            enabled = true, mode = ReminderMode.INTERVAL, intervalMinutes = 1, dailyMax = 100,
            todayShownCount = 100, todayCountEpochDay = WaDates.epochDayOf(now, zone),
        )
        assertTrue(ReminderSchedule.isDailyCapReached(s, now, zone))
        assertTrue(ReminderSchedule.nextReminder(s, now, zone)!! >= at(1, 0, 0))
    }
}
