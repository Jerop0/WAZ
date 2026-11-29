package com.wadhakkir.feature.reminder.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.wadhakkir.feature.reminder.domain.Sentence
import com.wadhakkir.feature.reminder.domain.SentenceCategory
import com.wadhakkir.feature.reminder.domain.SentenceSource

/**
 * A user-created reminder sentence. Built-in catalog sentences live in
 * [SentenceCatalog] and are not duplicated in Room.
 */
@Entity(
    tableName = "reminder_user_sentence",
    indices = [Index("category")],
)
data class ReminderUserSentenceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: String,
    val category: String, // SentenceCategory.name
    val createdAtMs: Long,
) {
    fun toDomain(): Sentence = Sentence(
        id = id,
        category = runCatching { SentenceCategory.valueOf(category) }.getOrDefault(SentenceCategory.INTENTION),
        text = text,
        source = SentenceSource.USER,
    )
}

fun Sentence.toUserEntity(): ReminderUserSentenceEntity = ReminderUserSentenceEntity(
    id = if (source == SentenceSource.USER) id else 0,
    text = text,
    category = category.name,
    createdAtMs = System.currentTimeMillis(),
)
