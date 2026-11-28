package com.wadhakkir.core.data.db

import androidx.room.TypeConverter
import com.wadhakkir.feature.purpose.data.GoalPriority
import com.wadhakkir.feature.purpose.data.PurposeLevel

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
}
