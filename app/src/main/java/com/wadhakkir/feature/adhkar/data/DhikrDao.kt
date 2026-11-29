package com.wadhakkir.feature.adhkar.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
abstract class DhikrDao {

    @Query("SELECT * FROM dhikr WHERE active = 1 ORDER BY orderIndex")
    abstract fun observeActive(): Flow<List<DhikrEntity>>

    @Query("SELECT * FROM dhikr ORDER BY orderIndex")
    abstract suspend fun getAll(): List<DhikrEntity>

    @Query("SELECT * FROM dhikr WHERE id = :id")
    abstract suspend fun getById(id: Long): DhikrEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsert(entity: DhikrEntity): Long

    @Update
    abstract suspend fun update(entity: DhikrEntity)

    @Query("DELETE FROM dhikr WHERE id = :id")
    abstract suspend fun delete(id: Long)
}
