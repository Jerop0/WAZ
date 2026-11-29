package com.wadhakkir.feature.protectedday.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * One independent snapshot of Protected Day state for a single local calendar day
 * ([epochDay]). It stores the activation/protection metadata; the actual commitments
 * live in [ProtectedDayCommitmentEntity] with [ownerType] = [OWNER_SNAPSHOT].
 */
@Entity(tableName = "protected_day_snapshot")
data class ProtectedDaySnapshotEntity(
    @PrimaryKey val epochDay: Long,
    /** Template version this snapshot was created from. Historical snapshots keep the old value. */
    val templateVersionMs: Long,
    /** Whether protection is active for this day. */
    val active: Boolean = false,
    /** Minute-of-day when protection auto-activates; null means it is active now. */
    val startMinute: Int? = null,
    /** Minute-of-day before which restriction is suspended (emergency exit). */
    val emergencyUntilMinute: Int? = null,
    /** Minute-of-day when the day was released; null while still gated. */
    val releasedAtMinute: Int? = null,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
)
