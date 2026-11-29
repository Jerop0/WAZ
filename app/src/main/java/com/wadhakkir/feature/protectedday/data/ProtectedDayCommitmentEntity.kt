package com.wadhakkir.feature.protectedday.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.wadhakkir.feature.protectedday.domain.Commitment
import com.wadhakkir.feature.protectedday.domain.CommitmentKind
import com.wadhakkir.feature.protectedday.domain.CommitmentUnit
import com.wadhakkir.feature.protectedday.domain.Requirement

/** Commitment owner discriminator for [ProtectedDayCommitmentEntity]. */
internal const val OWNER_TEMPLATE = "template"
internal const val OWNER_SNAPSHOT = "snapshot"

/**
 * A single commitment row, shared by the reusable template and daily snapshots.
 * [ownerType] is [OWNER_TEMPLATE] or [OWNER_SNAPSHOT]; [ownerId] is the template
 * id (always "1") or the snapshot's [epochDay]. [localId] is the commitment's
 * identity within that owner.
 */
@Entity(
    tableName = "protected_day_commitment",
    indices = [
        Index(value = ["ownerType", "ownerId", "localId"], unique = true),
        Index(value = ["ownerType", "ownerId"]),
    ],
)
data class ProtectedDayCommitmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ownerType: String,
    val ownerId: String,
    val localId: String,
    val title: String,
    val kind: String,
    val requirement: String,
    val unit: String,
    val target: Int,
    val progress: Int,
    val completedAtMinute: Int?,
    val linkedTaskId: Long?,
    val linkedGoalId: Long?,
    val orderIndex: Int,
) {
    fun toDomain(): Commitment = Commitment(
        id = localId,
        title = title,
        kind = runCatching { CommitmentKind.valueOf(kind) }.getOrDefault(CommitmentKind.CUSTOM),
        requirement = runCatching { Requirement.valueOf(requirement) }.getOrDefault(Requirement.OPTIONAL),
        unit = runCatching { CommitmentUnit.valueOf(unit) }.getOrDefault(CommitmentUnit.COUNT),
        target = target,
        progress = progress,
        completedAtMinute = completedAtMinute,
        linkedTaskId = linkedTaskId,
        linkedGoalId = linkedGoalId,
    )
}

internal fun Commitment.toEntity(ownerType: String, ownerId: String, orderIndex: Int) =
    ProtectedDayCommitmentEntity(
        ownerType = ownerType,
        ownerId = ownerId,
        localId = id,
        title = title,
        kind = kind.name,
        requirement = requirement.name,
        unit = unit.name,
        target = target,
        progress = progress,
        completedAtMinute = completedAtMinute,
        linkedTaskId = linkedTaskId,
        linkedGoalId = linkedGoalId,
        orderIndex = orderIndex,
    )
