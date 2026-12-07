package com.wadhakkir.feature.quran.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * The Quran text read offline: 114 suras and 6236 ayat (Hafs, Uthmani script, Tanzil text via Al Quran
 * Cloud `quran-uthmani`), seeded into Room from `assets/quran/quran_uthmani.json`. Stored verbatim and
 * never altered. Display-only rules (the basmala heading) live in QuranReading.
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

    @Query("SELECT COUNT(*) FROM quran_ayah")
    abstract suspend fun ayahCount(): Int

    @Query("SELECT COUNT(*) FROM quran_ayah")
    abstract fun observeAyahCount(): Flow<Int>

    @Query("SELECT * FROM quran_surah ORDER BY number")
    abstract fun observeSurahs(): Flow<List<QuranSurahEntity>>

    @Query("SELECT * FROM quran_surah WHERE number = :number")
    abstract fun observeSurah(number: Int): Flow<QuranSurahEntity?>

    @Query("SELECT * FROM quran_surah WHERE number = :number")
    abstract suspend fun surahOnce(number: Int): QuranSurahEntity?

    /** One sura only: the reader never loads the whole Quran into memory. */
    @Query("SELECT * FROM quran_ayah WHERE surah = :surah ORDER BY ayah")
    abstract fun observeAyat(surah: Int): Flow<List<QuranAyahEntity>>

    @Query("SELECT * FROM quran_ayah WHERE textAr LIKE '%' || :q || '%' ORDER BY surah, ayah LIMIT 100")
    abstract fun search(q: String): Flow<List<QuranAyahEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertSurahs(items: List<QuranSurahEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertAyat(items: List<QuranAyahEntity>)
}

class QuranTextRepository(private val dao: QuranTextDao) {
    fun surahs(): Flow<List<QuranSurahEntity>> = dao.observeSurahs()
    fun surah(number: Int): Flow<QuranSurahEntity?> = dao.observeSurah(number)
    fun ayat(surah: Int): Flow<List<QuranAyahEntity>> = dao.observeAyat(surah)
    fun observeAyahCount(): Flow<Int> = dao.observeAyahCount()
    suspend fun surahOnce(number: Int): QuranSurahEntity? = dao.surahOnce(number)
    fun search(q: String): Flow<List<QuranAyahEntity>> = dao.search(q)

    /** Complete only with all 114 suras AND all 6236 ayat (the names alone are not enough). */
    suspend fun isSeeded(): Boolean = dao.surahCount() >= 114 && dao.ayahCount() >= 6236

    /** Idempotent: REPLACE by stable keys (sura number, "s:a"), so a partial earlier seed is repaired. */
    suspend fun seed(surahs: List<QuranSurahEntity>, ayat: List<QuranAyahEntity>) {
        if (surahs.size == 114) dao.insertSurahs(surahs)
        if (ayat.size == 6236) ayat.chunked(500).forEach { dao.insertAyat(it) }
    }
}
