package com.wadhakkir.feature.prayer.domain

/** The whole Adhan starts soft and reaches its volume after eight seconds, so it never startles anyone. */
object SoftStart {
    const val STEPS = 40
    const val STEP_MS = 200L
    private const val FIRST = 0.08f

    /** The part of the chosen volume at step [n]: rising all the way, slowly at first. */
    fun level(n: Int): Float {
        val x = (n.toFloat() / STEPS).coerceIn(0f, 1f)
        return FIRST + (1f - FIRST) * x * x
    }
}
