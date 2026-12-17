package com.wadhakkir.reminder

import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.reminder.domain.ReminderMode
import com.wadhakkir.feature.reminder.domain.ReminderSchedule
import com.wadhakkir.feature.reminder.domain.ReminderSettings
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class ReminderScheduleRecoveryTest {
    @Test
    fun impossibleWindowsDoNotRecurseForever() {
        val settings = ReminderSettings(enabled = true, activeHoursStart = 420, activeHoursEnd = 480,
            quietHoursStart = 360, quietHoursEnd = 540)
        assertEquals(null, ReminderSchedule.nextReminder(settings, at(0, 6, 0), zone))
    }

    @Test
    fun morningIntentionsAndEveningPostHaveSeparateSlots() {
        val settings = ReminderSettings(enabled = true)
        assertEquals(at(0, 7, 0), ReminderSchedule.nextReminder(settings, at(0, 6, 30), zone))
        assertEquals(at(0, 21, 0), ReminderSchedule.nextReminder(settings, at(0, 7, 0), zone))
        assertEquals(false, ReminderSchedule.isPostSlot(at(0, 7, 0), zone))
        assertEquals(true, ReminderSchedule.isPostSlot(at(0, 21, 0), zone))
        assertEquals(true, ReminderSchedule.intention(at(0, 7, 0), zone).contains("بطعامك"))
    }

    @Test
    fun shortLegacyIntervalsAreRaisedAndLongIntervalsKeepThePostSlot() {
        val settings = ReminderSettings(enabled = true, mode = ReminderMode.INTERVAL,
            lastReminderEpochMs = at(0, 12, 0), intervalMinutes = 5)
        assertEquals(at(0, 13, 0), ReminderSchedule.nextReminder(settings, at(0, 12, 0), zone))
        assertEquals(at(0, 21, 0), ReminderSchedule.nextReminder(settings.copy(intervalMinutes = 720), at(0, 12, 0), zone))
        assertEquals(listOf(60, 180, 360, 720), ReminderSchedule.intervals.keys.toList())
    }

    private val zone: ZoneId = ZoneId.of("UTC")

    private fun at(day: Long, hour: Int, minute: Int): Long =
        ZonedDateTime.of(java.time.LocalDate.ofEpochDay(day), LocalTime.of(hour, minute), zone)
            .toInstant().toEpochMilli()

    @Test
    fun `quiet end is exclusive and does not recurse at the same timestamp`() {
        val now = at(0, 23, 30)
        val settings = ReminderSettings(
            enabled = true,
            mode = ReminderMode.INTERVAL,
            intervalMinutes = 5,
            quietHoursStart = 22 * 60,
            quietHoursEnd = 7 * 60,
        )

        assertEquals(at(1, 7, 0), ReminderSchedule.nextReminder(settings, now, zone))
    }

    @Test
    fun `equal quiet endpoints disable the quiet window`() {
        val now = at(0, 12, 0)
        val settings = ReminderSettings(
            enabled = true,
            mode = ReminderMode.INTERVAL,
            quietHoursStart = 12 * 60,
            quietHoursEnd = 12 * 60,
        )

        assertEquals(now + 5_000L, ReminderSchedule.nextReminder(settings, now, zone))
    }

    @Test
    fun `temporary pause schedules its own resume alarm`() {
        val now = at(0, 12, 0)
        val resumeAt = now + 60 * 60 * 1000L
        val settings = ReminderSettings(
            enabled = true,
            mode = ReminderMode.INTERVAL,
            pausedUntilEpochMs = resumeAt,
        )

        assertEquals(resumeAt + 5_000L, ReminderSchedule.nextReminder(settings, now, zone))
    }

    @Test
    fun `daily cap schedules the next valid day instead of stopping forever`() {
        val now = at(0, 12, 0)
        val settings = ReminderSettings(
            enabled = true,
            mode = ReminderMode.FIXED_TIMES,
            fixedTimes = listOf(LocalTime.of(9, 0)),
            dailyMax = 1,
            todayShownCount = 1,
            todayCountEpochDay = WaDates.epochDayOf(now, zone),
        )

        assertEquals(at(1, 9, 0), ReminderSchedule.nextReminder(settings, now, zone))
    }
}
