package com.wadhakkir.feature.quran.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** A Quran bookmark. Local, offline. */
@Entity(tableName = "quran_bookmark")
data class QuranBookmarkEntity(
    @PrimaryKey val ref: String, // "surah:ayah"
    val surah: Int,
    val ayah: Int,
    val surahNameAr: String,
    val textAr: String,
    val savedAtMs: Long,
)

@Dao
abstract class QuranBookmarkDao {
    @Query("SELECT * FROM quran_bookmark ORDER BY savedAtMs DESC")
    abstract fun observeAll(): Flow<List<QuranBookmarkEntity>>

    @Query("SELECT ref FROM quran_bookmark")
    abstract fun observeRefs(): Flow<List<String>>

    @Query("SELECT COUNT(*) FROM quran_bookmark WHERE ref = :ref")
    abstract suspend fun count(ref: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insert(entity: QuranBookmarkEntity)

    @Query("DELETE FROM quran_bookmark WHERE ref = :ref")
    abstract suspend fun delete(ref: String)
}

class QuranBookmarkRepository(
    private val dao: QuranBookmarkDao,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    fun observeAll(): Flow<List<QuranBookmarkEntity>> = dao.observeAll()
    fun observeRefs(): Flow<List<String>> = dao.observeRefs()

    /** Toggle a bookmark for an ayah. Returns true if bookmarked afterwards. */
    suspend fun toggle(surah: Int, ayah: Int, surahNameAr: String, textAr: String): Boolean {
        val ref = "$surah:$ayah"
        return if (dao.count(ref) > 0) {
            dao.delete(ref); false
        } else {
            dao.insert(QuranBookmarkEntity(ref, surah, ayah, surahNameAr, textAr, clock())); true
        }
    }

    suspend fun remove(ref: String) = dao.delete(ref)
}
