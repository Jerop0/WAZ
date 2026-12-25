package com.wadhakkir.feature.content.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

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
    /** Editorial display version of the topic ("1.0", "1.1", "2.0"). Never replaces post revisions. */
    val currentVersion: String? = null,
    val description: String? = null,
    /** PUBLISHED or ARCHIVED (an archived topic is also `enabled = false`). */
    val status: String = ContentStatus.PUBLISHED,
    val updatedAtMs: Long = 0,
)

/**
 * Publication state of a topic or post. Rows are never deleted: an ARCHIVED row keeps its content for
 * restoration; a DELETED row is a durable tombstone (id + last revision, content cleared) so the
 * permanently deleted post can never reappear from an older or replayed payload.
 */
object ContentStatus {
    const val PUBLISHED = "PUBLISHED"
    const val ARCHIVED = "ARCHIVED"
    const val DELETED = "DELETED"
}

@Entity(
    tableName = "content_item",
    // One row per server post (SQLite allows many NULLs: bundled rows not adopted yet). Added in v27.
    indices = [androidx.room.Index(value = ["remoteId"], unique = true)],
)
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
    val videoUrl: String? = null,             // kept for the sync contract; a post with nothing else is never shown
    val publishedAtMs: Long = 0,
    val sortOrder: Int = 0,
    /** Per-item opt-in: may this item be chosen for a general content notification? Independent of
     *  the 100-sentence catalog. Defaults false; the seeder enables articles/intentions only. */
    val notifyEligible: Boolean = false,
    /** Server-assigned stable post id (UUID). Null for bundled rows, whose stable id is `local-<id>`. */
    val remoteId: String? = null,
    /** Per-post revision. A normal edit raises it; it is NOT the topic version or the manifest revision. */
    val postRevision: Int = 1,
    /** SHA-256 verified when the row was synced (see ContentChecksum). */
    val checksum: String? = null,
    /** Rotation category name (ADHKAR / PRAYER / HEREAFTER / WORK_RIZQ / INTENTION) or null to derive it. */
    val notifyCategory: String? = null,
    val thumbnailUrl: String? = null,
    /** Time-sensitive content stops being notification-eligible after this instant. */
    val expiresAtMs: Long? = null,
    val status: String = ContentStatus.PUBLISHED,
    val videoSha256: String? = null,
    val videoSizeBytes: Long? = null,
) {
    /** Identity used by notification history; stable across edits and archiving. */
    val stablePostId: String
        get() = if (remoteId == null || id in LEGACY_SEED_IDS) "local-$id" else remoteId

    /** A post that is only a link to an outside site. It has nothing to show in the app, so it is never listed. */
    val onlyOutsideLink: Boolean
        get() = videoAssetPath.isNullOrBlank() && !videoUrl.isNullOrBlank() && bodyAr.isNullOrBlank()

    companion object {
        /** Ids of the rows the app has always shipped. They keep their notification-history identity
         *  after the server copy is adopted, so already-delivered posts are not delivered again. */
        val LEGACY_SEED_IDS: Set<Long> = (1001L..1014L).toSet() + (1101L..1108L).toSet() + setOf(1301L)
    }

    val typeEnum: ContentType get() = runCatching { ContentType.valueOf(type) }.getOrDefault(ContentType.ARTICLE)
}

/** Single-row sync bookkeeping: the last manifest revision that was fully and atomically applied. */
@Entity(tableName = "content_sync_state")
data class ContentSyncStateEntity(
    @PrimaryKey val id: Int = 1,
    val revision: Long = 0,
    val lastCheckedAtMs: Long = 0,
    val lastSuccessAtMs: Long = 0,
    val lastError: String? = null,
)

/** Explicit repost / re-notify event: the only way an already delivered post becomes deliverable again. */
@Entity(tableName = "content_repost")
data class ContentRepostEntity(
    @PrimaryKey val eventId: String,
    val postId: String,
    val reason: String,
    val createdAtMs: Long,
)

