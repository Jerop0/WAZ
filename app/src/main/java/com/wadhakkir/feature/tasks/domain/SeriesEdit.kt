package com.wadhakkir.feature.tasks.domain

import com.wadhakkir.feature.tasks.data.Recurrence
import com.wadhakkir.feature.tasks.data.TaskEntity

/** What an edit of a recurring task applies to. */
enum class EditScope { THIS, THIS_AND_FOLLOWING, ALL }

/** The concrete database change for one edit. Applied atomically by the repository. */
sealed interface SeriesEditPlan {
    /** Update the row in place (one-time task, or "entire series"). */
    data class Update(val updated: TaskEntity) : SeriesEditPlan

    /** Skip [skipDay] on the series and insert [detached], a one-time copy holding the edit. */
    data class Detach(val seriesId: Long, val skipDay: Long, val detached: TaskEntity) : SeriesEditPlan

    /** End the series on [originalUntil], insert [newSeries], and move per-day records from [fromDay] on. */
    data class Split(val seriesId: Long, val originalUntil: Long, val newSeries: TaskEntity, val fromDay: Long) : SeriesEditPlan
}

/**
 * Pure planner for editing tasks, recurring or not (JVM-tested). [edited] carries the
 * already-validated form values; its date is the date shown in the form, which for a
 * recurring task opened from a day is that occurrence's day.
 */
object SeriesEdit {

    fun plan(
        original: TaskEntity,
        edited: TaskEntity,
        occurrenceDay: Long?,
        scope: EditScope,
        occurrenceDone: Boolean,
        nowMs: Long,
    ): SeriesEditPlan {
        val isSeries = original.recurrence != Recurrence.NONE
        if (!isSeries || occurrenceDay == null || scope == EditScope.ALL) {
            return SeriesEditPlan.Update(updateAll(original, edited, occurrenceDay, nowMs))
        }
        return when (scope) {
            EditScope.THIS -> SeriesEditPlan.Detach(
                seriesId = original.id,
                skipDay = occurrenceDay,
                detached = edited.copy(
                    id = 0,
                    dateEpochDay = edited.dateEpochDay ?: occurrenceDay,
                    recurrence = Recurrence.NONE, recurrenceDays = 0, untilEpochDay = null,
                    isCompleted = occurrenceDone, completedAtMs = if (occurrenceDone) nowMs else null,
                    isArchived = false, seriesParentId = original.id,
                    createdAtMs = nowMs, updatedAtMs = nowMs,
                ),
            )
            EditScope.THIS_AND_FOLLOWING -> {
                val start = original.dateEpochDay
                if (start == null || occurrenceDay <= start) {
                    SeriesEditPlan.Update(updateAll(original, edited, occurrenceDay, nowMs))
                } else {
                    SeriesEditPlan.Split(
                        seriesId = original.id,
                        originalUntil = occurrenceDay - 1,
                        newSeries = edited.copy(
                            id = 0,
                            dateEpochDay = edited.dateEpochDay ?: occurrenceDay,
                            untilEpochDay = original.untilEpochDay,
                            isCompleted = false, completedAtMs = null, isArchived = false,
                            seriesParentId = original.id,
                            createdAtMs = nowMs, updatedAtMs = nowMs,
                        ),
                        fromDay = occurrenceDay,
                    )
                }
            }
            EditScope.ALL -> error("handled above")
        }
    }

    /**
     * "Entire series": keep identity, completion, archive state and series end. If the form
     * date (an occurrence's day) was moved, the series start shifts by the same number of days.
     */
    private fun updateAll(original: TaskEntity, edited: TaskEntity, occurrenceDay: Long?, nowMs: Long): TaskEntity {
        val isSeries = original.recurrence != Recurrence.NONE
        val newStart = if (isSeries && occurrenceDay != null && original.dateEpochDay != null && edited.dateEpochDay != null) {
            original.dateEpochDay + (edited.dateEpochDay - occurrenceDay)
        } else edited.dateEpochDay
        return original.copy(
            title = edited.title, notes = edited.notes, category = edited.category, purposeId = edited.purposeId,
            priority = edited.priority, dateEpochDay = newStart, startMinute = edited.startMinute,
            endMinute = edited.endMinute, allDay = edited.allDay, recurrence = edited.recurrence,
            recurrenceDays = edited.recurrenceDays,
            untilEpochDay = if (edited.recurrence == Recurrence.NONE) null else original.untilEpochDay,
            updatedAtMs = nowMs,
        )
    }
}
