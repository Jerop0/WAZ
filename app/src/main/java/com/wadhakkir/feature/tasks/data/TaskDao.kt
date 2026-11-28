package com.wadhakkir.feature.tasks.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** Tasks are never hard-deleted: they are archived and can be restored. */
@Dao
abstract class TaskDao {
    @Query("SELECT * FROM task WHERE isArchived = 0")
    abstract fun observeActive(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM task WHERE isArchived = 1 ORDER BY updatedAtMs DESC, id DESC")
    abstract fun observeArchived(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM task WHERE id = :id")
    abstract fun observeById(id: Long): Flow<TaskEntity?>

    @Query("SELECT * FROM task WHERE purposeId = :purposeId AND isArchived = 0")
    abstract fun observeForPurpose(purposeId: Long): Flow<List<TaskEntity>>

    @Query("SELECT * FROM task_completion")
    abstract fun observeCompletions(): Flow<List<TaskCompletionEntity>>

    @Query("SELECT * FROM task WHERE id = :id")
    abstract suspend fun getById(id: Long): TaskEntity?

    @Insert
    abstract suspend fun insert(task: TaskEntity): Long

    @Update
    abstract suspend fun update(task: TaskEntity)

    @Query("UPDATE task SET isArchived = :archived, updatedAtMs = :now WHERE id = :id")
    abstract suspend fun setArchived(id: Long, archived: Boolean, now: Long)

    @Query("UPDATE task SET isCompleted = :done, completedAtMs = :completedAt, updatedAtMs = :now WHERE id = :id")
    abstract suspend fun setCompleted(id: Long, done: Boolean, completedAt: Long?, now: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertCompletion(completion: TaskCompletionEntity)

    @Query("DELETE FROM task_completion WHERE taskId = :taskId AND epochDay = :epochDay")
    abstract suspend fun deleteCompletion(taskId: Long, epochDay: Long)

    // --- Recurring-series editing (v5) ---

    @Query("SELECT * FROM task_skip")
    abstract fun observeSkips(): Flow<List<TaskSkipEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertSkip(skip: TaskSkipEntity)

    @Query("DELETE FROM task_skip WHERE taskId = :taskId AND epochDay = :epochDay")
    abstract suspend fun deleteSkip(taskId: Long, epochDay: Long)

    @Query("UPDATE task SET untilEpochDay = :until, updatedAtMs = :now WHERE id = :id")
    abstract suspend fun setUntil(id: Long, until: Long?, now: Long)

    /** Re-home per-day completions to a brand-new task id (no key collisions possible). */
    @Query("UPDATE task_completion SET taskId = :toId WHERE taskId = :fromId AND epochDay >= :fromDay")
    abstract suspend fun moveCompletions(fromId: Long, toId: Long, fromDay: Long)

    @Query("UPDATE task_skip SET taskId = :toId WHERE taskId = :fromId AND epochDay >= :fromDay")
    abstract suspend fun moveSkips(fromId: Long, toId: Long, fromDay: Long)

    /** Skip one occurrence (and drop its completion, if any) atomically. */
    @Transaction
    open suspend fun skipOccurrence(taskId: Long, epochDay: Long) {
        insertSkip(TaskSkipEntity(taskId, epochDay))
        deleteCompletion(taskId, epochDay)
    }

    /** "This occurrence only": skip the day on the series and insert the edited copy. */
    @Transaction
    open suspend fun applyDetach(seriesId: Long, skipDay: Long, detached: TaskEntity): Long {
        insertSkip(TaskSkipEntity(seriesId, skipDay))
        deleteCompletion(seriesId, skipDay)
        return insert(detached)
    }

    /** "This and following": end the series, start the new one, move per-day records over. */
    @Transaction
    open suspend fun applySplit(seriesId: Long, originalUntil: Long, newSeries: TaskEntity, fromDay: Long, now: Long): Long {
        setUntil(seriesId, originalUntil, now)
        val newId = insert(newSeries)
        moveCompletions(seriesId, newId, fromDay)
        moveSkips(seriesId, newId, fromDay)
        return newId
    }
}
