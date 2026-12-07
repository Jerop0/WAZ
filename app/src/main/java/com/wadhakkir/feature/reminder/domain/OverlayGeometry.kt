package com.wadhakkir.feature.reminder.domain

/** Screen edge the floating viewer is docked to. */
enum class OverlayEdge { LEFT, RIGHT }

data class OverlayFrame(val width: Int, val height: Int?, val x: Int, val y: Int)

/**
 * Pure layout rules for the floating reminder (pixels in, pixels out) so they are JVM-testable.
 *
 * - Compact card: large and readable (up to 440dp wide, never closer than the margin to an edge).
 * - Expanded viewer: almost full width and up to 80% of the screen height.
 * - After a drag the card snaps to the nearer horizontal edge; the vertical position is clamped on
 *   screen. x is always measured from the LEFT of the screen (gravity TOP|LEFT).
 */
object OverlayGeometry {

    fun compactWidth(screenW: Int, density: Float): Int =
        minOf((440 * density).toInt(), screenW - (2 * MARGIN_DP * density).toInt()).coerceAtLeast(1)

    fun expandedWidth(screenW: Int, density: Float): Int =
        (screenW - (2 * MARGIN_DP * density).toInt()).coerceAtLeast(1)

    fun expandedHeight(screenH: Int): Int = (screenH * 0.8f).toInt().coerceAtLeast(1)

    fun snapEdge(cardCenterX: Int, screenW: Int): OverlayEdge =
        if (cardCenterX < screenW / 2) OverlayEdge.LEFT else OverlayEdge.RIGHT

    fun xFor(edge: OverlayEdge, cardW: Int, screenW: Int, density: Float): Int {
        val margin = (MARGIN_DP * density).toInt()
        return when (edge) {
            OverlayEdge.LEFT -> margin
            OverlayEdge.RIGHT -> (screenW - cardW - margin).coerceAtLeast(0)
        }
    }

    fun clampY(y: Int, cardH: Int, screenH: Int, density: Float): Int {
        val margin = (MARGIN_DP * density).toInt()
        val max = (screenH - cardH - margin).coerceAtLeast(margin)
        return y.coerceIn(margin, max)
    }

    fun frame(
        expanded: Boolean,
        edge: OverlayEdge,
        y: Int,
        measuredHeight: Int,
        screenW: Int,
        screenH: Int,
        density: Float,
    ): OverlayFrame {
        val w = if (expanded) expandedWidth(screenW, density) else compactWidth(screenW, density)
        val h = if (expanded) expandedHeight(screenH) else null
        val effectiveH = h ?: measuredHeight
        return OverlayFrame(w, h, xFor(edge, w, screenW, density), clampY(y, effectiveH, screenH, density))
    }

    const val MARGIN_DP = 8
}
