package com.wadhakkir.feature.quran.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * Sura names used for Mushaf navigation (sura list, page header, bookmarks). The Quran itself is read
 * only from the official Madinah Mushaf page images; no Quran text is stored or rendered by the app
 * (the former `quran_ayah` text table was removed in database v22).
 */
@Entity(tableName = "quran_surah")
data class QuranSurahEntity(
    @PrimaryKey val number: Int,      // 1..114
    val nameAr: String,
    val ayahCount: Int,
    val revelationPlaceAr: String? = null, // مكية / مدنية
)

@Dao
abstract class QuranTextDao {
    @Query("SELECT COUNT(*) FROM quran_surah")
    abstract suspend fun surahCount(): Int

    @Query("SELECT * FROM quran_surah ORDER BY number")
    abstract fun observeSurahs(): Flow<List<QuranSurahEntity>>

    @Query("SELECT * FROM quran_surah WHERE number = :number")
    abstract suspend fun surahOnce(number: Int): QuranSurahEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertSurahs(items: List<QuranSurahEntity>)
}

/** Sura metadata for navigation. */
class QuranTextRepository(private val dao: QuranTextDao) {
    fun surahs(): Flow<List<QuranSurahEntity>> = dao.observeSurahs()
    suspend fun surahOnce(number: Int): QuranSurahEntity? = dao.surahOnce(number)
    suspend fun isSeeded(): Boolean = dao.surahCount() >= 114

    suspend fun seedSurahsIfEmpty(surahs: List<QuranSurahEntity>) {
        if (dao.surahCount() < 114 && surahs.size == 114) dao.insertSurahs(surahs)
    }
}
