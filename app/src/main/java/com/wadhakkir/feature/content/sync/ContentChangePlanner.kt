package com.wadhakkir.feature.content.sync

import com.wadhakkir.core.text.ArabicTextNormalizer
import com.wadhakkir.feature.content.data.ContentAttachmentEntity
import com.wadhakkir.feature.content.data.ContentItemEntity
import com.wadhakkir.feature.content.data.ContentMediaEntity
import com.wadhakkir.feature.content.data.ContentRepostEntity
import com.wadhakkir.feature.content.data.ContentStatus
import com.wadhakkir.feature.content.data.ContentSyncStateEntity
import com.wadhakkir.feature.content.data.ContentTopicEntity
import com.wadhakkir.feature.content.data.ContentWritePlan
import com.wadhakkir.feature.content.data.MediaState
import com.wadhakkir.feature.reminder.domain.DeliveryRecord

/** The payload is malformed, out of order or fails integrity checks: nothing may be applied. */
class InvalidChangeSetException(message: String) : Exception(message)

/** A verified write plan plus the notification keys that just became deliverable. */
data class PlanResult(
    val plan: ContentWritePlan,
    /** New eligible posts and explicit reposts; they feed the deferred notification queue. */
    val freshKeys: List<String>,
    /** Stable post ids hidden or deleted by this change set: their pending queue entries are dropped. */
    val removedPostIds: List<String> = emptyList(),
    /** Cached media files no longer referenced by any remaining media row; deleted after the commit. */
    val obsoleteFiles: List<String> = emptyList(),
)

/**
 * Pure planner: validates one change set and turns it into a single write plan. Validation happens
 * entirely before anything is written, so an invalid or tampered response leaves local data and the
 * manifest revision untouched.
 */
object ContentChangePlanner {
    const val SUPPORTED_SCHEMA = 1

