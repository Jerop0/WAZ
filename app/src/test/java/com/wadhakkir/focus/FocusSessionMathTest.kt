package com.wadhakkir.focus

import com.wadhakkir.feature.focus.domain.CompletionCondition
import com.wadhakkir.feature.focus.domain.FocusSession
import com.wadhakkir.feature.focus.domain.FocusSessionMath
import com.wadhakkir.feature.focus.domain.FocusSessionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Real unit tests for the Focus session math. These run on the JVM in CI (no
 * emulator needed) and prove the recovery logic — the feature the brief calls out
 * as critical: "a user starts at 7pm, leaves for 3 hours, returns at 10pm; the app
 * must restore the correct state instead of treating it as a new session."
 */
class FocusSessionMathTest {

    private val base = FocusSession(
        id = 1,
        title = "قراءة القرآن",
        purposeId = null,
        startEpochMs = 0L,
        plannedDurationMs = 25 * 60_000L, // 25 minutes
        state = FocusSessionState.ACTIVE,
        completionCondition = CompletionCondition.TIMER,
    )

    @Test
    fun progress_midSession_isHalfway() {
        val p = FocusSessionMath.progress(base, nowEpochMs = 12 * 60_000L + 30_000L)
        assertEquals(0.5f, p.fraction, 0.02f)
        assertTrue(p.remainingMs in (12 * 60_000L)..(13 * 60_000L))
        assertTrue(!p.isTimeElapsed)
    }

    @Test
    fun progress_clampsWhenClosedForHours() {
        // Returned 3 hours later. Elapsed must clamp to duration, not 3 hours.
        val p = FocusSessionMath.progress(base, nowEpochMs = 3 * 60 * 60_000L)
        assertEquals(base.plannedDurationMs, p.elapsedMs)
        assertEquals(0L, p.remainingMs)
        assertEquals(1f, p.fraction, 0.0001f)
        assertTrue(p.isTimeElapsed)
    }

    @Test
    fun timerSession_completesAfterReopenHoursLater() {
        // 7pm start, 10pm reopen -> timer condition -> COMPLETED, not a new session.
        val state = FocusSessionMath.recoverState(base, nowEpochMs = 3 * 60 * 60_000L)
        assertEquals(FocusSessionState.COMPLETED, state)
    }

    @Test
    fun manualSession_staysActivePastTimer() {
        val manual = base.copy(completionCondition = CompletionCondition.MANUAL)
        val state = FocusSessionMath.recoverState(manual, nowEpochMs = 3 * 60 * 60_000L)
        assertEquals(FocusSessionState.ACTIVE, state)
    }

    @Test
    fun scheduledSession_beforeStart_staysScheduled() {
        val future = base.copy(startEpochMs = 10 * 60_000L, state = FocusSessionState.SCHEDULED)
        val state = FocusSessionMath.recoverState(future, nowEpochMs = 0L)
        assertEquals(FocusSessionState.SCHEDULED, state)
    }

    @Test
    fun completedSession_neverRevertsOnRecovery() {
        val done = base.copy(state = FocusSessionState.COMPLETED)
        val state = FocusSessionMath.recoverState(done, nowEpochMs = 1L)
        assertEquals(FocusSessionState.COMPLETED, state)
    }

    @Test
    fun activitiesDoneCondition_completesOnlyWhenActivitiesDone() {
        val cond = base.copy(completionCondition = CompletionCondition.ACTIVITIES_DONE)
        assertEquals(
            FocusSessionState.ACTIVE,
            FocusSessionMath.recoverState(cond, nowEpochMs = 60_000L, allLinkedActivitiesDone = false),
        )
        assertEquals(
            FocusSessionState.COMPLETED,
            FocusSessionMath.recoverState(cond, nowEpochMs = 60_000L, allLinkedActivitiesDone = true),
        )
    }
}
