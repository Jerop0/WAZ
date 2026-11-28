package com.wadhakkir.feature.focus.domain

/**
 * Pure domain model + math for a focus session. NO Android dependencies, so it is
 * fully unit-testable on the JVM (see FocusSessionProgressTest). The Android
 * service/persistence layers (TASK-010/011) wrap this; they must never re-implement
 * the timing math.
 */

enum class FocusSessionState {
    SCHEDULED,   // created, start time in the future
    ACTIVE,      // running now
    PAUSED,      // user paused (where supported)
    COMPLETED,   // finished (timer elapsed or conditions met)
    ABANDONED,   // emergency exit / cancelled
}

enum class CompletionCondition {
    MANUAL,          // user taps "complete"
    TIMER,           // auto-complete when duration elapses
    ACTIVITIES_DONE, // complete when all linked activities are checked off
}

/**
 * Immutable snapshot of a session. [startEpochMs] is the planned/actual start.
 * Timing is always derived from stored timestamps, never from an in-memory ticker,
 * so a session survives process death and is recomputed correctly on reopen.
 */
data class FocusSession(
    val id: Long,
    val title: String,
    val purposeId: Long?,            // link to MY PURPOSE objective, optional
    val startEpochMs: Long,
    val plannedDurationMs: Long,
    val state: FocusSessionState,
    val completionCondition: CompletionCondition,
    val pausedAccumulatedMs: Long = 0, // total time spent paused
    val restrictedPackages: List<String> = emptyList(),
    val allowedPackages: List<String> = emptyList(),
)

data class FocusProgress(
    val elapsedMs: Long,
    val remainingMs: Long,
    val fraction: Float,       // 0f..1f
    val isTimeElapsed: Boolean,
)

object FocusSessionMath {

    /**
     * Compute progress for [session] at [nowEpochMs]. Clamps so values stay sane
     * even if the clock jumped (timezone/manual change) or the app was closed for
     * hours. Paused time is excluded from elapsed.
     */
    fun progress(session: FocusSession, nowEpochMs: Long): FocusProgress {
        val duration = session.plannedDurationMs.coerceAtLeast(0L)
        val rawElapsed = nowEpochMs - session.startEpochMs - session.pausedAccumulatedMs
        val elapsed = rawElapsed.coerceIn(0L, duration)
        val remaining = (duration - elapsed).coerceIn(0L, duration)
        val fraction = if (duration == 0L) 1f else (elapsed.toFloat() / duration.toFloat())
        return FocusProgress(
            elapsedMs = elapsed,
            remainingMs = remaining,
            fraction = fraction.coerceIn(0f, 1f),
            isTimeElapsed = rawElapsed >= duration,
        )
    }

    /**
     * Recompute the correct state when the app reopens after being closed. This is
     * the heart of session recovery: given the stored session and the real clock,
     * decide whether it is still ACTIVE, has COMPLETED while we were away, or is
     * still SCHEDULED.
     *
     * @param allLinkedActivitiesDone used only for ACTIVITIES_DONE condition.
     */
    fun recoverState(
        session: FocusSession,
        nowEpochMs: Long,
        allLinkedActivitiesDone: Boolean = false,
    ): FocusSessionState {
        // Terminal states never change.
        if (session.state == FocusSessionState.COMPLETED ||
            session.state == FocusSessionState.ABANDONED
        ) {
            return session.state
        }
        if (nowEpochMs < session.startEpochMs) return FocusSessionState.SCHEDULED

        val timeElapsed = progress(session, nowEpochMs).isTimeElapsed
        return when (session.completionCondition) {
            CompletionCondition.TIMER ->
                if (timeElapsed) FocusSessionState.COMPLETED else FocusSessionState.ACTIVE
            CompletionCondition.ACTIVITIES_DONE ->
                if (allLinkedActivitiesDone) FocusSessionState.COMPLETED else FocusSessionState.ACTIVE
            CompletionCondition.MANUAL ->
                // Manual sessions stay ACTIVE even past the timer; user must confirm.
                if (session.state == FocusSessionState.PAUSED) FocusSessionState.PAUSED
                else FocusSessionState.ACTIVE
        }
    }
}
