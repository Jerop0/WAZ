package com.wadhakkir.feature.quran.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Daily Quran reading progress for one local calendar day.
 *
 * - Tracks pages read and ayahs read.
 * - One daily review completion flag (the task requirement is a single review, not five).
 * - Targets are user-configurable; zero targets mean tracking only.
 */
@Entity(tableName = "daily_quran")
data class DailyQuranEntity(
    @PrimaryKey val dateEpochDay: Long,
    val pagesRead: Int = 0,
    val ayahsRead: Int = 0,
    val reviewDone: Boolean = false,
    val targetPages: Int = 0,
    val targetAyahs: Int = 0,
    val updatedAtMs: Long,
) {
    val pagesRemaining: Int get() = (targetPages - pagesRead).coerceAtLeast(0)
    val ayahsRemaining: Int get() = (targetAyahs - ayahsRead).coerceAtLeast(0)
    val hasTarget: Boolean get() = targetPages > 0 || targetAyahs > 0
}
