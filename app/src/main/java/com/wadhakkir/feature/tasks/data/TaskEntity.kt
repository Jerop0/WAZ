package com.wadhakkir.feature.tasks.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.wadhakkir.feature.purpose.data.GoalPriority

/** What kind of work a task is. Stored by name. */
enum class TaskCategory { WORSHIP, LEARNING, WORK, FAMILY, HEALTH, PERSONAL, OTHER }

/** How a task repeats. WEEKLY uses [TaskEntity.recurrenceDays]. */
enum class Recurrence { NONE, DAILY, WEEKLY }

/**
 * A concrete, schedulable piece of work, optionally linked to a goal/target by stable id.
 *
 * Time is stored as wall-clock values: [dateEpochDay] is a local calendar day
 * (LocalDate.toEpochDay) and [startMinute]/[endMinute] are minutes from local midnight.
 * So "08:00" stays 08:00 across DST changes. Nothing is invented: a task without a date
 * is unscheduled; a dated task without times is a whole-day item.
 */
@Entity(tableName = "task", indices = [Index("purposeId"), Index("dateEpochDay")])
data class TaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val notes: String? = null,
    val category: TaskCategory = TaskCategory.PERSONAL,
    /** Linked goal/target (any level). Archiving the goal never deletes the task. */
    val purposeId: Long? = null,
    val priority: GoalPriority = GoalPriority.NORMAL,
    /** First (or only) day; null = unscheduled. */
    val dateEpochDay: Long? = null,
    val startMinute: Int? = null,
    val endMinute: Int? = null,
    val allDay: Boolean = false,
    val recurrence: Recurrence = Recurrence.NONE,
    /** WEEKLY only: bit (dayOfWeek.value - 1) set for each repeating weekday. */
    val recurrenceDays: Int = 0,
    /** Completion for one-time tasks. Recurring tasks complete per day (TaskCompletionEntity). */
    val isCompleted: Boolean = false,
    val completedAtMs: Long? = null,
    val isArchived: Boolean = false,
    /** Last day (inclusive) a recurring series runs; null = no end. Set by "this and following" edits. (v5) */
    val untilEpochDay: Long? = null,
    /** For a task split or detached from a series: the original series' id. (v5) */
    val seriesParentId: Long? = null,
    val createdAtMs: Long,
    val updatedAtMs: Long,
)

/** One skipped occurrence of a recurring task (reversible). (v5) */
@Entity(tableName = "task_skip", primaryKeys = ["taskId", "epochDay"])
data class TaskSkipEntity(
    val taskId: Long,
    val epochDay: Long,
)

/** One completed occurrence of a recurring task. */
@Entity(tableName = "task_completion", primaryKeys = ["taskId", "epochDay"])
data class TaskCompletionEntity(
    val taskId: Long,
    val epochDay: Long,
    val completedAtMs: Long,
)
