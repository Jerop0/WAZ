package com.wadhakkir.feature.availability.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * One declared free hour in the weekly template. Presence of a row means "the user said
 * they are normally free in this (day, hour)". Absence means UNSPECIFIED — never assumed
 * free. The template recurs every week. [dayOfWeek] is java.time DayOfWeek.value (1=Mon..7=Sun);
 * [hour] is 0..23 local wall-clock.
 */
@Entity(tableName = "availability", primaryKeys = ["dayOfWeek", "hour"])
data class AvailabilityEntity(
    val dayOfWeek: Int,
    val hour: Int,
)

@Dao
abstract class AvailabilityDao {
    @Query("SELECT * FROM availability")
    abstract fun observeAll(): Flow<List<AvailabilityEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insert(entity: AvailabilityEntity)

    @Query("DELETE FROM availability WHERE dayOfWeek = :day AND hour = :hour")
    abstract suspend fun delete(day: Int, hour: Int)

    @Query("DELETE FROM availability WHERE dayOfWeek = :day")
    abstract suspend fun clearDay(day: Int)

    @Query("DELETE FROM availability")
    abstract suspend fun clearAll()

    @Query("SELECT COUNT(*) FROM availability WHERE dayOfWeek = :day AND hour = :hour")
    abstract suspend fun count(day: Int, hour: Int): Int
}