/** Media metadata and local cache state. Video bytes are never part of text sync. */
@Entity(tableName = "content_media")
data class ContentMediaEntity(
    @PrimaryKey val mediaId: String,
    val postId: String,
    val kind: String,          // THUMBNAIL or VIDEO
    val url: String,
    val sha256: String,
    val sizeBytes: Long,
    val state: String,         // NOT_DOWNLOADED, DOWNLOADED, FAILED
    val localPath: String?,
    val updatedAtMs: Long,
)

/** A post the user starred. Keyed by the post's stable id (server id, or "local-N" for bundled posts). */
@Entity(tableName = "post_favorite")
data class PostFavoriteEntity(
    @PrimaryKey val postKey: String,
    val createdAtMs: Long,
)

object MediaState {
    const val NOT_DOWNLOADED = "NOT_DOWNLOADED"
    /** Transfer in progress. Reset to NOT_DOWNLOADED when stopped, paused or interrupted. */
    const val DOWNLOADING = "DOWNLOADING"
    const val DOWNLOADED = "DOWNLOADED"
    const val FAILED = "FAILED"
}

/**
 * One optional image or audio attachment of a post (the existing video path is separate and unchanged).
 * [postId] is the server post id; bytes live in content_media under the same [mediaId].
 */
@Entity(
    tableName = "content_attachment",
    primaryKeys = ["postId", "mediaId"],
    indices = [androidx.room.Index(value = ["postId"])],
)
data class ContentAttachmentEntity(
    val postId: String,
    val mediaId: String,
    /** IMAGE or AUDIO. */
    val kind: String,
    val sortOrder: Int,
    /** The cover item shown on feed cards. */
    val isPrimary: Boolean,
    val altText: String? = null,
    val caption: String? = null,
    val transcript: String? = null,
    val width: Int? = null,
    val height: Int? = null,
    val durationSec: Int? = null,
    val mimeType: String? = null,
)

/** Everything one verified change set writes, applied in a single transaction. */
data class ContentWritePlan(
    val topics: List<ContentTopicEntity>,
    val items: List<ContentItemEntity>,
    val archivedPostIds: List<String>,
    val reposts: List<ContentRepostEntity>,
    val media: List<ContentMediaEntity>,
    val newState: ContentSyncStateEntity,
    /** Media rows to remove (deleted on the server, or belonging to a permanently deleted post). */
    val deletedMediaIds: List<String> = emptyList(),
    /** Favorites of permanently deleted posts, removed in the same transaction. */
    val removedFavoriteKeys: List<String> = emptyList(),
    /** Posts whose attachment list is replaced by [attachments] (an upserted post carries its full list). */
    val attachmentPostIds: List<String> = emptyList(),
    val attachments: List<ContentAttachmentEntity> = emptyList(),
)

@Dao
abstract class ContentLibraryDao {
    @Query("SELECT * FROM content_topic WHERE section = :section AND enabled = 1 ORDER BY sortOrder")
    abstract fun observeTopics(section: String): Flow<List<ContentTopicEntity>>

    @Query("SELECT * FROM content_item WHERE section = :section AND status = 'PUBLISHED' ORDER BY sortOrder, publishedAtMs DESC")
    abstract fun observeItems(section: String): Flow<List<ContentItemEntity>>

    // The unified Posts feed: every educational section in one list, filtered by topic id alone.
    @Query("SELECT * FROM content_topic WHERE section IN (:sections) AND enabled = 1 ORDER BY sortOrder")
    abstract fun observeTopicsIn(sections: List<String>): Flow<List<ContentTopicEntity>>

    @Query("SELECT * FROM content_item WHERE section IN (:sections) AND status = 'PUBLISHED' ORDER BY sortOrder, publishedAtMs DESC")
    abstract fun observeItemsIn(sections: List<String>): Flow<List<ContentItemEntity>>

    @Query("SELECT * FROM content_item WHERE section IN (:sections) AND topicId = :topicId AND status = 'PUBLISHED' ORDER BY sortOrder, publishedAtMs DESC")
    abstract fun observeItemsByTopicIn(sections: List<String>, topicId: String): Flow<List<ContentItemEntity>>