    fun plan(
        set: ChangeSet,
        localRevision: Long,
        existingItems: Map<String, ContentItemEntity>,
        existingTopics: Map<String, ContentTopicEntity>,
        existingMedia: Map<String, ContentMediaEntity>,
        nowMs: Long,
        legacyItems: Map<Long, ContentItemEntity> = emptyMap(),
    ): PlanResult {
        validate(set, localRevision)

        val items = LinkedHashMap<String, ContentItemEntity>()   // remoteId -> working row
        val topics = LinkedHashMap<String, ContentTopicEntity>()
        val reposts = LinkedHashMap<String, ContentRepostEntity>()
        val media = LinkedHashMap<String, ContentMediaEntity>()
        val fresh = LinkedHashSet<String>()
        val removed = LinkedHashSet<String>()
        val deletedPosts = LinkedHashSet<String>()
        val deletedMedia = LinkedHashSet<String>()
        val unfavorite = LinkedHashSet<String>()
        val attachmentPosts = LinkedHashSet<String>()
        val attachments = LinkedHashMap<String, List<ContentAttachmentEntity>>()

        fun current(id: String): ContentItemEntity? = items[id] ?: existingItems[id]

        for (change in set.changes) {
            when (change.entityType) {
                EntityType.POST -> when (change.operation) {
                    Operation.UPSERT -> {
                        val p = change.payload as? RemotePost
                            ?: throw InvalidChangeSetException("post ${change.entityId}: missing payload")
                        requirePost(change, p)
                        if (com.wadhakkir.feature.content.data.RetiredPosts.isRetired(p.postId)) continue
                        // A bundled row (no remote id yet) with the same legacy id is adopted, never duplicated.
                        val before = current(p.postId)
                            ?: p.legacyLocalId?.let { legacyItems[it] }?.takeIf { it.remoteId == null }
                        if (before != null && isStale(before, p.postRevision)) continue
                        // No local row yet: a bundled post's server copy takes the bundled row's own id,
                        // so a seeder that runs after this sync finds the row and never adds a second copy.
                        val row = toItem(p, before).let { r ->
                            if (before == null) r.copy(id = reservedLegacyId(p.legacyLocalId, legacyItems)) else r
                        }
                        items[p.postId] = row
                        attachmentPosts += p.postId
                        attachments[p.postId] = p.attachments.map { a ->
                            ContentAttachmentEntity(
                                postId = p.postId, mediaId = a.mediaId, kind = a.kind, sortOrder = a.sortOrder,
                                isPrimary = a.primary, altText = a.altText, caption = a.caption, transcript = a.transcript,
                                width = a.width, height = a.height, durationSec = a.durationSec, mimeType = a.mime,
                            )
                        }
                        val wasHidden = before == null || before.status == ContentStatus.ARCHIVED
                        if (wasHidden && row.notifyEligible) fresh += p.postId
                    }
                    Operation.TOMBSTONE -> {
                        val tomb = change.payload as? RemoteTombstone
                        // A bundled copy not yet adopted (fresh install) is hidden too and takes the
                        // server id, so neither the seeder nor a later sync can bring it back.
                        val before = current(change.entityId)
                            ?: tomb?.legacyLocalId?.let { legacyItems[it] }?.takeIf { it.remoteId == null }
                                ?.copy(remoteId = change.entityId)
                            ?: continue // nothing local to hide
                        val permanent = (change.payload as? RemoteTombstone)?.isPermanent == true
                        // The tombstone's revision is remembered, so a replayed or cached older upsert
                        // can never bring the post back; only a genuinely newer revision restores it.
                        val revision = maxOf(before.postRevision, change.entityRevision)
                        items[change.entityId] = if (permanent || before.status == ContentStatus.DELETED) {
                            deletedPosts += change.entityId
                            attachmentPosts += change.entityId
                            attachments.remove(change.entityId)
                            unfavorite += setOf(before.stablePostId, change.entityId)
                            before.copy(
                                status = ContentStatus.DELETED, notifyEligible = false, postRevision = revision,
                                // Deleted content is not kept on the device: only the identity remains.
                                titleAr = "", bodyAr = null, authorAr = null, sourceAr = null, referenceAr = null,
                                gradeAr = null, videoUrl = null, thumbnailUrl = null, videoSha256 = null,
                                videoSizeBytes = null, checksum = null,
                            )
                        } else {
                            before.copy(status = ContentStatus.ARCHIVED, notifyEligible = false, postRevision = revision)
                        }
                        val ids = setOf(before.stablePostId, change.entityId)
                        fresh.removeAll { key -> ids.any { key == it || key.startsWith("$it#") } }
                        removed += ids
                    }
                    else -> throw InvalidChangeSetException("post: unknown operation ${change.operation}")
                }
                EntityType.TOPIC -> when (change.operation) {
                    Operation.UPSERT -> {
                        val t = change.payload as? RemoteTopic
                            ?: throw InvalidChangeSetException("topic ${change.entityId}: missing payload")
                        if (t.topicId != change.entityId) throw InvalidChangeSetException("topic id mismatch")
                        topics[t.topicId] = ContentTopicEntity(
                            id = t.topicId,
                            section = unifiedSection(t.section),
                            titleAr = t.title,
                            sortOrder = t.sortOrder,
                            enabled = t.status == ContentStatus.PUBLISHED,
                            currentVersion = t.currentVersion,
                            description = t.description,
                            status = t.status,
                            updatedAtMs = t.updatedAtMs,
                        )
                    }
                    Operation.TOMBSTONE -> {
                        val before = topics[change.entityId] ?: existingTopics[change.entityId] ?: continue
                        topics[change.entityId] = before.copy(
                            enabled = false, status = ContentStatus.ARCHIVED, updatedAtMs = nowMs,
                        )
                    }
                    else -> throw InvalidChangeSetException("topic: unknown operation ${change.operation}")
                }
                EntityType.REPOST -> {
                    if (change.operation != Operation.UPSERT) continue
                    val r = change.payload as? RemoteRepost
                        ?: throw InvalidChangeSetException("repost ${change.entityId}: missing payload")
                    reposts[r.eventId] = ContentRepostEntity(r.eventId, r.postId, r.reason, r.createdAtMs)
                    fresh += DeliveryRecord.keyOf(r.postId, r.eventId)
                }
                EntityType.MEDIA -> {
                    if (change.operation == Operation.TOMBSTONE) {
                        deletedMedia += change.entityId
                        media.remove(change.entityId)
                        continue
                    }
                    if (change.operation != Operation.UPSERT) continue
                    val m = change.payload as? RemoteMedia
                        ?: throw InvalidChangeSetException("media ${change.entityId}: missing payload")
                    val before = media[m.mediaId] ?: existingMedia[m.mediaId]
                    val unchanged = before != null && before.sha256 == m.sha256 && before.url == m.url
                    media[m.mediaId] = ContentMediaEntity(
                        mediaId = m.mediaId, postId = m.postId, kind = m.kind, url = m.url, sha256 = m.sha256,
                        sizeBytes = m.sizeBytes,
                        // Unchanged media is never re-downloaded and keeps its cached file.
                        state = if (unchanged) before!!.state else MediaState.NOT_DOWNLOADED,
                        localPath = if (unchanged) before!!.localPath else null,
                        updatedAtMs = nowMs,
                    )
                }
                else -> Unit // unknown entity types from a newer server are skipped, revision still advances
            }
        }

        // A permanently deleted post takes its media rows with it (the server deletes unshared files).
        val allMedia = existingMedia + media
        allMedia.values.filter { it.postId in deletedPosts }.forEach { deletedMedia += it.mediaId }
        deletedMedia.forEach { media.remove(it) }
        val remainingPaths = allMedia.values.filter { it.mediaId !in deletedMedia }.mapNotNull { it.localPath }.toSet()
        val obsolete = deletedMedia.mapNotNull { existingMedia[it]?.localPath }.filter { it !in remainingPaths }.distinct()

        val plan = ContentWritePlan(
            topics = topics.values.toList(),
            items = items.values.toList(),
            archivedPostIds = emptyList(),
            reposts = reposts.values.toList(),
            attachmentPostIds = attachmentPosts.toList(),
            attachments = attachments.values.flatten(),
            media = media.values.toList(),
            newState = ContentSyncStateEntity(
                id = 1, revision = set.revision, lastCheckedAtMs = nowMs, lastSuccessAtMs = nowMs, lastError = null,
            ),
            deletedMediaIds = deletedMedia.filter { it in existingMedia }.toList(),
            removedFavoriteKeys = unfavorite.toList(),
        )
        return PlanResult(plan, fresh.toList(), removed.toList(), obsolete)
    }

