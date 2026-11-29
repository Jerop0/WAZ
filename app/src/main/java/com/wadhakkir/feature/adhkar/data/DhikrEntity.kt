package com.wadhakkir.feature.adhkar.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * A user-defined dhikr with a daily counter.
 *
 * - [period] controls when it is suggested: morning, evening, or any time.
 * - [progress] resets to zero when [lastResetEpochDay] is older than the current day.
 * - [target] is the user's custom quota.
 */
@Entity(tableName = "dhikr")
data class DhikrEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val target: Int = 100,
    val progress: Int = 0,
    val period: String = DhikrPeriod.ANY.name,
    val orderIndex: Int = 0,
    val active: Boolean = true,
    val lastResetEpochDay: Long = 0,
    val updatedAtMs: Long,
) {
    val isComplete: Boolean get() = target > 0 && progress >= target
    val remaining: Int get() = (target - progress).coerceAtLeast(0)
}

enum class DhikrPeriod {
    MORNING,
    EVENING,
    ANY,
}
