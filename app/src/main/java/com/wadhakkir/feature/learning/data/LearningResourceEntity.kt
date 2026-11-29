package com.wadhakkir.feature.learning.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * A learning resource attached to a goal/purpose.
 *
 * Types: video, course, book, pdf, website.
 * The actual content is not stored; only the reference and the user's daily target.
 */
@Entity(tableName = "learning_resource")
data class LearningResourceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val goalId: Long? = null,
    val title: String,
    val type: String,
    val url: String? = null,
    val filePath: String? = null,
    val targetMinutes: Int = 15,
    val createdAtMs: Long,
)

enum class LearningResourceType {
    VIDEO,
    COURSE,
    BOOK,
    PDF,
    WEBSITE,
}
