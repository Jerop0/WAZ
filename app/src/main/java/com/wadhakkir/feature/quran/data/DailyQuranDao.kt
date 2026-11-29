package com.wadhakkir.feature.quran.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
abstract class DailyQuranDao {

    @Query("SELECT * FROM daily_quran WHERE dateEpochDay = :epochDay")
    abstract fun observe(epochDay: Long): Flow<DailyQuranEntity?>

    @Query("SELECT * FROM daily_quran WHERE dateEpochDay = :epochDay")
    abstract suspend fun get(epochDay: Long): DailyQuranEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsert(entity: DailyQuranEntity)
}
