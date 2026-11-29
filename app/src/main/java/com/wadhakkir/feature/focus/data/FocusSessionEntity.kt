package com.wadhakkir.feature.focus.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.wadhakkir.feature.focus.domain.CompletionCondition
import com.wadhakkir.feature.focus.domain.FocusSession
import com.wadhakkir.feature.focus.domain.FocusSessionState

/**
 * A persisted focus session. Timing is stored (start + planned duration + accumulated
 * pause), never an in-memory ticker, so a session survives process death and is
 * recomputed on reopen via [com.wadhakkir.feature.focus.domain.FocusSessionMath].
 *
 * Enums are stored by name as plain columns (no TypeConverter needed). The optional
 * link ties the session to a target ([purposeId]) or a task ([taskId]).
 */
@Entity(tableName = "focus_session", indices = [Index("state")])
data class FocusSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val purposeId: Long? = null,
    val taskId: Long? = null,
    val startEpochMs: Long,
    val plannedDurationMs: Long,
    val pausedAccumulatedMs: Long = 0,
    /** When a pause began, to add to pausedAccumulated on resume; null while running. */
    val pauseStartedMs: Long? = null,
    val state: String,
    val completionCondition: String,
    val endedAtMs: Long? = null,
    val createdAtMs: Long,
) {
    fun toDomain(): FocusSession = FocusSession(
        id = id,
        title = title,
        purposeId = purposeId,
        startEpochMs = startEpochMs,
        plannedDurationMs = plannedDurationMs,
        state = runCatching { FocusSessionState.valueOf(state) }.getOrDefault(FocusSessionState.ACTIVE),
        completionCondition = runCatching { CompletionCondition.valueOf(completionCondition) }.getOrDefault(CompletionCondition.TIMER),
        pausedAccumulatedMs = pausedAccumulatedMs,
    )
}
