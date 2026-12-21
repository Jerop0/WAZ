package com.wadhakkir.feature.hadith.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import com.wadhakkir.feature.worship.data.WorshipCatalog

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
    val verificationStatus: String = HadithVerification.UNVERIFIED,
    val verifiedAt: String? = null,
    val reviewer: String? = null,
)

object HadithVerification {
    const val UNVERIFIED = "UNVERIFIED"
    const val VERIFIED = "VERIFIED"
}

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
    private val catalog = WorshipCatalog.state
    fun observeCount(): Flow<Int> = combine(dao.observeCount(), catalog) { count, remote ->
        remote?.hadith?.size ?: count
    }
    fun page(limit: Int, offset: Int): Flow<List<HadithEntity>> =
        combine(dao.observePage(limit, offset), catalog) { local, remote ->
            remote?.hadith?.drop(offset)?.take(limit) ?: local
        }
    fun search(q: String): Flow<List<HadithEntity>> = combine(dao.search(q), catalog) { local, remote ->
        remote?.hadith?.filter { h ->
            listOfNotNull(h.collectionAr, h.textAr, h.narratorAr, h.sourceAr, h.numberAr, h.gradeAr)
                .any { it.contains(q.trim(), ignoreCase = true) }
        } ?: local
    }
    fun observe(id: Long): Flow<HadithEntity?> = combine(dao.observe(id), catalog) { local, remote ->
        if (remote == null) local else remote.hadith.firstOrNull { it.id == id }
    }
    suspend fun count(): Int = catalog.value?.hadith?.size ?: dao.count()

    /** Rewrites rows whose text still carries markup (see ArabicTextNormalizer). Returns rows changed. */
    suspend fun normalizeStoredText(): Int {
        val n = com.wadhakkir.core.text.ArabicTextNormalizer
        var changed = 0
        for (h in dao.all()) {
            val clean = h.copy(
                textAr = n.normalize(h.textAr),
                narratorAr = n.normalizeOrNull(h.narratorAr),
                sourceAr = n.normalizeOrNull(h.sourceAr),
                gradeAr = n.normalizeOrNull(h.gradeAr),
            )
            if (clean != h) { dao.insert(clean); changed++ }
        }
        return changed
    }

    /** Deterministic daily hadith: same day -> same hadith. Null when none seeded. */
    suspend fun hadithForDay(epochDay: Long): HadithEntity? {
        val all = catalog.value?.hadith ?: dao.all()
        if (all.isEmpty()) return null
        return all[Math.floorMod(epochDay, all.size.toLong()).toInt()]
    }

    /** Owner-side seeding entry point (called once the licensed dataset is bundled). */
    suspend fun seedIfEmpty(items: List<HadithEntity>) {
        if (dao.count() == 0 && items.isNotEmpty()) dao.insertAll(items)
    }
}
