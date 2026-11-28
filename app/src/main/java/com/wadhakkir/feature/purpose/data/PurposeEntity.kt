package com.wadhakkir.feature.purpose.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * MY PURPOSE hierarchy level. Every scheduled activity can optionally link up to
 * one of these, so the app can show how a small daily task serves a life goal.
 */
enum class PurposeLevel {
    LIFE,       // "Why am I here?" — the anchor
    LONG_TERM,
    ANNUAL,
    MONTHLY,
    WEEKLY,
    DAILY,      // today's most important objective
    ACTIVITY,
}

@Entity(tableName = "purpose")
data class PurposeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val level: PurposeLevel,
    val text: String,
    val parentId: Long? = null,
    /** Marks the single purpose shown on the Today "daily purpose" card. */
    val isPrimaryDaily: Boolean = false,
    val createdAtMs: Long,
    val updatedAtMs: Long,
)
