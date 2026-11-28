package com.wadhakkir.tasks

import com.wadhakkir.feature.tasks.data.Recurrence
import com.wadhakkir.feature.tasks.data.TaskEntity
import com.wadhakkir.feature.tasks.domain.EditScope
import com.wadhakkir.feature.tasks.domain.SeriesEdit
import com.wadhakkir.feature.tasks.domain.SeriesEditPlan
import com.wadhakkir.feature.tasks.domain.TaskSchedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SeriesEditTest {
    private val start = 1000L
    private val series = TaskEntity(
        id = 5, title = "ward", dateEpochDay = start, startMinute = 480, endMinute = 510,
        recurrence = Recurrence.DAILY, createdAtMs = 1, updatedAtMs = 1,
    )
    private fun edited(day: Long?, title: String = "ward 2", start: Int = 600) =
        series.copy(id = 0, title = title, dateEpochDay = day, startMinute = start, endMinute = start + 30)

    @Test
    fun all_updatesInPlace_keepingIdentity() {
        val plan = SeriesEdit.plan(series, edited(day = start + 3), occurrenceDay = start + 3, scope = EditScope.ALL, occurrenceDone = false, nowMs = 9)
        val u = (plan as SeriesEditPlan.Update).updated
        assertEquals(5L, u.id); assertEquals("ward 2", u.title); assertEquals(600, u.startMinute)
        assertEquals(start, u.dateEpochDay) // date not moved -> start unchanged
        assertEquals(1L, u.createdAtMs)
    }

    @Test
    fun all_movingTheOccurrenceDay_shiftsTheSeriesStart() {
        val plan = SeriesEdit.plan(series, edited(day = start + 5), occurrenceDay = start + 3, scope = EditScope.ALL, occurrenceDone = false, nowMs = 9)
        assertEquals(start + 2, (plan as SeriesEditPlan.Update).updated.dateEpochDay)
    }

    @Test
    fun this_detachesAOneTimeCopy_andSkipsTheDay() {
        val plan = SeriesEdit.plan(series, edited(day = start + 3), occurrenceDay = start + 3, scope = EditScope.THIS, occurrenceDone = true, nowMs = 9)
        plan as SeriesEditPlan.Detach
        assertEquals(5L, plan.seriesId); assertEquals(start + 3, plan.skipDay)
        assertEquals(Recurrence.NONE, plan.detached.recurrence)
        assertEquals(start + 3, plan.detached.dateEpochDay)
        assertEquals(5L, plan.detached.seriesParentId)
        assertTrue(plan.detached.isCompleted) // the occurrence was done -> the copy stays done
        assertEquals(0L, plan.detached.id)
    }

    @Test
    fun this_noDuplicateOccurrenceOnThatDay() {
        val day = start + 3
        val plan = SeriesEdit.plan(series, edited(day = day), occurrenceDay = day, scope = EditScope.THIS, occurrenceDone = false, nowMs = 9) as SeriesEditPlan.Detach
        val detached = plan.detached.copy(id = 6)
        val agenda = TaskSchedule.dayAgenda(listOf(series, detached), day, emptyMap(), mapOf(5L to setOf(day)))
        assertEquals(listOf(6L), agenda.map { it.task.id }) // only the edited copy
        assertEquals(listOf(5L), TaskSchedule.dayAgenda(listOf(series, detached), day + 1, emptyMap(), mapOf(5L to setOf(day))).map { it.task.id })
    }

    @Test
    fun thisAndFollowing_splitsAtTheOccurrence() {
        val plan = SeriesEdit.plan(series, edited(day = start + 4), occurrenceDay = start + 4, scope = EditScope.THIS_AND_FOLLOWING, occurrenceDone = false, nowMs = 9)
        plan as SeriesEditPlan.Split
        assertEquals(start + 3, plan.originalUntil)
        assertEquals(start + 4, plan.newSeries.dateEpochDay)
        assertEquals(start + 4, plan.fromDay)
        assertEquals(Recurrence.DAILY, plan.newSeries.recurrence)
        assertEquals(5L, plan.newSeries.seriesParentId)
        // After applying: old series stops, new one continues — exactly one per day.
        val old = series.copy(untilEpochDay = plan.originalUntil)
        val neu = plan.newSeries.copy(id = 7)
        for (d in start..start + 10) {
            assertEquals(1, TaskSchedule.dayAgenda(listOf(old, neu), d, emptyMap()).size)
        }
    }

    @Test
    fun thisAndFollowing_onFirstOccurrence_isTheWholeSeries() {
        val plan = SeriesEdit.plan(series, edited(day = start), occurrenceDay = start, scope = EditScope.THIS_AND_FOLLOWING, occurrenceDone = false, nowMs = 9)
        assertEquals(5L, (plan as SeriesEditPlan.Update).updated.id)
    }

    @Test
    fun oneTimeTask_alwaysUpdatesInPlace() {
        val one = series.copy(recurrence = Recurrence.NONE)
        val plan = SeriesEdit.plan(one, edited(day = start + 1).copy(recurrence = Recurrence.NONE), occurrenceDay = start, scope = EditScope.THIS, occurrenceDone = false, nowMs = 9)
        assertEquals(start + 1, (plan as SeriesEditPlan.Update).updated.dateEpochDay)
    }

    @Test
    fun seriesEnd_andSkips_areRespected() {
        val ended = series.copy(untilEpochDay = start + 2)
        assertTrue(TaskSchedule.occursOn(ended, start + 2))
        assertFalse(TaskSchedule.occursOn(ended, start + 3))
        assertFalse(TaskSchedule.occursOn(series, start + 1, skippedDays = setOf(start + 1)))
        assertTrue(TaskSchedule.occursOn(series, start + 1, skippedDays = setOf(start + 2)))
    }

    @Test
    fun all_toOneTime_clearsSeriesEnd() {
        val ended = series.copy(untilEpochDay = start + 9)
        val plan = SeriesEdit.plan(ended, edited(day = start).copy(recurrence = Recurrence.NONE), occurrenceDay = start, scope = EditScope.ALL, occurrenceDone = false, nowMs = 9)
        assertNull((plan as SeriesEditPlan.Update).updated.untilEpochDay)
    }
}
