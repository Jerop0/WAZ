package com.wadhakkir.feature.quran.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * The Quran text read offline: 114 suras and 6236 ayat (Hafs), seeded into Room from [QuranFile] letter by letter. Up to 1.0.2
 * the table held the text of another font; it is written again once, by the same keys, so bookmarks and places stay.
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

    @Query("SELECT textAr FROM quran_ayah WHERE ref = :ref")
    abstract fun observeText(ref: String): Flow<String?>

    @Query("SELECT * FROM quran_ayah WHERE ref IN (:refs)")
    abstract fun observeByRef(refs: List<String>): Flow<List<QuranAyahEntity>>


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
    /** Empty until the new text is there: the letters of the older one would lose their tanween in the Hafs font. */
    fun ayat(surah: Int): Flow<List<QuranAyahEntity>> = combine(dao.observeAyat(surah), isReady()) { rows, ready -> if (ready) rows else emptyList() }
    suspend fun surahOnce(number: Int): QuranSurahEntity? = dao.surahOnce(number)
    fun search(q: String): Flow<List<QuranAyahEntity>> = dao.search(q)

    fun byRef(refs: List<String>): Flow<List<QuranAyahEntity>> = combine(dao.observeByRef(refs), isReady()) { rows, ready -> if (ready) rows else emptyList() }

    /** Ayah 114:6 is written last, so in the letters of the Hafs font it says that all of them are. */
    fun isReady(): Flow<Boolean> = dao.observeText(LAST_REF).map { it?.contains(HAFS_SUKUN) == true }.distinctUntilChanged()

    /** Complete only with all 114 suras and all 6236 ayat, in the text of the Hafs font. */
    suspend fun isSeeded(): Boolean = dao.surahCount() >= 114 && dao.ayahCount() >= 6236 && isReady().first()

    /** Idempotent: REPLACE by stable keys (sura number, "s:a"), so a partial earlier seed is repaired. */
    suspend fun seed(surahs: List<QuranSurahEntity>, ayat: List<QuranAyahEntity>) {
        if (surahs.size == 114) dao.insertSurahs(surahs)
        if (ayat.size == 6236) ayat.chunked(500).forEach { dao.insertAyat(it) }
    }

    private companion object {
        const val LAST_REF = "114:6"
        /** The small head that the Hafs text writes for the sukun, where the older text had a ring. */
        const val HAFS_SUKUN = '\u06E1'
    }
}
