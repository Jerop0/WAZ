package com.wadhakkir.core.data.db

import androidx.room.TypeConverter
import com.wadhakkir.feature.purpose.data.GoalPriority
import com.wadhakkir.feature.purpose.data.PurposeLevel
import com.wadhakkir.feature.tasks.data.Recurrence
import com.wadhakkir.feature.tasks.data.TaskCategory

/** Enums are stored by name (TEXT) so reordering enum constants never corrupts data. */
class Converters {
    @TypeConverter
    fun purposeLevelToString(level: PurposeLevel): String = level.name

    @TypeConverter
    fun stringToPurposeLevel(value: String): PurposeLevel = PurposeLevel.valueOf(value)

    @TypeConverter
    fun goalPriorityToString(priority: GoalPriority): String = priority.name

    /** Unknown values fall back to NORMAL instead of crashing on read. */
    @TypeConverter
    fun stringToGoalPriority(value: String): GoalPriority =
        GoalPriority.entries.firstOrNull { it.name == value } ?: GoalPriority.NORMAL

    @TypeConverter
    fun taskCategoryToString(c: TaskCategory): String = c.name

    @TypeConverter
    fun stringToTaskCategory(value: String): TaskCategory =
        TaskCategory.entries.firstOrNull { it.name == value } ?: TaskCategory.OTHER

    @TypeConverter
    fun recurrenceToString(r: Recurrence): String = r.name

    @TypeConverter
    fun stringToRecurrence(value: String): Recurrence =
        Recurrence.entries.firstOrNull { it.name == value } ?: Recurrence.NONE
}
