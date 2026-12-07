package com.wadhakkir.reminder

import com.wadhakkir.feature.reminder.domain.OverlayEdge
import com.wadhakkir.feature.reminder.domain.OverlayGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayGeometryTest {
    private val w = 1080
    private val h = 2340
    private val d = 3f // 8dp margin = 24px

    @Test
    fun compactCardIsLargeButStaysOnScreen() {
        val cw = OverlayGeometry.compactWidth(w, d)
        assertEquals(w - 48, cw) // 440dp = 1320px does not fit, so screen minus margins
        assertEquals(440, OverlayGeometry.compactWidth(2000, 1f))
    }

    @Test
    fun expandedViewerUsesMostOfTheScreen() {
        val f = OverlayGeometry.frame(true, OverlayEdge.RIGHT, 100, 0, w, h, d)
        assertEquals(w - 48, f.width)
        assertEquals((h * 0.8f).toInt(), f.height)
        assertTrue(f.y + f.height!! <= h)
    }

    @Test
    fun compactFrameHasWrapHeight() {
        assertNull(OverlayGeometry.frame(false, OverlayEdge.LEFT, 100, 600, w, h, d).height)
    }

    @Test
    fun dragReleaseSnapsToTheNearerEdge() {
        assertEquals(OverlayEdge.LEFT, OverlayGeometry.snapEdge(200, w))
        assertEquals(OverlayEdge.RIGHT, OverlayGeometry.snapEdge(800, w))
        assertEquals(24, OverlayGeometry.xFor(OverlayEdge.LEFT, 600, w, d))
        assertEquals(w - 600 - 24, OverlayGeometry.xFor(OverlayEdge.RIGHT, 600, w, d))
    }

    @Test
    fun verticalPositionIsClampedOnScreen() {
        assertEquals(24, OverlayGeometry.clampY(-500, 600, h, d))
        assertEquals(h - 600 - 24, OverlayGeometry.clampY(5000, 600, h, d))
        assertEquals(700, OverlayGeometry.clampY(700, 600, h, d))
    }
}
