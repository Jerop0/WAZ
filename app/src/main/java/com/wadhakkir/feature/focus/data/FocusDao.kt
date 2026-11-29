package com.wadhakkir.feature.focus.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
abstract class FocusDao {
    /** The single live session (ACTIVE or PAUSED), if any. */
    @Query("SELECT * FROM focus_session WHERE state IN ('ACTIVE','PAUSED') ORDER BY startEpochMs DESC LIMIT 1")
    abstract fun observeCurrent(): Flow<FocusSessionEntity?>

    @Query("SELECT * FROM focus_session WHERE state IN ('COMPLETED','ABANDONED') ORDER BY startEpochMs DESC LIMIT 50")
    abstract fun observeHistory(): Flow<List<FocusSessionEntity>>

    @Query("SELECT * FROM focus_session WHERE state IN ('ACTIVE','PAUSED') ORDER BY startEpochMs DESC LIMIT 1")
    abstract suspend fun getCurrent(): FocusSessionEntity?

    @Query("SELECT * FROM focus_session WHERE id = :id")
    abstract suspend fun getById(id: Long): FocusSessionEntity?

    @Query("SELECT COUNT(*) FROM focus_session WHERE state = 'COMPLETED'")
    abstract fun observeCompletedCount(): Flow<Int>

    @Insert
    abstract suspend fun insert(entity: FocusSessionEntity): Long

    @Update
    abstract suspend fun update(entity: FocusSessionEntity)
}
