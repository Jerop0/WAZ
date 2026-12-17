package com.wadhakkir.reminder

import com.wadhakkir.feature.reminder.domain.ReminderMode
import com.wadhakkir.feature.reminder.domain.ReminderSchedule
import com.wadhakkir.feature.reminder.domain.ReminderSettings
import com.wadhakkir.feature.reminder.domain.ResendPolicy
import com.wadhakkir.feature.reminder.domain.SlotKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** The general reminder: one kind per alarm, fixed slots not crowded, the cap and the one-post-a-day rule. */
class ReminderSlotTest {
    private val zone: ZoneId = ZoneId.of("Africa/Cairo")
    private fun at(day: Long, h: Int, m: Int) =
        ZonedDateTime.of(LocalDate.ofEpochDay(20_000 + day), LocalTime.of(h, m), zone).toInstant().toEpochMilli()

    private val hourly = ReminderSettings(enabled = true, mode = ReminderMode.INTERVAL, intervalMinutes = 60)

    @Test
    fun theFixedSlotsCarryTheirKind() {
        val s = ReminderSettings(enabled = true)
        assertEquals(SlotKind.INTENTION, ReminderSchedule.nextSlot(s, at(0, 6, 0), zone)!!.kind)
        assertEquals(SlotKind.POST, ReminderSchedule.nextSlot(s, at(0, 8, 0), zone)!!.kind)
    }

    @Test
    fun anHourlyIntentionMinutesBeforeSevenOrNineGivesWayToTheFixedSlot() {
        // Last hourly at 5:50 -> due 6:50, ten minutes before the 7:00 intention: only 7:00 fires.
        val before7 = ReminderSchedule.nextSlot(hourly.copy(lastReminderEpochMs = at(0, 5, 50)), at(0, 6, 0), zone)!!
        assertEquals(at(0, 7, 0), before7.atMs)
        assertEquals(SlotKind.INTENTION, before7.kind)
        // Hourly would fire at 20:30; the 21:00 post comes instead.
        val before9 = ReminderSchedule.nextSlot(hourly.copy(lastReminderEpochMs = at(0, 19, 30)), at(0, 20, 0), zone)!!
        assertEquals(at(0, 21, 0) to SlotKind.POST, before9.atMs to before9.kind)
        // Far from a fixed slot the hourly intention stays.
        val midday = ReminderSchedule.nextSlot(hourly.copy(lastReminderEpochMs = at(0, 12, 0)), at(0, 12, 1), zone)!!
        assertEquals(at(0, 13, 0) to SlotKind.INTENTION, midday.atMs to midday.kind)
    }

    @Test
    fun aPostMovedByQuietHoursStaysAPost() {
        val quiet = ReminderSettings(enabled = true, fixedTimes = listOf(LocalTime.of(21, 0)), quietHoursStart = 20 * 60 + 30, quietHoursEnd = 22 * 60)
        val slot = ReminderSchedule.nextSlot(quiet, at(0, 12, 0), zone)!!
        assertEquals(at(0, 22, 0), slot.atMs)
        assertEquals(SlotKind.POST, slot.kind)
        assertFalse("the old rule would have called this an intention", ReminderSchedule.isPostSlot(slot.atMs, zone))
    }

    @Test
    fun aBlockedReminderMovesTheCadenceButDoesNotUseTheCap() {
        var s = ReminderSettings(enabled = true, mode = ReminderMode.INTERVAL, dailyMax = 2)
        s = ReminderSchedule.recordShown(s, at(0, 9, 0), zone, delivered = false)
        assertEquals(0, s.todayShownCount)
        assertEquals(at(0, 9, 0), s.lastReminderEpochMs)
        s = ReminderSchedule.recordShown(s, at(0, 10, 0), zone)
        assertEquals(1, s.todayShownCount)
        assertFalse(ReminderSchedule.isDailyCapReached(s, at(0, 10, 1), zone))
    }

    @Test
    fun theSevenOClockIntentionSurvivesEgyptsSpringForward() {
        // Egypt moves to summer time at midnight on the last Friday of April (2027-04-30).
        val thursday = ZonedDateTime.of(2027, 4, 29, 22, 0, 0, 0, zone).toInstant().toEpochMilli()
        val slot = ReminderSchedule.nextSlot(ReminderSettings(enabled = true), thursday, zone)!!
        assertEquals(ZonedDateTime.of(2027, 4, 30, 7, 0, 0, 0, zone).toInstant().toEpochMilli(), slot.atMs)
    }

    @Test
    fun onePostPerLocalDay() {
        assertTrue(ResendPolicy.deliveredOnSameDay(listOf(at(0, 9, 0)), at(0, 21, 0), zone))
        assertFalse(ResendPolicy.deliveredOnSameDay(listOf(at(-1, 21, 0)), at(0, 21, 0), zone))
        // 23:30 and 00:10 are different local days in Cairo.
        assertFalse(ResendPolicy.deliveredOnSameDay(listOf(at(0, 23, 30)), at(1, 0, 10), zone))
    }
}
