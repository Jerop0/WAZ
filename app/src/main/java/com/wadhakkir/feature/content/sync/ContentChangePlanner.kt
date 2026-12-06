package com.wadhakkir.feature.content.sync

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

        fun current(id: String): ContentItemEntity? = items[id] ?: existingItems[id]

        for (change in set.changes) {
            when (change.entityType) {
                EntityType.POST -> when (change.operation) {
                    Operation.UPSERT -> {
                        val p = change.payload as? RemotePost
                            ?: throw InvalidChangeSetException("post ${change.entityId}: missing payload")
                        requirePost(change, p)
                        // A bundled row (no remote id yet) with the same legacy id is adopted, never duplicated.
                        val before = current(p.postId)
                            ?: p.legacyLocalId?.let { legacyItems[it] }?.takeIf { it.remoteId == null }
                        if (before != null && p.postRevision < before.postRevision) continue // stale
                        val row = toItem(p, before)
                        items[p.postId] = row
                        val wasHidden = before == null || before.status == ContentStatus.ARCHIVED
                        if (wasHidden && row.notifyEligible) fresh += p.postId
                    }
                    Operation.TOMBSTONE -> {
                        val before = current(change.entityId) ?: continue // nothing local to hide
                        items[change.entityId] = before.copy(status = ContentStatus.ARCHIVED, notifyEligible = false)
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
                            section = t.section,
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

        val plan = ContentWritePlan(
            topics = topics.values.toList(),
            items = items.values.toList(),
            archivedPostIds = emptyList(),
            reposts = reposts.values.toList(),
            media = media.values.toList(),
            newState = ContentSyncStateEntity(
                id = 1, revision = set.revision, lastCheckedAtMs = nowMs, lastSuccessAtMs = nowMs, lastError = null,
            ),
        )
        return PlanResult(plan, fresh.toList())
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

    private fun toItem(p: RemotePost, before: ContentItemEntity?): ContentItemEntity = ContentItemEntity(
        id = before?.id ?: 0L,
        section = p.section,
        topicId = p.topicId,
        type = p.type,
        titleAr = p.title,
        bodyAr = p.body.ifBlank { null },
        coverAssetPath = before?.coverAssetPath,
        authorAr = p.author,
        sourceAr = p.source,
        referenceAr = p.reference,
        gradeAr = p.grade,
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
