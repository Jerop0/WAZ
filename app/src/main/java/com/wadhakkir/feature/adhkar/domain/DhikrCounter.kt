package com.wadhakkir.feature.adhkar.domain

/**
 * Pure counter rules for My Wird. No Android imports.
 *
 * - Progress is clamped to 0..target.
 * - Completion is reached only when progress >= target.
 * - Daily reset is a function of the stored reset day vs today's day.
 */
object DhikrCounter {

    fun incremented(progress: Int, delta: Int, target: Int): Int =
        (progress + delta).coerceIn(0, target.coerceAtLeast(0))

    fun isComplete(progress: Int, target: Int): Boolean =
        target > 0 && progress >= target

    fun remaining(progress: Int, target: Int): Int =
        (target - progress).coerceAtLeast(0)

    /** Determine whether a stored entity should be reset for a new day. */
    fun needsReset(lastResetEpochDay: Long, todayEpochDay: Long): Boolean =
        lastResetEpochDay < todayEpochDay
}
