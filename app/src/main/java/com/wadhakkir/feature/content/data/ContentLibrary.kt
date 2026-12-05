package com.wadhakkir.feature.content.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/**
 * Generic content library shared by المنشورات (Posts), حسن الخلق (Good Character) and
 * النية (Intention). Topics are DATA ROWS, not an enum in a Composable, so new categories
 * are added without code changes. Content items are owner-supplied; the app ships the
 * structure + empty states and never fabricates religious content (docs/CONTENT_ACCURACY.md).
 */

/** Which primary section a topic/item belongs to. Stored as a String column. */
enum class ContentSection { POSTS, CHARACTER, INTENTION, PRAYER_LEARNING }

/** The kind of a single content item. */
enum class ContentType { ARTICLE, QURAN_EXPLANATION, HADITH_EXPLANATION, VIDEO }

@Entity(tableName = "content_topic")
data class ContentTopicEntity(
    @PrimaryKey val id: String,   // stable slug, e.g. "death_hereafter"
    val section: String,          // ContentSection.name
    val titleAr: String,
    val sortOrder: Int,
    val enabled: Boolean = true,
)

@Entity(tableName = "content_item")
data class ContentItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val section: String,              // ContentSection.name
    val topicId: String?,             // -> content_topic.id (by convention)
    val type: String,                 // ContentType.name
    val titleAr: String,
    val bodyAr: String? = null,       // article / explanation body (owner-supplied)
    val coverAssetPath: String? = null,
    val authorAr: String? = null,     // scholar / author attribution
    val sourceAr: String? = null,     // source / reference
    val referenceAr: String? = null,  // exact verse / hadith reference when applicable
    val gradeAr: String? = null,      // hadith grade — ONLY if owner supplies it
    val videoAssetPath: String? = null,       // bundled offline asset (ExoPlayer)
    val videoThumbAssetPath: String? = null,
    val videoUrl: String? = null,             // external video reference (e.g. YouTube) — NEVER claimed as bundled/offline
    val publishedAtMs: Long = 0,
    val sortOrder: Int = 0,
    /** Per-item opt-in: may this item be chosen for a general content notification? Independent of
     *  the 100-sentence catalog. Defaults false; the seeder enables articles/intentions only. */
    val notifyEligible: Boolean = false,
) {
    val typeEnum: ContentType get() = runCatching { ContentType.valueOf(type) }.getOrDefault(ContentType.ARTICLE)
}

@Dao
abstract class ContentLibraryDao {
    @Query("SELECT * FROM content_topic WHERE section = :section AND enabled = 1 ORDER BY sortOrder")
    abstract fun observeTopics(section: String): Flow<List<ContentTopicEntity>>

    @Query("SELECT * FROM content_item WHERE section = :section ORDER BY sortOrder, publishedAtMs DESC")
    abstract fun observeItems(section: String): Flow<List<ContentItemEntity>>

    @Query("SELECT * FROM content_item WHERE section = :section AND topicId = :topicId ORDER BY sortOrder, publishedAtMs DESC")
    abstract fun observeItemsByTopic(section: String, topicId: String): Flow<List<ContentItemEntity>>

    @Query("SELECT * FROM content_item WHERE id = :id")
    abstract fun observeItem(id: Long): Flow<ContentItemEntity?>

    @Query("SELECT * FROM content_item WHERE id = :id")
    abstract suspend fun getItem(id: Long): ContentItemEntity?

    @Query("SELECT * FROM content_item WHERE section = :section")
    abstract suspend fun itemsOf(section: String): List<ContentItemEntity>

    /** All items opted-in for general content notifications, across sections. */
    @Query("SELECT * FROM content_item WHERE notifyEligible = 1 ORDER BY section, sortOrder")
    abstract suspend fun notifyEligibleItems(): List<ContentItemEntity>

    /** Items the user can toggle for notifications (text articles in the three content sections). */
    @Query("SELECT * FROM content_item WHERE section IN (:sections) AND type = :type ORDER BY section, sortOrder")
    abstract fun observeNotifiableItems(sections: List<String>, type: String): Flow<List<ContentItemEntity>>

    @Query("UPDATE content_item SET notifyEligible = :eligible WHERE id = :id")
    abstract suspend fun setNotifyEligible(id: Long, eligible: Boolean)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertTopic(topic: ContentTopicEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertItem(item: ContentItemEntity): Long

    /**
     * Upsert every seed topic and item in ONE transaction so a crash mid-seed never leaves a
     * partially written library: either all rows land or none do. Stable ids + REPLACE make it
     * idempotent and duplicate-free, and repair any rows missing from an interrupted attempt.
     */
    @Transaction
    open suspend fun upsertSeed(topics: List<ContentTopicEntity>, items: List<ContentItemEntity>) {
        topics.forEach { upsertTopic(it) }
        items.forEach { upsertItem(it) }
    }
}

/** Repository over the content library. Pure data access; no fabricated content. */
class ContentLibraryRepository(private val dao: ContentLibraryDao) {
    fun topics(section: ContentSection): Flow<List<ContentTopicEntity>> = dao.observeTopics(section.name)
    fun items(section: ContentSection): Flow<List<ContentItemEntity>> = dao.observeItems(section.name)
    fun itemsByTopic(section: ContentSection, topicId: String): Flow<List<ContentItemEntity>> =
        dao.observeItemsByTopic(section.name, topicId)
    fun item(id: Long): Flow<ContentItemEntity?> = dao.observeItem(id)
    suspend fun getItem(id: Long): ContentItemEntity? = dao.getItem(id)
    suspend fun itemsOf(section: ContentSection): List<ContentItemEntity> = dao.itemsOf(section.name)
    suspend fun notifyEligibleItems(): List<ContentItemEntity> = dao.notifyEligibleItems()

    /** Text items (POSTS/INTENTION/CHARACTER articles) the user can toggle for notifications. */
    fun notifiableItems(): Flow<List<ContentItemEntity>> = dao.observeNotifiableItems(
        listOf(ContentSection.POSTS.name, ContentSection.INTENTION.name, ContentSection.CHARACTER.name),
        ContentType.ARTICLE.name,
    )
    suspend fun setNotifyEligible(id: Long, eligible: Boolean) = dao.setNotifyEligible(id, eligible)

    suspend fun addTopic(topic: ContentTopicEntity) = dao.upsertTopic(topic)
    suspend fun addItem(item: ContentItemEntity): Long = dao.upsertItem(item)

    /** Atomic, idempotent seed/repair of owner-supplied topics + items. */
    suspend fun upsertSeed(topics: List<ContentTopicEntity>, items: List<ContentItemEntity>) =
        dao.upsertSeed(topics, items)
}
