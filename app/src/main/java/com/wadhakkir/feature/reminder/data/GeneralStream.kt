package com.wadhakkir.feature.reminder.data

import com.wadhakkir.core.notifications.AlertText
import com.wadhakkir.feature.content.data.ContentItemEntity
import com.wadhakkir.feature.content.data.ContentLibraryRepository
import com.wadhakkir.feature.content.data.ContentMediaEntity
import com.wadhakkir.feature.content.data.ContentType
import com.wadhakkir.feature.content.data.LibraryPosts
import com.wadhakkir.feature.content.data.MediaState
import com.wadhakkir.feature.reminder.domain.ContentRotation
import com.wadhakkir.feature.reminder.domain.DeliveryQueue
import com.wadhakkir.feature.reminder.domain.DeliveryRecord
import com.wadhakkir.feature.reminder.domain.PostCycle
import com.wadhakkir.feature.reminder.domain.RotationCandidate
import com.wadhakkir.feature.reminder.domain.RotationCategory
import com.wadhakkir.feature.reminder.domain.RotationSelection
import kotlin.random.Random

/**
 * The GENERAL rotating notification stream.
 *
 * In this release its ONLY source is published, notification-eligible posts from the local Room
 * content library (synced from the content platform; every post has a stable post id). There are no
 * sentence, Quran-ayah, adhkar or prayer-lesson candidates here, whatever older settings say: the
 * legacy sentence catalog and the preferred-ayat list are preserved on the device but never read by
 * this stream. Prayer alerts and morning/evening/sleep adhkar are separate, fixed alarms.
 *
 * Selection is 100% posts: rotation by topic, no repeat inside the recycle cooldown, deferred queue
 * after bulk syncs, history in Room. It never queries the network.
 */
