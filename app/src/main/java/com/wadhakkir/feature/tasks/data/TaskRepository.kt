package com.wadhakkir.feature.tasks.data

import com.wadhakkir.feature.purpose.data.GoalPriority
import com.wadhakkir.feature.tasks.domain.EditScope
import com.wadhakkir.feature.tasks.domain.SeriesEdit
import com.wadhakkir.feature.tasks.domain.SeriesEditPlan
import com.wadhakkir.feature.tasks.domain.TaskProblem
import com.wadhakkir.feature.tasks.domain.TaskSchedule
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** What the task editor submits. [id] = 0 means "create". */
data class TaskInput(
    val id: Long = 0,
    val title: String,
    val notes: String? = null,
    val category: TaskCategory = TaskCategory.PERSONAL,
    val purposeId: Long? = null,
    val priority: GoalPriority = GoalPriority.NORMAL,
    val dateEpochDay: Long? = null,
    val startMinute: Int? = null,
    val endMinute: Int? = null,
    val allDay: Boolean = false,
    val recurrence: Recurrence = Recurrence.NONE,
    val recurrenceDays: Int = 0,
)

/**
 * Single entry point for tasks. Validation runs here too, so no screen can persist an
 * invalid task. Saves are idempotent (update-by-id); nothing is hard-deleted.
 */
class TaskRepository(
    private val dao: TaskDao,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    class TaskValidationException(val problems: List<TaskProblem>) : IllegalArgumentException("invalid task: $problems")
    class TaskNotFoundException : IllegalStateException("Task not found")

    fun observeActive(): Flow<List<TaskEntity>> = dao.observeActive()
    fun observeArchived(): Flow<List<TaskEntity>> = dao.observeArchived()
    fun observeById(id: Long): Flow<TaskEntity?> = dao.observeById(id)
    fun observeForPurpose(purposeId: Long): Flow<List<TaskEntity>> = dao.observeForPurpose(purposeId)

    /** taskId → set of epoch days on which that recurring task was completed. */
    fun observeCompletedDays(): Flow<Map<Long, Set<Long>>> = dao.observeCompletions().map { rows ->
        rows.groupBy({ it.taskId }, { it.epochDay }).mapValues { it.value.toSet() }
    }

    suspend fun getById(id: Long): TaskEntity? = dao.getById(id)

    /** taskId → set of skipped epoch days for recurring tasks. */
    fun observeSkippedDays(): Flow<Map<Long, Set<Long>>> = dao.observeSkips().map { rows ->
        rows.groupBy({ it.taskId }, { it.epochDay }).mapValues { it.value.toSet() }
    }

    /** Normalize, validate and upsert (a whole-series edit for recurring tasks). Returns the id. */
    suspend fun save(input: TaskInput): Long = saveEdit(input, occurrenceDay = null, scope = EditScope.ALL, occurrenceDone = false)

    /**
     * Save from the editor. For a recurring task opened on [occurrenceDay], [scope] decides
     * whether the edit applies to that occurrence only, to it and the following ones, or to
     * the entire series (see SeriesEdit). Returns the id of the task now holding the edit.
     */
    suspend fun saveEdit(input: TaskInput, occurrenceDay: Long?, scope: EditScope, occurrenceDone: Boolean): Long {
        val allDay = input.allDay
        val start = if (allDay) null else input.startMinute
        val end = if (allDay) null else input.endMinute
        val days = if (input.recurrence == Recurrence.WEEKLY) input.recurrenceDays and 0b1111111 else 0
        val problems = TaskSchedule.validate(input.title, input.dateEpochDay, start, end, allDay, input.recurrence, days)
        if (problems.isNotEmpty()) throw TaskValidationException(problems)

        val now = clock()
        val edited = TaskEntity(
            title = input.title.trim(), notes = input.notes?.trim()?.takeIf { it.isNotEmpty() },
            category = input.category, purposeId = input.purposeId, priority = input.priority,
            dateEpochDay = input.dateEpochDay, startMinute = start, endMinute = end, allDay = allDay,
            recurrence = input.recurrence, recurrenceDays = days,
            createdAtMs = now, updatedAtMs = now,
        )
        if (input.id == 0L) return dao.insert(edited)

        val original = dao.getById(input.id) ?: throw TaskNotFoundException()
        return when (val plan = SeriesEdit.plan(original, edited, occurrenceDay, scope, occurrenceDone, now)) {
            is SeriesEditPlan.Update -> { dao.update(plan.updated); plan.updated.id }
            is SeriesEditPlan.Detach -> dao.applyDetach(plan.seriesId, plan.skipDay, plan.detached)
            is SeriesEditPlan.Split -> dao.applySplit(plan.seriesId, plan.originalUntil, plan.newSeries, plan.fromDay, now)
        }
    }

    /** Skip one occurrence of a recurring task (reversible with [restoreOccurrence]). */
    suspend fun skipOccurrence(taskId: Long, epochDay: Long) {
        val t = dao.getById(taskId) ?: throw TaskNotFoundException()
        require(t.recurrence != Recurrence.NONE) { "only recurring tasks have occurrences to skip" }
        dao.skipOccurrence(taskId, epochDay)
    }

    suspend fun restoreOccurrence(taskId: Long, epochDay: Long) = dao.deleteSkip(taskId, epochDay)

    /**
     * Mark done / not done. One-time tasks use their own flag; a recurring task completes
     * only the given [epochDay] occurrence.
     */
    suspend fun setDone(taskId: Long, epochDay: Long?, done: Boolean) {
        val task = dao.getById(taskId) ?: throw TaskNotFoundException()
        val now = clock()
        if (task.recurrence == Recurrence.NONE) {
            dao.setCompleted(taskId, done, if (done) now else null, now)
        } else {
            val day = requireNotNull(epochDay) { "a recurring task completes per day" }
            if (done) dao.insertCompletion(TaskCompletionEntity(taskId, day, now)) else dao.deleteCompletion(taskId, day)
        }
    }

    /** Move to another day and/or start time, keeping the duration. null day = unschedule. */
    suspend fun reschedule(taskId: Long, newDay: Long?, newStartMinute: Int?) {
        val t = dao.getById(taskId) ?: throw TaskNotFoundException()
        val duration = TaskSchedule.durationMinutes(t.startMinute, t.endMinute)
        val start = if (newDay == null) null else newStartMinute
        val end = when {
            start == null -> null
            duration != null -> TaskSchedule.endForDuration(start, duration)
            else -> null
        }
        save(
            TaskInput(
                id = t.id, title = t.title, notes = t.notes, category = t.category, purposeId = t.purposeId,
                priority = t.priority, dateEpochDay = newDay, startMinute = start, endMinute = end,
                allDay = t.allDay && start == null, recurrence = if (newDay == null) Recurrence.NONE else t.recurrence,
                recurrenceDays = t.recurrenceDays,
            ),
        )
    }

    suspend fun archive(taskId: Long) = dao.setArchived(taskId, true, clock())
    suspend fun restore(taskId: Long) = dao.setArchived(taskId, false, clock())
}
