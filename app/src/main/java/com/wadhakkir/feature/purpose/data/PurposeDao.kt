package com.wadhakkir.feature.purpose.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/**
 * Abstract-class DAO so it can host @Transaction methods that change several rows
 * atomically. "Active" = isArchived = 0. Canonical ordering is deterministic (oldest
 * createdAt, then smallest id). There is intentionally no hard-delete query: goals
 * are archived and can be restored.
 */
@Dao
abstract class PurposeDao {

    // --- Observation ---

    @Query("SELECT * FROM purpose WHERE isArchived = 0 ORDER BY level, sortOrder, createdAtMs, id")
    abstract fun observeAllActive(): Flow<List<PurposeEntity>>

    @Query("SELECT * FROM purpose WHERE isArchived = 1 ORDER BY updatedAtMs DESC, id DESC")
    abstract fun observeArchived(): Flow<List<PurposeEntity>>

    @Query("SELECT * FROM purpose WHERE id = :id")
    abstract fun observeById(id: Long): Flow<PurposeEntity?>

    @Query("SELECT * FROM purpose WHERE level = :level AND isArchived = 0 ORDER BY sortOrder, createdAtMs, id")
    abstract fun observeByLevel(level: PurposeLevel): Flow<List<PurposeEntity>>

    @Query("SELECT * FROM purpose WHERE level = 'LIFE' AND isArchived = 0 ORDER BY createdAtMs ASC, id ASC LIMIT 1")
    abstract fun observeLifePurpose(): Flow<PurposeEntity?>

    @Query("SELECT * FROM purpose WHERE isPrimaryDaily = 1 AND isArchived = 0 ORDER BY createdAtMs ASC, id ASC LIMIT 1")
    abstract fun observePrimaryDaily(): Flow<PurposeEntity?>

    // --- One-shot reads (used to plan writes) ---

    @Query("SELECT * FROM purpose WHERE level = :level AND isArchived = 0")
    abstract suspend fun getActiveByLevel(level: PurposeLevel): List<PurposeEntity>

    @Query("SELECT * FROM purpose WHERE isPrimaryDaily = 1 AND isArchived = 0")
    abstract suspend fun getActivePrimaryDaily(): List<PurposeEntity>

    @Query("SELECT * FROM purpose WHERE isArchived = 0")
    abstract suspend fun getAllActive(): List<PurposeEntity>

    @Query("SELECT * FROM purpose WHERE id = :id")
    abstract suspend fun getById(id: Long): PurposeEntity?

    // --- Writes ---

    @Insert
    abstract suspend fun insert(entity: PurposeEntity): Long

    @Update
    abstract suspend fun update(entity: PurposeEntity)

    @Query("UPDATE purpose SET isArchived = 1, isPrimaryDaily = 0, updatedAtMs = :now WHERE id = :id")
    abstract suspend fun archive(id: Long, now: Long)

    @Query("UPDATE purpose SET isArchived = 0, updatedAtMs = :now WHERE id = :id")
    abstract suspend fun unarchive(id: Long, now: Long)

    @Query("UPDATE purpose SET isPrimaryDaily = 0, updatedAtMs = :now WHERE isPrimaryDaily = 1 AND id != :keepId")
    abstract suspend fun clearPrimaryDailyExcept(keepId: Long, now: Long)

    @Query("UPDATE purpose SET parentId = :newParent, updatedAtMs = :now WHERE id = :id")
    abstract suspend fun setParent(id: Long, newParent: Long?, now: Long)

    @Query("UPDATE purpose SET sortOrder = :order, updatedAtMs = :now WHERE id = :id")
    abstract suspend fun setSortOrder(id: Long, order: Int, now: Long)

    @Query("UPDATE purpose SET isCompleted = :done, completedAtMs = :completedAt, updatedAtMs = :now WHERE id = :id")
    abstract suspend fun setCompleted(id: Long, done: Boolean, completedAt: Long?, now: Long)

    // --- Transactions ---

    /**
     * Apply a canonical save plan atomically: upsert the canonical row, archive any
     * duplicates (text preserved), and — for the primary daily — clear the primary flag
     * from all other rows. Returns the canonical row id.
     */
    @Transaction
    open suspend fun saveCanonical(
        toPersist: PurposeEntity,
        duplicatesToArchive: List<Long>,
        clearOtherPrimaryDaily: Boolean,
        now: Long,
    ): Long {
        val id = if (toPersist.id == 0L) insert(toPersist) else {
            update(toPersist); toPersist.id
        }
        duplicatesToArchive.forEach { archive(it, now) }
        if (clearOtherPrimaryDaily) clearPrimaryDailyExcept(id, now)
        return id
    }

    /** Archive several goals in one transaction (e.g. a goal and its whole subtree). */
    @Transaction
    open suspend fun archiveAll(ids: Collection<Long>, now: Long) {
        ids.forEach { archive(it, now) }
    }

    /** Move children to a new parent, then archive the goal — one transaction. */
    @Transaction
    open suspend fun archiveAndReparentChildren(id: Long, childIds: List<Long>, newParent: Long?, now: Long) {
        childIds.forEach { setParent(it, newParent, now) }
        archive(id, now)
    }

    /** Persist a dense sibling order (0..n-1) in one transaction. */
    @Transaction
    open suspend fun applySiblingOrder(orderedIds: List<Long>, now: Long) {
        orderedIds.forEachIndexed { index, id -> setSortOrder(id, index, now) }
    }
}