class GeneralStream(
    private val history: NotificationHistoryStore,
    private val content: ContentLibraryRepository,
) {
    /** Published, eligible posts only. The old per-section switches have no screen any more and are not read. */
    suspend fun candidates(nowMs: Long): List<RotationCandidate> = contentCandidates(nowMs)

    /** Explicit editor pools still obey expiry and the deferred delivery gates. */
    suspend fun linked(nowMs: Long, ids: List<String>, day: Long): RotationCandidate? {
        if (ids.isEmpty()) return null
        val pool = DeliveryQueue.applyGates(candidates(nowMs), history.queue())
            .filter { it.notBeforeMs <= nowMs && (it.expiresAtMs == null || it.expiresAtMs > nowMs) }
            .associateBy { it.remoteId }
        val recent = history.history(nowMs).filter { nowMs - it.deliveredAtMs < PostCycle.MIN_REPEAT_MS }.mapTo(HashSet()) { it.postId }
        val eligible = ids.distinct().filter { id -> pool[id]?.let { it.postId !in recent } == true }
        return com.wadhakkir.feature.worship.data.WorshipCatalog.dailyPick(eligible, day)?.let { pool[it] }
    }

    /** The next item to deliver, or null when nothing at all is deliverable. */
    suspend fun next(nowMs: Long, random: Random = Random.Default): RotationSelection? {
        val rotationPrefs = history.prefsOnce().copy(posts = true)
        val queue = history.queue()
        val pool = DeliveryQueue.applyGates(candidates(nowMs), queue)
        // Every eligible post once per cycle; a new cycle starts only when none is left unseen.
        val cycleStart = history.cycleStartMs()
        val pick = PostCycle.select(pool, history.history(nowMs), cycleStart, nowMs, rotationPrefs.toPostsOnlyConfig(), random)
        if (pick != null && pick.cycleStartMs != cycleStart) history.setCycleStartMs(pick.cycleStartMs)
        if (queue.isNotEmpty()) history.saveQueue(DeliveryQueue.prune(queue, nowMs))
        return pick?.selection
    }

    suspend fun recordDelivered(candidate: RotationCandidate, nowMs: Long) {
        history.record(
            DeliveryRecord(
                postId = candidate.postId,
                revision = candidate.revision,
                topicId = candidate.topicId,
                category = candidate.category,
                deliveredAtMs = nowMs,
                repostEventId = candidate.repostEventId,
            ),
        )
    }

    /** After a sync: spread newly published/reposted items over future days instead of a burst. */
    suspend fun enqueueFresh(freshKeys: List<String>, nowMs: Long) {
        if (freshKeys.isEmpty()) return
        val keys = freshKeys.toSet()
        val fresh = candidates(nowMs).filter { it.dedupeKey in keys }
        val planned = DeliveryQueue.plan(fresh, history.queue(), history.history(nowMs), nowMs)
        history.saveQueue(planned)
    }

    /**
     * After a sync hid or deleted posts: drop their pending (deferred) queue entries, including reposts.
     * Delivery HISTORY is deliberately kept, so a post that comes back (restored with a new revision)
     * is still known as already delivered and is not shown again as if it were new.
     */
    suspend fun forget(postIds: Collection<String>) {
        if (postIds.isEmpty()) return
        val queue = history.queue()
        val kept = DeliveryQueue.without(queue, postIds)
        if (kept.size != queue.size) history.saveQueue(kept)
    }

    /** Local delivery facts of one post (all its keys, reposts included), with why it was repeated. */
    suspend fun deliverySummaryOf(postId: String): com.wadhakkir.feature.reminder.domain.PostDeliverySummary {
        val records = history.historyOf(postId)
        val incompleteBefore = history.incompleteBeforeMs()
        return com.wadhakkir.feature.reminder.domain.DeliveryExplanation.summarize(
            records = records,
            config = history.prefsOnce().toPostsOnlyConfig(),
            // Only honest when nothing older could have been dropped.
            historyMayBeTruncated = incompleteBefore != null,
        )
    }

    /** Pending release time of any queued key of this post, if one is waiting. */
    suspend fun pendingReleaseOf(postId: String): Long? =
        history.queue().filterKeys { it == postId || it.startsWith("$postId#") }.values.minOrNull()

    /** Actual share per category over the last 50 deliveries, in percent (diagnostics). */
    suspend fun distribution(): Map<RotationCategory, Double> = ContentRotation.distribution(history.history())

    // --- sources -------------------------------------------------------------------------------

    private suspend fun contentCandidates(nowMs: Long): List<RotationCandidate> {
        val reposts = content.reposts().groupBy { it.postId }.mapValues { (_, v) -> v.maxBy { it.createdAtMs } }
        val media: Map<String, List<ContentMediaEntity>> = content.allMedia().groupBy { it.postId }
        return content.notifyEligibleItems().mapNotNull { item ->
            if (item.expiresAtMs != null && item.expiresAtMs <= nowMs) return@mapNotNull null
            // The names, intentions and quotes are already lines of every notification: not the post of the hour too.
            if (LibraryPosts.isLibraryPost(item.id)) return@mapNotNull null
            val title = item.titleAr.trim()
            val body = shortBody(item)
            if (title.isBlank() || body.isBlank()) return@mapNotNull null
            val postId = item.stablePostId
            val serverId = item.remoteId // reposts and media are keyed by the server id
            val itemMedia = serverId?.let { media[it] }.orEmpty()
            val thumb = itemMedia
                .firstOrNull { it.kind == "THUMBNAIL" && it.state == MediaState.DOWNLOADED }?.localPath
            val uploadedVideo = itemMedia.firstOrNull { it.kind == "VIDEO" }
            val cachedVideo = uploadedVideo?.takeIf { it.state == MediaState.DOWNLOADED }?.localPath
                ?.takeIf { java.io.File(it).isFile }
            // Only uploaded (cached) or bundled videos are playable; external links are never content.
            val videoPath = cachedVideo ?: item.videoAssetPath?.takeIf { it.isNotBlank() }?.let { "asset:///$it" }
            RotationCandidate(
                ref = "CONTENT:${item.id}",
                postId = postId,
                remoteId = serverId,
                revision = item.postRevision,
                topicId = item.topicId,
                // One source, one category: topic rotation does the variety, not a 60/40 category split.
                category = RotationCategory.POST,
                title = title,
                body = body,
                route = "content/${item.id}",
                actionLabel = if (videoPath != null) "مشاهدة" else "قراءة المنشور",
                repostEventId = serverId?.let { reposts[it]?.eventId },
                repostCreatedAtMs = serverId?.let { reposts[it]?.createdAtMs },
                expiresAtMs = item.expiresAtMs,
                hasVideo = videoPath != null || uploadedVideo != null,
                thumbnailPath = thumb,
                sources = listOfNotNull(item.authorAr, item.sourceAr, item.referenceAr, item.gradeAr).filter { it.isNotBlank() }.distinct(),
                fullBody = item.bodyAr?.trim()?.takeIf { it.isNotBlank() } ?: body,
                videoPath = videoPath,
                videoPending = videoPath == null && uploadedVideo != null,
                videoMediaId = uploadedVideo?.mediaId,
                videoDownloading = videoPath == null && uploadedVideo?.state == MediaState.DOWNLOADING,
            )
        }
    }

    private fun shortBody(item: ContentItemEntity): String {
        val raw = item.bodyAr?.takeIf { it.isNotBlank() }
            // A video-only post (title + video, no text) is still a complete post.
            ?: VIDEO_ONLY_BODY.takeIf { item.type == ContentType.VIDEO.name }
            ?: item.sourceAr?.takeIf { it.isNotBlank() }
            ?: item.authorAr?.takeIf { it.isNotBlank() }
            ?: return ""
        return AlertText.summary(raw, MAX_BODY)
    }

    private companion object {
        const val MAX_BODY = 140
        const val VIDEO_ONLY_BODY = "فيديو قصير — اضغط للمشاهدة"
    }
}
