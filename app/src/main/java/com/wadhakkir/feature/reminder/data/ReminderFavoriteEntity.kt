package com.wadhakkir.feature.reminder.data

import androidx.room.Entity

/**
 * Favorite reminder sentence. [source] is [com.wadhakkir.feature.reminder.domain.SentenceSource.name]
 * and [sentenceId] is the catalog id or the generated user-sentence id. The composite
 * primary key prevents duplicates across sources.
 */
@Entity(
    tableName = "reminder_favorite",
    primaryKeys = ["source", "sentenceId"],
)
data class ReminderFavoriteEntity(
    val source: String,
    val sentenceId: Long,
    val addedAtMs: Long,
)
