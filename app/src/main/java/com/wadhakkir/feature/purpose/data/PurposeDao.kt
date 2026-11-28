package com.wadhakkir.feature.purpose.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PurposeDao {

    @Query("SELECT * FROM purpose ORDER BY level, updatedAtMs DESC")
    fun observeAll(): Flow<List<PurposeEntity>>

    @Query("SELECT * FROM purpose WHERE level = :level ORDER BY updatedAtMs DESC")
    fun observeByLevel(level: PurposeLevel): Flow<List<PurposeEntity>>

    @Query("SELECT * FROM purpose WHERE level = 'LIFE' ORDER BY updatedAtMs DESC LIMIT 1")
    fun observeLifePurpose(): Flow<PurposeEntity?>

    @Query("SELECT * FROM purpose WHERE isPrimaryDaily = 1 LIMIT 1")
    fun observePrimaryDaily(): Flow<PurposeEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: PurposeEntity): Long

    @Update
    suspend fun update(entity: PurposeEntity)

    @Delete
    suspend fun delete(entity: PurposeEntity)

    /** Ensure only one row is the primary daily purpose. */
    @Query("UPDATE purpose SET isPrimaryDaily = 0 WHERE id != :keepId")
    suspend fun clearPrimaryDailyExcept(keepId: Long)
}
