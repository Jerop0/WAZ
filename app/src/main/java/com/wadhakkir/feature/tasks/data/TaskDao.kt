package com.wadhakkir.feature.tasks.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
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
}
