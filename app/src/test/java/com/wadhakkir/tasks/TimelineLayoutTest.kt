package com.wadhakkir.tasks

import com.wadhakkir.feature.tasks.data.TaskEntity
import com.wadhakkir.feature.tasks.domain.TaskOccurrence
import com.wadhakkir.feature.tasks.domain.TimelineLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TimelineLayoutTest {
    private fun occ(id: Long, start: Int?, end: Int?, allDay: Boolean = false) = TaskOccurrence(
        TaskEntity(id = id, title = "t$id", dateEpochDay = 1, startMinute = start, endMinute = end, allDay = allDay, createdAtMs = id, updatedAtMs = id),
        epochDay = 1, done = false,
    )

    @Test
    fun blocksSitAtTheirRealTimes() {
        val b = TimelineLayout.layout(listOf(occ(1, 480, 510))).single()
        assertEquals(480, b.startMinute); assertEquals(510, b.endMinute)
        assertEquals(0, b.column); assertEquals(1, b.columnCount); assertTrue(b.hasEnd)
    }

    @Test
    fun untimedAndAllDay_areNotOnTheTimeline() {
        assertTrue(TimelineLayout.layout(listOf(occ(1, null, null), occ(2, 480, 540, allDay = true))).isEmpty())
    }

    @Test
    fun noEnd_getsVisualDefault_butIsFlagged() {
        val b = TimelineLayout.layout(listOf(occ(1, 600, null))).single()
        assertEquals(600 + TimelineLayout.NO_END_VISUAL_MINUTES, b.endMinute)
        assertFalse(b.hasEnd)
    }

    @Test
    fun overlapping_goSideBySide_nonOverlapping_takeFullWidth() {
        val blocks = TimelineLayout.layout(listOf(occ(1, 480, 540), occ(2, 500, 560), occ(3, 600, 630))).associateBy { it.occurrence.task.id }
        assertEquals(2, blocks.getValue(1).columnCount)
        assertEquals(2, blocks.getValue(2).columnCount)
        assertTrue(blocks.getValue(1).column != blocks.getValue(2).column)
        assertEquals(1, blocks.getValue(3).columnCount) // separate cluster
    }

    @Test
    fun touchingEdges_doNotOverlap() {
        val blocks = TimelineLayout.layout(listOf(occ(1, 480, 540), occ(2, 540, 600)))
        assertTrue(blocks.all { it.columnCount == 1 })
    }

    @Test
    fun freedColumnIsReused_withinACluster() {
        // 1: 8:00-10:00 (long); 2: 8:00-8:30; 3: 8:30-9:00 reuses column of 2.
        val blocks = TimelineLayout.layout(listOf(occ(1, 480, 600), occ(2, 480, 510), occ(3, 510, 540))).associateBy { it.occurrence.task.id }
        assertEquals(2, blocks.getValue(1).columnCount)
        assertEquals(blocks.getValue(2).column, blocks.getValue(3).column)
    }

    @Test
    fun snapToSlot() {
        assertEquals(480, TimelineLayout.snapToSlot(489))
        assertEquals(510, TimelineLayout.snapToSlot(511))
        assertEquals(1410, TimelineLayout.snapToSlot(5000))
    }
}