    @Query("SELECT * FROM content_item WHERE section = :section AND topicId = :topicId AND status = 'PUBLISHED' ORDER BY sortOrder, publishedAtMs DESC")
    abstract fun observeItemsByTopic(section: String, topicId: String): Flow<List<ContentItemEntity>>

    @Query("SELECT * FROM content_item WHERE id = :id")
    abstract fun observeItem(id: Long): Flow<ContentItemEntity?>

    @Query("SELECT * FROM content_attachment ORDER BY postId, sortOrder")
    abstract fun observeAttachments(): Flow<List<ContentAttachmentEntity>>

    @Query("SELECT * FROM content_attachment WHERE postId = :postId ORDER BY sortOrder")
    abstract fun observeAttachmentsOf(postId: String): Flow<List<ContentAttachmentEntity>>

    @Query("DELETE FROM content_attachment WHERE postId IN (:postIds)")
    abstract suspend fun deleteAttachmentsOf(postIds: List<String>)

    @androidx.room.Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE)
    abstract suspend fun upsertAttachments(rows: List<ContentAttachmentEntity>)

    @Query("SELECT * FROM content_item WHERE id = :id")
    abstract suspend fun getItem(id: Long): ContentItemEntity?

    @Query("SELECT * FROM content_item WHERE section = :section AND status = 'PUBLISHED'")
    abstract suspend fun itemsOf(section: String): List<ContentItemEntity>

    /** All items opted-in for general content notifications, across sections. */
    @Query("SELECT * FROM content_item WHERE notifyEligible = 1 AND status = 'PUBLISHED' ORDER BY section, sortOrder")
    abstract suspend fun notifyEligibleItems(): List<ContentItemEntity>

    /** Items the user can toggle for notifications (articles and videos in the three content sections). */
    @Query("SELECT * FROM content_item WHERE section IN (:sections) AND type IN (:types) AND status = 'PUBLISHED' ORDER BY section, sortOrder")
    abstract fun observeNotifiableItems(sections: List<String>, types: List<String>): Flow<List<ContentItemEntity>>

    @Query("UPDATE content_item SET notifyEligible = :eligible WHERE id = :id")
    abstract suspend fun setNotifyEligible(id: Long, eligible: Boolean)

    @Query("SELECT * FROM content_item WHERE remoteId IN (:ids)")
    abstract suspend fun itemsByRemoteIds(ids: List<String>): List<ContentItemEntity>

    /** Rows with these ids in ANY status (archived and deleted tombstones included). */
    @Query("SELECT * FROM content_item WHERE id IN (:ids)")
    abstract suspend fun itemsByIdsAnyStatus(ids: List<Long>): List<ContentItemEntity>

    /** Rows with these bundled ids in any state; the sync planner adopts only those without a server id. */
    @Query("SELECT * FROM content_item WHERE id IN (:ids)")
    abstract suspend fun legacyItemsByIds(ids: List<Long>): List<ContentItemEntity>

    @Query("SELECT id FROM content_topic")
    abstract suspend fun topicIds(): List<String>

    @Query("SELECT * FROM content_topic")
    abstract suspend fun allTopics(): List<ContentTopicEntity>

    @Query("SELECT * FROM content_sync_state WHERE id = 1")
    abstract suspend fun syncState(): ContentSyncStateEntity?

    @Query("SELECT * FROM content_repost ORDER BY createdAtMs")
    abstract suspend fun reposts(): List<ContentRepostEntity>

    @Query("SELECT * FROM content_media WHERE postId = :postId")
    abstract suspend fun mediaOf(postId: String): List<ContentMediaEntity>

    @Query("SELECT * FROM content_media WHERE mediaId = :mediaId")
    abstract suspend fun media(mediaId: String): ContentMediaEntity?

    @Query("SELECT * FROM content_media")
    abstract suspend fun allMedia(): List<ContentMediaEntity>

    @Query("SELECT * FROM content_media")
    abstract fun observeMedia(): Flow<List<ContentMediaEntity>>

    @Query("SELECT * FROM content_item")
    abstract suspend fun allItems(): List<ContentItemEntity>

    @Query("UPDATE content_media SET state = :state, localPath = :localPath, updatedAtMs = :now WHERE mediaId = :mediaId")
    abstract suspend fun setMediaState(mediaId: String, state: String, localPath: String?, now: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertSyncState(state: ContentSyncStateEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertRepost(event: ContentRepostEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertMedia(media: ContentMediaEntity)

    @Query("DELETE FROM content_media WHERE mediaId IN (:ids)")
    abstract suspend fun deleteMedia(ids: List<String>)

    @Query("SELECT postKey FROM post_favorite")
    abstract fun observeFavoriteKeys(): Flow<List<String>>

    @Query("SELECT COUNT(*) FROM post_favorite WHERE postKey = :key")
    abstract suspend fun favoriteCount(key: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertFavorite(f: PostFavoriteEntity)

    @Query("DELETE FROM post_favorite WHERE postKey IN (:keys)")
    abstract suspend fun deleteFavorites(keys: List<String>)

    /** Published posts of the same topic, for "منشورات ذات صلة" (never archived or deleted ones). */
    @Query(
        "SELECT * FROM content_item WHERE topicId = :topicId AND id != :excludeId AND status = 'PUBLISHED' " +
            "ORDER BY sortOrder, publishedAtMs DESC LIMIT :limit",
    )
    abstract fun observeRelated(topicId: String, excludeId: Long, limit: Int): Flow<List<ContentItemEntity>>

    /** Tombstone: keep the row (history, deep links) but hide it and remove it from notifications. */
    @Query("UPDATE content_item SET status = 'ARCHIVED', notifyEligible = 0 WHERE remoteId = :remoteId")
    abstract suspend fun archiveByRemoteId(remoteId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertTopic(topic: ContentTopicEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertItem(item: ContentItemEntity): Long

    /**
     * Apply one verified change set atomically. Any exception rolls the whole transaction back, so
     * the stored manifest revision only ever advances together with the rows it describes.
     */
    @Transaction
    open suspend fun applyWritePlan(plan: ContentWritePlan) {
        plan.topics.forEach { upsertTopic(it) }
        plan.items.forEach { upsertItem(it) }
        plan.archivedPostIds.forEach { archiveByRemoteId(it) }
        plan.reposts.forEach { upsertRepost(it) }
        plan.media.forEach { upsertMedia(it) }
        plan.deletedMediaIds.chunked(500).forEach { deleteMedia(it) }
        plan.removedFavoriteKeys.chunked(500).forEach { deleteFavorites(it) }
        plan.attachmentPostIds.chunked(500).forEach { deleteAttachmentsOf(it) }
        if (plan.attachments.isNotEmpty()) upsertAttachments(plan.attachments)
        upsertSyncState(plan.newState)
    }

    /**
     * Upsert every seed topic and item in ONE transaction so a crash mid-seed never leaves a
     * partially written library: either all rows land or none do. Stable ids + REPLACE make it
     * idempotent and duplicate-free, and repair any rows missing from an interrupted attempt.
     */
    @Transaction
    open suspend fun upsertSeed(topics: List<ContentTopicEntity>, items: List<ContentItemEntity>) {
        // A topic that the content platform has already versioned keeps its remote state.
        val existing = allTopics().associateBy { it.id }
        topics.forEach { seeded ->
            val current = existing[seeded.id]
            upsertTopic(if (current != null && (current.currentVersion != null || current.updatedAtMs > 0)) current else seeded)
        }
        // A bundled row the content platform has taken over (remoteId set) or hidden (archived /
        // permanently deleted) is owned by the server now: re-seeding must never resurrect it.
        val current = items.map { it.id }.chunked(500).flatMap { itemsByIdsAnyStatus(it) }.associateBy { it.id }
        items.forEach { seeded ->
            val row = current[seeded.id]
            if (row == null || (row.remoteId == null && row.status == ContentStatus.PUBLISHED)) upsertItem(seeded)
        }
    }
}

/** Repository over the content library. Pure data access; no fabricated content. */
class ContentLibraryRepository(private val dao: ContentLibraryDao) {
    fun topics(section: ContentSection): Flow<List<ContentTopicEntity>> = dao.observeTopics(section.name)
    fun items(section: ContentSection): Flow<List<ContentItemEntity>> = dao.observeItems(section.name)
    fun itemsByTopic(section: ContentSection, topicId: String): Flow<List<ContentItemEntity>> =
        dao.observeItemsByTopic(section.name, topicId)
    /** Topics of several sections, in section order (as given) then each section's own order. */
    fun topicsIn(sections: List<ContentSection>): Flow<List<ContentTopicEntity>> =
        dao.observeTopicsIn(sections.map { it.name }).map { UnifiedFeed.orderTopics(it, sections) }
    fun itemsIn(sections: List<ContentSection>): Flow<List<ContentItemEntity>> =
        dao.observeItemsIn(sections.map { it.name }).map { rows -> UnifiedFeed.orderItems(rows.filterNot { it.onlyOutsideLink }, sections) }
    fun itemsByTopicIn(sections: List<ContentSection>, topicId: String): Flow<List<ContentItemEntity>> =
        dao.observeItemsByTopicIn(sections.map { it.name }, topicId).map { rows -> rows.filterNot { it.onlyOutsideLink } }
    fun item(id: Long): Flow<ContentItemEntity?> = dao.observeItem(id)
    suspend fun getItem(id: Long): ContentItemEntity? = dao.getItem(id)
    suspend fun itemsOf(section: ContentSection): List<ContentItemEntity> = dao.itemsOf(section.name)
    suspend fun notifyEligibleItems(): List<ContentItemEntity> = dao.notifyEligibleItems().filterNot { it.onlyOutsideLink }

    /** Posts (POSTS/INTENTION/CHARACTER articles and videos) the user can toggle for notifications. */
    fun notifiableItems(): Flow<List<ContentItemEntity>> = dao.observeNotifiableItems(
        listOf(ContentSection.POSTS.name, ContentSection.INTENTION.name, ContentSection.CHARACTER.name),
        listOf(ContentType.ARTICLE.name, ContentType.VIDEO.name),
    )
    suspend fun setNotifyEligible(id: Long, eligible: Boolean) = dao.setNotifyEligible(id, eligible)

    suspend fun itemsByRemoteIds(ids: List<String>): List<ContentItemEntity> =
        if (ids.isEmpty()) emptyList() else ids.chunked(500).flatMap { dao.itemsByRemoteIds(it) }
    /** Ids present locally in any status, for seed repair decisions. */
    suspend fun existingIds(ids: List<Long>): Set<Long> =
        if (ids.isEmpty()) emptySet() else ids.chunked(500).flatMap { dao.itemsByIdsAnyStatus(it) }.map { it.id }.toSet()
    suspend fun legacyItems(ids: List<Long>): List<ContentItemEntity> =
        if (ids.isEmpty()) emptyList() else dao.legacyItemsByIds(ids)
    suspend fun topicIds(): Set<String> = dao.topicIds().toSet()
    suspend fun allTopics(): List<ContentTopicEntity> = dao.allTopics()
    suspend fun syncState(): ContentSyncStateEntity = dao.syncState() ?: ContentSyncStateEntity()
    suspend fun recordSyncAttempt(state: ContentSyncStateEntity) = dao.upsertSyncState(state)
    suspend fun reposts(): List<ContentRepostEntity> = dao.reposts()
    suspend fun mediaOf(postId: String): List<ContentMediaEntity> = dao.mediaOf(postId)
    suspend fun media(mediaId: String): ContentMediaEntity? = dao.media(mediaId)
    suspend fun allMedia(): List<ContentMediaEntity> = dao.allMedia()
    fun observeMedia(): Flow<List<ContentMediaEntity>> = dao.observeMedia()
    fun observeAttachments(): Flow<List<ContentAttachmentEntity>> = dao.observeAttachments()
    fun observeAttachmentsOf(serverPostId: String): Flow<List<ContentAttachmentEntity>> = dao.observeAttachmentsOf(serverPostId)

    fun favoriteKeys(): Flow<Set<String>> = dao.observeFavoriteKeys().map { it.toSet() }

    /** Star / unstar a post. Never schedules a notification. Returns true when now a favorite. */
    suspend fun toggleFavorite(postKey: String, nowMs: Long = System.currentTimeMillis()): Boolean =
        if (dao.favoriteCount(postKey) > 0) {
            dao.deleteFavorites(listOf(postKey)); false
        } else {
            dao.insertFavorite(PostFavoriteEntity(postKey, nowMs)); true
        }

    fun related(item: ContentItemEntity, limit: Int = 5): Flow<List<ContentItemEntity>> =
        item.topicId?.let { topic -> dao.observeRelated(topic, item.id, limit).map { rows -> rows.filterNot { it.onlyOutsideLink } } } ?: kotlinx.coroutines.flow.flowOf(emptyList())

    /** Rewrites stored items whose text still carries markup. Wording is unchanged. Returns rows changed. */
    suspend fun normalizeStoredText(): Int {
        val n = com.wadhakkir.core.text.ArabicTextNormalizer
        var changed = 0
        for (item in dao.allItems()) {
            val clean = item.copy(
                titleAr = n.normalize(item.titleAr),
                bodyAr = n.normalizeOrNull(item.bodyAr),
                authorAr = n.normalizeOrNull(item.authorAr),
                sourceAr = n.normalizeOrNull(item.sourceAr),
                referenceAr = n.normalizeOrNull(item.referenceAr),
                gradeAr = n.normalizeOrNull(item.gradeAr),
            )
            if (clean != item) { dao.upsertItem(clean); changed++ }
        }
        return changed
    }
    suspend fun setMediaState(mediaId: String, state: String, localPath: String?, now: Long) =
        dao.setMediaState(mediaId, state, localPath, now)
    suspend fun applyWritePlan(plan: ContentWritePlan) = dao.applyWritePlan(plan)

    suspend fun addTopic(topic: ContentTopicEntity) = dao.upsertTopic(topic)
    suspend fun addItem(item: ContentItemEntity): Long = dao.upsertItem(item)

    /** Atomic, idempotent seed/repair of owner-supplied topics + items. */
    suspend fun upsertSeed(topics: List<ContentTopicEntity>, items: List<ContentItemEntity>) =
        dao.upsertSeed(topics, items)
}

/**
 * One Posts feed over every educational section (المنشورات, حسن الخلق, النية). Pure ordering helpers so
 * the merged feed is deterministic: sections in the given order, then each section's own sort order.
 */
object UnifiedFeed {
    /** The dashboard's section «الاستعداد لرمضان»: its posts are read there and are not scattered among the others. */
    const val RAMADAN_TOPIC = "ramadan_prep"

    fun withoutRamadan(items: List<ContentItemEntity>): List<ContentItemEntity> = items.filter { it.topicId != RAMADAN_TOPIC }

    /** The sections the unified المنشورات feed shows. */
    val POSTS_FEED: List<ContentSection> = listOf(ContentSection.POSTS, ContentSection.CHARACTER, ContentSection.INTENTION)

    fun orderTopics(topics: List<ContentTopicEntity>, sections: List<ContentSection>): List<ContentTopicEntity> {
        val rank = sections.withIndex().associate { (i, s) -> s.name to i }
        return topics.sortedWith(compareBy<ContentTopicEntity> { rank[it.section] ?: Int.MAX_VALUE }.thenBy { it.sortOrder })
    }

    fun orderItems(items: List<ContentItemEntity>, sections: List<ContentSection>): List<ContentItemEntity> {
        val rank = sections.withIndex().associate { (i, s) -> s.name to i }
        return items.sortedWith(
            compareBy<ContentItemEntity> { rank[it.section] ?: Int.MAX_VALUE }.thenBy { it.sortOrder }.thenByDescending { it.publishedAtMs },
        )
    }
}
