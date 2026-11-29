package com.wadhakkir.feature.protectedday.domain

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * Pure daily lifecycle decisions for Protected Day.
 *
 * - When does a new day start? At a configurable cutoff minute (default 04:00 = 240).
 * - Should we prompt for carry-forward? When the current epoch-day is newer than the
 *   last snapshot day and the previous snapshot has unresolved required commitments.
 * - Should protection auto-activate? When the user has enabled auto-activation and the
 *   current time is at or after the configured start minute.
 */
object ProtectedDayLifecycle {

    /** Default day-boundary minute (04:00). Before this, "today" is still yesterday. */
    const val DEFAULT_CUTOFF_MINUTE = 4 * 60

    /** Resolve the logical "today" epoch day given a wall-clock instant and zone. */
    fun logicalToday(
        nowEpochMs: Long,
        zone: ZoneId,
        cutoffMinute: Int = DEFAULT_CUTOFF_MINUTE,
    ): Long {
        val local = LocalDate.now(zone)
        val localMinute = LocalTime.now(zone).toSecondOfDay() / 60
        return if (localMinute < cutoffMinute) {
            local.minusDays(1).toEpochDay()
        } else {
            local.toEpochDay()
        }
    }

    /** The epoch day immediately before [today]. */
    fun previousDay(today: Long): Long = today - 1

    /**
     * Returns true if the user should be shown the carry-forward review for [yesterday].
     * Only when [yesterday] had an active snapshot with unresolved required commitments.
     */
    fun shouldReviewCarryForward(
        yesterdayPlan: ProtectedDayPlan?,
    ): Boolean {
        if (yesterdayPlan == null) return false
        return ProtectedDay.unresolvedForReview(yesterdayPlan).isNotEmpty()
    }

    /**
     * Decide whether protection should be auto-activated for [today]'s plan at [nowMinute].
     * Honours the plan's own [ProtectedDayPlan.startMinute]; if null, activation is immediate.
     */
    fun shouldAutoActivate(plan: ProtectedDayPlan, nowMinute: Int, autoActivateEnabled: Boolean): Boolean {
        if (!autoActivateEnabled) return false
        if (plan.active) return false
        if (ProtectedDay.isReleased(plan)) return false
        val start = plan.startMinute ?: 0
        return nowMinute >= start
    }

    /** A plan that has been auto-activated. */
    fun activate(plan: ProtectedDayPlan): ProtectedDayPlan = plan.copy(active = true)

    /**
     * Returns the minute-of-day at which the day was released, or null if not yet released.
     * This is a display value; release is purely a function of required completion.
     */
    fun releaseMinute(plan: ProtectedDayPlan, nowMinute: Int): Int? {
        return if (ProtectedDay.isReleased(plan)) {
            plan.commitments.mapNotNull { it.completedAtMinute }.maxOrNull() ?: nowMinute
        } else {
            null
        }
    }
}
