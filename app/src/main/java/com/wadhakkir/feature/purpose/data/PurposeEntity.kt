package com.wadhakkir.feature.purpose.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * MY PURPOSE hierarchy level. A valid parent is any STRICTLY higher level (lower
 * ordinal), so users may skip levels (e.g. LONG_TERM → WEEKLY) — the hierarchy is not
 * forced into one rigid shape. See PurposeLogic.isValidParentLevel.
 */
enum class PurposeLevel {
    LIFE,       // "Why am I here?" — the single anchor
    LONG_TERM,
    ANNUAL,
    MONTHLY,
    WEEKLY,
    DAILY,
    ACTIVITY,
}

/** User-set importance of a goal. Ordering is LOW < NORMAL < HIGH. */
enum class GoalPriority { LOW, NORMAL, HIGH }

@Entity(
    tableName = "purpose",
    indices = [Index("parentId"), Index("level"), Index("isPrimaryDaily")],
)
data class PurposeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val level: PurposeLevel,
    val text: String,
    val parentId: Long? = null,
    /** Marks the single purpose shown as today's main goal. */
    val isPrimaryDaily: Boolean = false,
    /** Soft-delete. Archived rows keep their text and can be restored. (v2) */
    val isArchived: Boolean = false,
    /** Manual ordering among siblings of the same parent. (v2) */
    val sortOrder: Int = 0,
    /** User-set importance. (v3) */
    val priority: GoalPriority = GoalPriority.NORMAL,
    /** Optional target date, epoch millis at local start-of-day. (v3) */
    val targetDateMs: Long? = null,
    /** Explicit completion by the user. (v3) */
    val isCompleted: Boolean = false,
    /** When it was completed; null while open. (v3) */
    val completedAtMs: Long? = null,
    val createdAtMs: Long,
    val updatedAtMs: Long,
)
