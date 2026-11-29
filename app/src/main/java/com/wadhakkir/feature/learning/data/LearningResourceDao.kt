package com.wadhakkir.feature.learning.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
abstract class LearningResourceDao {

    @Query("SELECT * FROM learning_resource ORDER BY createdAtMs DESC")
    abstract fun observeAll(): Flow<List<LearningResourceEntity>>

    @Query("SELECT * FROM learning_resource WHERE goalId = :goalId ORDER BY createdAtMs DESC")
    abstract fun observeByGoal(goalId: Long): Flow<List<LearningResourceEntity>>

    @Query("SELECT * FROM learning_resource WHERE id = :id")
    abstract suspend fun getById(id: Long): LearningResourceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsert(entity: LearningResourceEntity): Long

    @Update
    abstract suspend fun update(entity: LearningResourceEntity)

    @Query("DELETE FROM learning_resource WHERE id = :id")
    abstract suspend fun delete(id: Long)
}
