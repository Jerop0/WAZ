package com.wadhakkir.feature.focus.data

import com.wadhakkir.feature.focus.domain.CompletionCondition
import com.wadhakkir.feature.focus.domain.FocusSessionMath
import com.wadhakkir.feature.focus.domain.FocusSessionState
import kotlinx.coroutines.flow.Flow

/**
 * Focus sessions. One live session at a time. All timing decisions go through
 * [FocusSessionMath] so behavior matches the unit-tested domain (including recovery
 * after the app was closed for hours).
 *
 * The optional [serviceController] is a platform hook: when non-null, starting a session
 * also starts the Focus foreground service (persistent notification + OS-guaranteed
 * lifetime), and finishing a session stops it. Pure JVM tests pass null to keep the
 * repository Android-free.
 */
class FocusRepository(
    private val dao: FocusDao,
    private val clock: () -> Long = System::currentTimeMillis,
    private val serviceController: FocusServiceController? = null,
) {
    fun observeCurrent(): Flow<FocusSessionEntity?> = dao.observeCurrent()
    fun observeHistory(): Flow<List<FocusSessionEntity>> = dao.observeHistory()
    fun observeCompletedCount(): Flow<Int> = dao.observeCompletedCount()

    /** The id of the live session, or null if none; used by the notification action receiver. */
    suspend fun currentIdOnce(): Long? = dao.getCurrent()?.id

    /** Start a session. Any currently live session is abandoned first (only one at a time). */
    suspend fun start(title: String, durationMinutes: Int, purposeId: Long?, taskId: Long?): Long {
        val now = clock()
        dao.getCurrent()?.let { live -> dao.update(live.copy(state = FocusSessionState.ABANDONED.name, endedAtMs = now)) }
        val id = dao.insert(
            FocusSessionEntity(
                title = title.trim().ifEmpty { "جلسة تركيز" },
                purposeId = purposeId, taskId = taskId,
                startEpochMs = now, plannedDurationMs = durationMinutes.coerceAtLeast(1) * 60_000L,
                state = FocusSessionState.ACTIVE.name, completionCondition = CompletionCondition.TIMER.name,
                createdAtMs = now,
            ),
        )
        serviceController?.onSessionStarted()
        return id
    }

    suspend fun pause(id: Long) {
        val s = dao.getById(id) ?: return
        if (s.state == FocusSessionState.ACTIVE.name) {
            dao.update(s.copy(state = FocusSessionState.PAUSED.name, pauseStartedMs = clock()))
        }
    }

    suspend fun resume(id: Long) {
        val s = dao.getById(id) ?: return
        if (s.state == FocusSessionState.PAUSED.name) {
            val extra = s.pauseStartedMs?.let { (clock() - it).coerceAtLeast(0) } ?: 0
            dao.update(s.copy(state = FocusSessionState.ACTIVE.name, pausedAccumulatedMs = s.pausedAccumulatedMs + extra, pauseStartedMs = null))
        }
    }

    suspend fun complete(id: Long) = finish(id, FocusSessionState.COMPLETED)
    suspend fun abandon(id: Long) = finish(id, FocusSessionState.ABANDONED)

    private suspend fun finish(id: Long, state: FocusSessionState) {
        val s = dao.getById(id) ?: return
        if (s.state == FocusSessionState.ACTIVE.name || s.state == FocusSessionState.PAUSED.name) {
            val extra = s.pauseStartedMs?.let { (clock() - it).coerceAtLeast(0) } ?: 0
            dao.update(s.copy(state = state.name, pausedAccumulatedMs = s.pausedAccumulatedMs + extra, pauseStartedMs = null, endedAtMs = clock()))
            serviceController?.onSessionEnded()
        }
    }

    /**
     * Recompute the live session's state on app start. A TIMER session whose time elapsed
     * while the app was away becomes COMPLETED instead of a phantom running session.
     */
    suspend fun recoverOnLaunch() {
        val s = dao.getCurrent() ?: return
        if (s.state != FocusSessionState.ACTIVE.name) return // don't auto-complete a paused session
        val recovered = FocusSessionMath.recoverState(s.toDomain(), clock())
        if (recovered == FocusSessionState.COMPLETED) {
            dao.update(s.copy(state = FocusSessionState.COMPLETED.name, endedAtMs = clock()))
        }
    }
}
