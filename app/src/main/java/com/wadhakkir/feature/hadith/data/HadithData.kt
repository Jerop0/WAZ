package com.wadhakkir.feature.hadith.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * Hadith library. Text + collection + number + grade are OWNER-SUPPLIED from a verified,
 * licensed dataset (see tasks/V1-09). The app never invents hadith or authenticity grades.
 * Until the dataset is seeded the library is empty and the UI shows an honest empty state.
 */
@Entity(tableName = "hadith")
data class HadithEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val collectionAr: String,      // e.g. صحيح البخاري
    val numberAr: String? = null,  // hadith number within the collection
    val textAr: String,
    val gradeAr: String? = null,   // authenticity grade — ONLY from the source
    val narratorAr: String? = null,
    val topicId: String? = null,   // optional link to a content topic
    val sourceAr: String? = null,
    val explanationAr: String? = null, // approved explanation only
)

@Dao
abstract class HadithDao {
    @Query("SELECT COUNT(*) FROM hadith")
    abstract suspend fun count(): Int

    @Query("SELECT COUNT(*) FROM hadith")
    abstract fun observeCount(): Flow<Int>

    @Query("SELECT * FROM hadith ORDER BY id LIMIT :limit OFFSET :offset")
    abstract fun observePage(limit: Int, offset: Int): Flow<List<HadithEntity>>

    @Query("SELECT * FROM hadith WHERE textAr LIKE '%' || :q || '%' OR collectionAr LIKE '%' || :q || '%' ORDER BY id LIMIT 100")
    abstract fun search(q: String): Flow<List<HadithEntity>>

    @Query("SELECT * FROM hadith WHERE id = :id")
    abstract fun observe(id: Long): Flow<HadithEntity?>

    @Query("SELECT * FROM hadith ORDER BY id")
    abstract suspend fun all(): List<HadithEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insert(entity: HadithEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertAll(entities: List<HadithEntity>)
}

class HadithRepository(private val dao: HadithDao) {
    fun observeCount(): Flow<Int> = dao.observeCount()
    fun page(limit: Int, offset: Int): Flow<List<HadithEntity>> = dao.observePage(limit, offset)
    fun search(q: String): Flow<List<HadithEntity>> = dao.search(q)
    fun observe(id: Long): Flow<HadithEntity?> = dao.observe(id)
    suspend fun count(): Int = dao.count()

    /** Deterministic daily hadith: same day -> same hadith. Null when none seeded. */
    suspend fun hadithForDay(epochDay: Long): HadithEntity? {
        val all = dao.all()
        if (all.isEmpty()) return null
        return all[Math.floorMod(epochDay, all.size.toLong()).toInt()]
    }

    /** Owner-side seeding entry point (called once the licensed dataset is bundled). */
    suspend fun seedIfEmpty(items: List<HadithEntity>) {
        if (dao.count() == 0 && items.isNotEmpty()) dao.insertAll(items)
    }
}
