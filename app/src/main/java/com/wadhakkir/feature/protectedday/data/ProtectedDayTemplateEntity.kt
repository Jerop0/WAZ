package com.wadhakkir.feature.protectedday.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * The reusable daily commitment template. There is logically one template; the
 * [id] is fixed to 1. Editing the template changes [updatedAtMs], which is
 * copied into each snapshot's [ProtectedDaySnapshotEntity.templateVersionMs]
 * so historical snapshots remain unchanged.
 */
@Entity(tableName = "protected_day_template")
data class ProtectedDayTemplateEntity(
    @PrimaryKey val id: Long = 1L,
    val updatedAtMs: Long = System.currentTimeMillis(),
)
