package com.wadhakkir.feature.accountability.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * Daily self-accountability (حاسب نفسك) for the worship items that are NOT the five prayers
 * (prayers live in the existing `prayer_time` table). One row per local calendar day; a new
 * day starts empty; prior days are retained. State is ONLY ever set by explicit user action —
 * never inferred from opening a screen.
 */
@Entity(tableName = "daily_accountability")
data class AccountabilityEntity(
    @PrimaryKey val dateEpochDay: Long,
    val wirdAdhkar: Boolean = false,     // ورد الأذكار
    val morningAdhkar: Boolean = false,  // أذكار الصباح
    val eveningAdhkar: Boolean = false,  // أذكار المساء
    val sleepAdhkar: Boolean = false,    // أذكار النوم
    val quran: Boolean = false,          // القرآن
    val updatedAtMs: Long,
)

/** The five self-accountability fields, used for a stable UI list + toggling. */
enum class AccountabilityItem(val labelAr: String) {
    WIRD_ADHKAR("ورد الأذكار"),
    MORNING_ADHKAR("أذكار الصباح"),
    EVENING_ADHKAR("أذكار المساء"),
    SLEEP_ADHKAR("أذكار النوم"),
    QURAN("القرآن"),
}

fun AccountabilityEntity.isDone(item: AccountabilityItem): Boolean = when (item) {
    AccountabilityItem.WIRD_ADHKAR -> wirdAdhkar
    AccountabilityItem.MORNING_ADHKAR -> morningAdhkar
    AccountabilityItem.EVENING_ADHKAR -> eveningAdhkar
    AccountabilityItem.SLEEP_ADHKAR -> sleepAdhkar
    AccountabilityItem.QURAN -> quran
}

fun AccountabilityEntity.withDone(item: AccountabilityItem, done: Boolean): AccountabilityEntity = when (item) {
    AccountabilityItem.WIRD_ADHKAR -> copy(wirdAdhkar = done)
    AccountabilityItem.MORNING_ADHKAR -> copy(morningAdhkar = done)
    AccountabilityItem.EVENING_ADHKAR -> copy(eveningAdhkar = done)
    AccountabilityItem.SLEEP_ADHKAR -> copy(sleepAdhkar = done)
    AccountabilityItem.QURAN -> copy(quran = done)
}

@Dao
abstract class AccountabilityDao {
    @Query("SELECT * FROM daily_accountability WHERE dateEpochDay = :epochDay")
    abstract fun observe(epochDay: Long): Flow<AccountabilityEntity?>

    @Query("SELECT * FROM daily_accountability WHERE dateEpochDay = :epochDay")
    abstract suspend fun get(epochDay: Long): AccountabilityEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsert(entity: AccountabilityEntity)
}

class AccountabilityRepository(
    private val dao: AccountabilityDao,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    fun observeToday(todayEpochDay: Long): Flow<AccountabilityEntity?> = dao.observe(todayEpochDay)

    private suspend fun getOrCreate(epochDay: Long): AccountabilityEntity =
        dao.get(epochDay) ?: AccountabilityEntity(dateEpochDay = epochDay, updatedAtMs = clock()).also { dao.upsert(it) }

    suspend fun setDone(epochDay: Long, item: AccountabilityItem, done: Boolean) {
        val current = getOrCreate(epochDay)
        dao.upsert(current.withDone(item, done).copy(updatedAtMs = clock()))
    }
}
