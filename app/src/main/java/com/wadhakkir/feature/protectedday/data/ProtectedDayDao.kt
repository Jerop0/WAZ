package com.wadhakkir.feature.protectedday.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
abstract class ProtectedDayDao {

    // --- Template ---------------------------------------------------------------------

    @Query("SELECT * FROM protected_day_template WHERE id = 1")
    abstract fun observeTemplate(): Flow<ProtectedDayTemplateEntity?>

    @Query("SELECT * FROM protected_day_template WHERE id = 1")
    abstract suspend fun getTemplate(): ProtectedDayTemplateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertTemplate(entity: ProtectedDayTemplateEntity)

    @Query("DELETE FROM protected_day_commitment WHERE ownerType = :ownerType AND ownerId = :ownerId")
    abstract suspend fun deleteCommitments(ownerType: String, ownerId: String)

    // --- Snapshot ---------------------------------------------------------------------

    @Query("SELECT * FROM protected_day_snapshot WHERE epochDay = :epochDay")
    abstract fun observeSnapshot(epochDay: Long): Flow<ProtectedDaySnapshotEntity?>

    @Query("SELECT * FROM protected_day_snapshot WHERE epochDay = :epochDay")
    abstract suspend fun getSnapshot(epochDay: Long): ProtectedDaySnapshotEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertSnapshot(entity: ProtectedDaySnapshotEntity)

    @Update
    abstract suspend fun updateSnapshot(entity: ProtectedDaySnapshotEntity)

    @Query("SELECT * FROM protected_day_snapshot ORDER BY epochDay DESC LIMIT :limit")
    abstract suspend fun getRecentSnapshots(limit: Int): List<ProtectedDaySnapshotEntity>

    // --- Commitments ------------------------------------------------------------------

    @Query("SELECT * FROM protected_day_commitment WHERE ownerType = :ownerType AND ownerId = :ownerId ORDER BY orderIndex")
    abstract fun observeCommitments(ownerType: String, ownerId: String): Flow<List<ProtectedDayCommitmentEntity>>

    @Query("SELECT * FROM protected_day_commitment WHERE ownerType = :ownerType AND ownerId = :ownerId ORDER BY orderIndex")
    abstract suspend fun getCommitments(ownerType: String, ownerId: String): List<ProtectedDayCommitmentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertCommitment(entity: ProtectedDayCommitmentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertCommitments(entities: List<ProtectedDayCommitmentEntity>)

    // --- Combined ---------------------------------------------------------------------

    @Transaction
    open suspend fun replaceTemplateCommitments(
        template: ProtectedDayTemplateEntity,
        commitments: List<ProtectedDayCommitmentEntity>,
    ) {
        upsertTemplate(template)
        deleteCommitments(OWNER_TEMPLATE, template.id.toString())
        upsertCommitments(commitments)
    }

    @Transaction
    open suspend fun replaceSnapshot(
        snapshot: ProtectedDaySnapshotEntity,
        commitments: List<ProtectedDayCommitmentEntity>,
    ) {
        upsertSnapshot(snapshot)
        deleteCommitments(OWNER_SNAPSHOT, snapshot.epochDay.toString())
        upsertCommitments(commitments)
    }

    @Transaction
    open suspend fun updateSnapshotCommitments(
        snapshot: ProtectedDaySnapshotEntity,
        commitments: List<ProtectedDayCommitmentEntity>,
    ) {
        updateSnapshot(snapshot)
        deleteCommitments(OWNER_SNAPSHOT, snapshot.epochDay.toString())
        upsertCommitments(commitments)
    }
}
