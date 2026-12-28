package com.wadhakkir.feature.hadith.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import com.wadhakkir.feature.hadith.domain.HadithLibrary
import com.wadhakkir.feature.worship.data.WorshipCatalog
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * One hadith on the phone: the 80 that the owner chose, seeded from the bundled file, or one the dashboard published. The app
 * never writes a hadith, a grade or an explanation of its own.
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
    // --- provenance (v21). Every field is copied from a named source; null means "not available". ---
    /** Stable, source-derived id (e.g. "nawawi40-1"); survives re-seeding and server sync. */
    val hadithKey: String? = null,
    /** Full chain of narration, ONLY when the selected source provides it. Never reconstructed. */
    val isnadAr: String? = null,
    val bookAr: String? = null,
    val chapterAr: String? = null,
    /** Other source references (takhrij), as written by the source. */
    val takhrijAr: String? = null,
    /** Scholar who graded THIS narration; required for a grade to be shown as verified. */
    val graderAr: String? = null,
    /** Exact reference of the grading (book, volume/page or number). */
    val gradingReferenceAr: String? = null,
    /** Narrations sharing a variant group are distinct wordings; never merged. */
    val variantGroupId: String? = null,
    /** VERIFIED only after a reviewer checked text, source, grade and grader against the source. */
    val verificationStatus: String = "UNVERIFIED",
    val verifiedAt: String? = null,
    val reviewer: String? = null,
)

/** The bookmark of a hadith stands beside those of the posts. Its key is its book and number, the same in the app and on the server. */
val HadithEntity.savedKey: String get() = "hadith:$collectionAr:${numberAr ?: id}"

@Dao
abstract class HadithDao {
    @Query("SELECT * FROM hadith ORDER BY id")
    abstract fun observeAll(): Flow<List<HadithEntity>>

    @Query("SELECT * FROM hadith ORDER BY id")
    abstract suspend fun all(): List<HadithEntity>

    @Query("SELECT COUNT(*) FROM hadith WHERE hadithKey LIKE :prefix || '%'")
    abstract suspend fun countKeys(prefix: String): Int

    @Query("DELETE FROM hadith WHERE collectionAr IN (:collections)")
    abstract suspend fun deleteCollections(collections: List<String>): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertAll(entities: List<HadithEntity>)
}

class HadithRepository(private val dao: HadithDao) {
    private val catalog = WorshipCatalog.state

    /** Every hadith of the library, in its order; see [HadithLibrary.visible]. */
    fun observeAll(): Flow<List<HadithEntity>> =
        combine(dao.observeAll(), catalog) { local, remote -> HadithLibrary.visible(local, remote?.hadith) }.distinctUntilChanged()

    /** The same day gives the same hadith. Null only before the first seed. */
    fun ofTheDay(epochDay: Long): Flow<HadithEntity?> = observeAll().map { HadithLibrary.ofTheDay(it, epochDay) }

    suspend fun bundledCount(): Int = dao.countKeys(HadithSeeder.KEY_PREFIX)
    suspend fun removeRetired(): Int = dao.deleteCollections(HadithLibrary.RETIRED.toList())
    suspend fun seed(items: List<HadithEntity>) = dao.insertAll(items)
}
