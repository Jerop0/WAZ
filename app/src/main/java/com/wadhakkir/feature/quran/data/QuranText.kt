package com.wadhakkir.feature.quran.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * Complete in-app Quran text. The 114 surahs + 6236 ayat are OWNER-SUPPLIED from a licensed
 * dataset (Hafs `uthmani`, see tasks/V1-10) and seeded into Room once on first run from a
 * bundled asset — offline thereafter. The app never paraphrases or alters the text. Until
 * seeded, the reader shows an honest empty state and the daily ayah keeps its context link.
 */
@Entity(tableName = "quran_surah")
data class QuranSurahEntity(
    @PrimaryKey val number: Int,      // 1..114
    val nameAr: String,
    val ayahCount: Int,
    val revelationPlaceAr: String? = null, // مكية / مدنية
)

@Entity(tableName = "quran_ayah")
data class QuranAyahEntity(
    @PrimaryKey val ref: String,      // "surah:ayah", e.g. "2:255"
    val surah: Int,
    val ayah: Int,
    val textAr: String,
)

@Dao
abstract class QuranTextDao {
    @Query("SELECT COUNT(*) FROM quran_surah")
    abstract suspend fun surahCount(): Int

    @Query("SELECT COUNT(*) FROM quran_surah")
    abstract fun observeSurahCount(): Flow<Int>

    @Query("SELECT * FROM quran_surah ORDER BY number")
    abstract fun observeSurahs(): Flow<List<QuranSurahEntity>>

    @Query("SELECT * FROM quran_surah WHERE number = :number")
    abstract fun observeSurah(number: Int): Flow<QuranSurahEntity?>

    @Query("SELECT * FROM quran_ayah WHERE surah = :surah ORDER BY ayah")
    abstract fun observeAyat(surah: Int): Flow<List<QuranAyahEntity>>

    @Query("SELECT * FROM quran_ayah WHERE surah = :surah ORDER BY ayah")
    abstract suspend fun ayatList(surah: Int): List<QuranAyahEntity>

    @Query("SELECT * FROM quran_surah WHERE number = :number")
    abstract suspend fun surahOnce(number: Int): QuranSurahEntity?

    @Query("SELECT * FROM quran_ayah WHERE textAr LIKE '%' || :q || '%' ORDER BY surah, ayah LIMIT 100")
    abstract fun search(q: String): Flow<List<QuranAyahEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertSurahs(items: List<QuranSurahEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertAyat(items: List<QuranAyahEntity>)
}

/** Repository for the complete Quran text. Separate from `daily_quran` progress tracking. */
class QuranTextRepository(private val dao: QuranTextDao) {
    fun observeSurahCount(): Flow<Int> = dao.observeSurahCount()
    fun surahs(): Flow<List<QuranSurahEntity>> = dao.observeSurahs()
    fun surah(number: Int): Flow<QuranSurahEntity?> = dao.observeSurah(number)
    fun ayat(surah: Int): Flow<List<QuranAyahEntity>> = dao.observeAyat(surah)
    suspend fun ayatOnce(surah: Int): List<QuranAyahEntity> = dao.ayatList(surah)
    suspend fun surahOnce(number: Int): QuranSurahEntity? = dao.surahOnce(number)
    fun search(q: String): Flow<List<QuranAyahEntity>> = dao.search(q)
    suspend fun isSeeded(): Boolean = dao.surahCount() >= 114

    /** Owner-side seeding entry point (called once the licensed dataset is bundled). */
    suspend fun seedIfEmpty(surahs: List<QuranSurahEntity>, ayat: List<QuranAyahEntity>) {
        if (dao.surahCount() == 0 && surahs.isNotEmpty()) {
            dao.insertSurahs(surahs)
            dao.insertAyat(ayat)
        }
    }
}
