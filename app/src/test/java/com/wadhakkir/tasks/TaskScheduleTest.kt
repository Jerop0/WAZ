package com.wadhakkir.tasks

import com.wadhakkir.feature.tasks.data.Recurrence
import com.wadhakkir.feature.tasks.data.TaskEntity
import com.wadhakkir.feature.tasks.domain.TaskProblem
import com.wadhakkir.feature.tasks.domain.TaskSchedule
import com.wadhakkir.feature.tasks.domain.Weekdays
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class TaskScheduleTest {

    private val monday = LocalDate.of(2026, 11, 30).toEpochDay() // a Monday

    private fun task(
        id: Long, day: Long? = monday, start: Int? = null, end: Int? = null, allDay: Boolean = false,
        rec: Recurrence = Recurrence.NONE, days: Int = 0, done: Boolean = false, archived: Boolean = false,
    ) = TaskEntity(
        id = id, title = "t$id", dateEpochDay = day, startMinute = start, endMinute = end, allDay = allDay,
        recurrence = rec, recurrenceDays = days, isCompleted = done, isArchived = archived,
        createdAtMs = id, updatedAtMs = id,
    )

    private fun v(
        title: String = "x", day: Long? = monday, start: Int? = null, end: Int? = null,
        allDay: Boolean = false, rec: Recurrence = Recurrence.NONE, days: Int = 0,
    ) = TaskSchedule.validate(title, day, start, end, allDay, rec, days)

    @Test fun validTimedTask_hasNoProblems() = assertTrue(v(start = 480, end = 510).isEmpty())
    @Test fun unscheduledTask_isValid() = assertTrue(v(day = null).isEmpty())
    @Test fun blankTitle() = assertTrue(TaskProblem.BLANK_TITLE in v(title = "  "))
    @Test fun endBeforeStart_rejected() = assertTrue(TaskProblem.END_NOT_AFTER_START in v(start = 600, end = 540))
    @Test fun endEqualsStart_rejected() = assertTrue(TaskProblem.END_NOT_AFTER_START in v(start = 600, end = 600))
    @Test fun endWithoutStart_rejected() = assertTrue(TaskProblem.END_WITHOUT_START in v(end = 600))
    @Test fun timeWithoutDate_rejected() = assertTrue(TaskProblem.TIME_WITHOUT_DATE in v(day = null, start = 480))
    @Test fun recurringNeedsDate() = assertTrue(TaskProblem.RECURRING_WITHOUT_DATE in v(day = null, rec = Recurrence.DAILY))
    @Test fun weeklyNeedsDays() = assertTrue(TaskProblem.WEEKLY_WITHOUT_DAYS in v(rec = Recurrence.WEEKLY, days = 0))
    @Test fun allDay_ignoresTimes() = assertTrue(v(allDay = true, start = 600, end = 540).isEmpty())
    @Test fun outOfRange() = assertTrue(TaskProblem.TIME_OUT_OF_RANGE in v(start = 1440, end = 1441))

    @Test
    fun duration_andEndForDuration() {
        assertEquals(30, TaskSchedule.durationMinutes(480, 510))
        assertEquals(null, TaskSchedule.durationMinutes(510, 480))
        assertEquals(1440, TaskSchedule.endForDuration(1400, 90)) // capped at midnight
    }

    @Test
    fun occursOn_oneTime_daily_weekly() {
        assertTrue(TaskSchedule.occursOn(task(1), monday))
        assertFalse(TaskSchedule.occursOn(task(1), monday + 1))
        assertTrue(TaskSchedule.occursOn(task(2, rec = Recurrence.DAILY), monday + 10))
        assertFalse(TaskSchedule.occursOn(task(2, rec = Recurrence.DAILY), monday - 1)) // not before start
        val monWed = Weekdays.of(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY)
        assertTrue(TaskSchedule.occursOn(task(3, rec = Recurrence.WEEKLY, days = monWed), monday + 2)) // Wed
        assertFalse(TaskSchedule.occursOn(task(3, rec = Recurrence.WEEKLY, days = monWed), monday + 1)) // Tue
        assertFalse(TaskSchedule.occursOn(task(4, day = null), monday)) // unscheduled
        assertFalse(TaskSchedule.occursOn(task(5, archived = true), monday))
    }

    @Test
    fun recurringCompletion_isPerDay() {
        val daily = task(7, rec = Recurrence.DAILY)
        val completions = mapOf(7L to setOf(monday))
        assertTrue(TaskSchedule.isDone(daily, monday, completions))
        assertFalse(TaskSchedule.isDone(daily, monday + 1, completions))
    }

    @Test
    fun dayAgenda_ordersTimedThenWholeDay() {
        val late = task(1, start = 900, end = 960)
        val early = task(2, start = 480, end = 500)
        val whole = task(3)
        val agenda = TaskSchedule.dayAgenda(listOf(whole, late, early), monday, emptyMap()).map { it.task.id }
        assertEquals(listOf(2L, 1L, 3L), agenda)
    }

    @Test
    fun conflicts_detectOverlapOnly() {
        val a = task(1, start = 480, end = 540)
        val b = task(2, start = 530, end = 560) // overlaps a
        val c = task(3, start = 540, end = 600) // touches a's end: no overlap with a, overlaps b
        val d = task(4, start = 700, end = 720)
        val agenda = TaskSchedule.dayAgenda(listOf(a, b, c, d), monday, emptyMap())
        assertEquals(setOf(1L, 2L, 3L), TaskSchedule.conflicts(agenda))
    }

    @Test
    fun weekOf_startsOnChosenFirstDay() {
        val wed = monday + 2
        val satWeek = TaskSchedule.weekOf(wed, DayOfWeek.SATURDAY)
        assertEquals(DayOfWeek.SATURDAY, LocalDate.ofEpochDay(satWeek.first()).dayOfWeek)
        assertTrue(wed in satWeek)
        assertEquals(7, satWeek.size)
        assertEquals(monday, TaskSchedule.weekOf(wed, DayOfWeek.MONDAY).first())
        assertEquals(DayOfWeek.SATURDAY, LocalDate.ofEpochDay(TaskSchedule.weekOf(monday - 2, DayOfWeek.SATURDAY).first()).dayOfWeek)
        assertEquals(monday - 2, TaskSchedule.weekOf(monday - 2, DayOfWeek.SATURDAY).first()) // Saturday is its own start
    }

    @Test
    fun weekdayOrderAndToggle() {
        assertEquals(DayOfWeek.FRIDAY, Weekdays.ordered(DayOfWeek.SATURDAY).last())
        val m = Weekdays.toggle(0, DayOfWeek.FRIDAY)
        assertTrue(Weekdays.contains(m, DayOfWeek.FRIDAY))
        assertFalse(Weekdays.contains(Weekdays.toggle(m, DayOfWeek.FRIDAY), DayOfWeek.FRIDAY))
    }

    @Test
    fun formatting_isStableAndSane() {
        assertTrue(TaskSchedule.formatTime(20 * 60 + 30, use24h = false).endsWith("م"))
        assertTrue(TaskSchedule.formatTime(8 * 60, use24h = false).endsWith("ص"))
        assertEquals("ساعة", TaskSchedule.formatDuration(60))
        assertEquals("ساعتان", TaskSchedule.formatDuration(120))
        assertTrue(TaskSchedule.formatDuration(90).startsWith("ساعة و"))
        assertEquals("دقيقتان", TaskSchedule.formatDuration(2))
    }
}
