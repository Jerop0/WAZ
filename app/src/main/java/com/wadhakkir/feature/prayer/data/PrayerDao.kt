package com.wadhakkir.feature.prayer.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
abstract class PrayerDao {

    @Query("SELECT * FROM prayer_time WHERE dateEpochDay = :epochDay")
    abstract fun observe(epochDay: Long): Flow<PrayerTimeEntity?>

    @Query("SELECT * FROM prayer_time WHERE dateEpochDay = :epochDay")
    abstract suspend fun get(epochDay: Long): PrayerTimeEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsert(entity: PrayerTimeEntity)

    @Query("SELECT * FROM prayer_time WHERE dateEpochDay < :epochDay AND (fajrDone = 0 OR dhuhrDone = 0 OR asrDone = 0 OR maghribDone = 0 OR ishaDone = 0) ORDER BY dateEpochDay DESC LIMIT :limit")
    abstract suspend fun recentMissed(epochDay: Long, limit: Int): List<PrayerTimeEntity>
}
