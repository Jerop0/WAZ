package com.wadhakkir.feature.purpose.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * MY PURPOSE hierarchy level. Every scheduled activity can optionally link up to
 * one of these, so the app can show how a small daily task serves a life goal.
 *
 * Ordering matters: a valid parent must be a STRICTLY higher level (lower ordinal)
 * than its child. See [PurposeLogic.isValidParentLevel].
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

@Entity(
    tableName = "purpose",
    indices = [Index("parentId"), Index("level"), Index("isPrimaryDaily")],
)
data class PurposeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val level: PurposeLevel,
    val text: String,
    val parentId: Long? = null,
    /** Marks the single purpose shown on the Today "daily purpose" card. */
    val isPrimaryDaily: Boolean = false,
    /**
     * Soft-delete / legacy-dedup flag. Archived rows are kept (their text is never
     * silently discarded) but excluded from active queries. Added in schema v2.
     */
    val isArchived: Boolean = false,
    /** Manual ordering among siblings of the same parent. Added in schema v2. */
    val sortOrder: Int = 0,
    val createdAtMs: Long,
    val updatedAtMs: Long,
)