    /**
     * An upsert is ignored when it is older than the local copy, when it does not move past a hidden
     * (archived / unpublished) copy's tombstone revision, and always for a permanently deleted post.
     */
    internal fun isStale(local: ContentItemEntity, incomingRevision: Int): Boolean = when (local.status) {
        ContentStatus.DELETED -> true
        ContentStatus.ARCHIVED -> incomingRevision <= local.postRevision
        else -> incomingRevision < local.postRevision
    }

    private fun validate(set: ChangeSet, localRevision: Long) {
        if (set.schemaVersion != SUPPORTED_SCHEMA) {
            throw InvalidChangeSetException("unsupported schemaVersion ${set.schemaVersion}")
        }
        if (set.since != localRevision) {
            throw InvalidChangeSetException("change set starts at ${set.since}, local revision is $localRevision")
        }
        if (set.revision < localRevision) throw InvalidChangeSetException("revision moved backwards")
        var previous = localRevision
        for (c in set.changes) {
            if (c.revision <= previous) throw InvalidChangeSetException("changes are not strictly ordered at ${c.revision}")
            if (c.revision > set.revision) throw InvalidChangeSetException("change ${c.revision} beyond ${set.revision}")
            previous = c.revision
        }
    }

    private fun requirePost(change: RemoteChange, p: RemotePost) {
        if (p.postId != change.entityId) throw InvalidChangeSetException("post id mismatch ${change.entityId}")
        if (p.postRevision != change.entityRevision) throw InvalidChangeSetException("post ${p.postId}: revision mismatch")
        if (p.title.isBlank()) throw InvalidChangeSetException("post ${p.postId}: empty title")
        if (p.body.isBlank() && p.videoUrl.isNullOrBlank()) throw InvalidChangeSetException("post ${p.postId}: no content")
        val expected = ContentChecksum.postChecksum(p.postId, p.postRevision, p.title, p.body)
        if (!expected.equals(change.checksum, ignoreCase = true)) {
            throw InvalidChangeSetException("post ${p.postId}: checksum mismatch")
        }
    }

    /** One Posts system: the former حسن الخلق / النية sections are topics inside POSTS. */
    fun unifiedSection(section: String): String =
        if (section == "CHARACTER" || section == "INTENTION") "POSTS" else section

    /**
     * The bundled row id a server post may occupy when that row does not exist on this device yet
     * (fresh install, or seeding still running). [legacyItems] holds every existing row with those ids,
     * whatever its state, so an occupied id is never overwritten. 0 = let Room assign an id.
     */
    private fun reservedLegacyId(legacyLocalId: Long?, legacyItems: Map<Long, ContentItemEntity>): Long =
        legacyLocalId?.takeIf { it in ContentItemEntity.LEGACY_SEED_IDS && it !in legacyItems } ?: 0L

    private fun toItem(p: RemotePost, before: ContentItemEntity?): ContentItemEntity = ContentItemEntity(
        id = before?.id ?: 0L,
        section = unifiedSection(p.section),
        topicId = p.topicId,
        type = p.type,
        // The checksum was verified on the raw text; what is stored for display is markup-free.
        titleAr = ArabicTextNormalizer.normalize(p.title),
        bodyAr = ArabicTextNormalizer.normalize(p.body).ifBlank { null },
        coverAssetPath = before?.coverAssetPath,
        authorAr = ArabicTextNormalizer.normalizeOrNull(p.author),
        sourceAr = ArabicTextNormalizer.normalizeOrNull(p.source),
        referenceAr = ArabicTextNormalizer.normalizeOrNull(p.reference),
        gradeAr = ArabicTextNormalizer.normalizeOrNull(p.grade),
        videoAssetPath = before?.videoAssetPath,
        videoThumbAssetPath = before?.videoThumbAssetPath,
        videoUrl = p.videoUrl,
        publishedAtMs = p.publishedAtMs,
        sortOrder = p.sortOrder,
        // The server may switch eligibility off, but never forces a post on over the user's own choice.
        notifyEligible = if (before != null && before.status == ContentStatus.PUBLISHED) {
            before.notifyEligible && p.notificationEligible
        } else {
            p.notificationEligible
        },
        remoteId = p.postId,
        postRevision = p.postRevision,
        checksum = ContentChecksum.postChecksum(p.postId, p.postRevision, p.title, p.body),
        notifyCategory = p.category,
        thumbnailUrl = p.thumbnailUrl,
        expiresAtMs = p.expiresAtMs,
        status = ContentStatus.PUBLISHED,
        videoSha256 = p.videoSha256,
        videoSizeBytes = p.videoSizeBytes,
    )
}
