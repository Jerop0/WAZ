package com.wadhakkir.feature.reminder.data

import com.wadhakkir.feature.content.data.ContentItemEntity
import com.wadhakkir.feature.content.data.ContentLibraryRepository
import com.wadhakkir.feature.content.data.ContentMediaEntity
import com.wadhakkir.feature.content.data.ContentSection
import com.wadhakkir.feature.content.data.ContentType
import com.wadhakkir.feature.content.data.MediaState
import com.wadhakkir.feature.quran.data.QuranNotificationProvider
import com.wadhakkir.feature.reminder.domain.ContentCategoryMapper
import com.wadhakkir.feature.reminder.domain.ContentRotation
import com.wadhakkir.feature.reminder.domain.DeliveryQueue
import com.wadhakkir.feature.reminder.domain.DeliveryRecord
import com.wadhakkir.feature.reminder.domain.RotationCandidate
import com.wadhakkir.feature.reminder.domain.RotationCategory
import com.wadhakkir.feature.reminder.domain.RotationSelection
import com.wadhakkir.feature.reminder.domain.SentenceCategory
import kotlinx.coroutines.flow.first
import kotlin.random.Random

/**
 * The GENERAL rotating notification stream. It gathers candidates and lets [ContentRotation] choose
 * with weighted categories (published posts 60% by default), persistent history, cooldowns and a
 * deferred queue.
 *
 * Sources, all local:
 * - Room content items (posts, intentions, good character), synced from the content platform.
 * - Ayat the user explicitly prioritised for reminders (opt-in, bundled Quran text, verbatim).
 * - The legacy 100-sentence catalog, only when the user explicitly enables it.
 *
 * Deliberately NOT sources: raw adhkar (they are recited in the adhkar reader and announced by the
 * contextual morning/evening/sleep alarms) and prayer lessons (shown only with the matching
 * pre-prayer alert). It never queries the network.
 */
class GeneralStream(
    private val history: NotificationHistoryStore,
    private val content: ContentLibraryRepository,
    private val reminders: ReminderRepository,
    private val quran: () -> QuranNotificationProvider?,
    private val prefs: ReminderPreferencesRepository,
) {
    suspend fun candidates(nowMs: Long): List<RotationCandidate> {
        val settings = prefs.contentNotificationSettingsOnce()
        val out = ArrayList<RotationCandidate>()
        out += quranCandidates()
        if (history.prefsOnce().legacySentences) out += sentenceCandidates()
        if (settings.includeContent) out += contentCandidates(settings.enabledTypes(), nowMs)
        return out
    }

    /** The next item to deliver, or null when nothing at all is deliverable. */
    suspend fun next(nowMs: Long, random: Random = Random.Default): RotationSelection? {
        val rotationPrefs = history.prefsOnce()
        val queue = history.queue()
        val pool = DeliveryQueue.applyGates(candidates(nowMs), queue)
        val selection = ContentRotation.select(pool, history.history(), nowMs, rotationPrefs.toConfig(), random)
        if (queue.isNotEmpty()) history.saveQueue(DeliveryQueue.prune(queue, nowMs))
        return selection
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
        val planned = DeliveryQueue.plan(fresh, history.queue(), history.history(), nowMs)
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
        val all = history.history()
        return com.wadhakkir.feature.reminder.domain.DeliveryExplanation.summarize(
            records = all.filter { it.postId == postId },
            config = history.prefsOnce().toConfig(),
            historyCapacity = NotificationHistoryStore.MAX_HISTORY,
            totalHistorySize = all.size,
        )
    }

    /** Pending release time of any queued key of this post, if one is waiting. */
    suspend fun pendingReleaseOf(postId: String): Long? =
        history.queue().filterKeys { it == postId || it.startsWith("$postId#") }.values.minOrNull()

    /** Actual share per category over the last 50 deliveries, in percent (diagnostics). */
    suspend fun distribution(): Map<RotationCategory, Double> = ContentRotation.distribution(history.history())

    // --- sources -------------------------------------------------------------------------------

    private suspend fun quranCandidates(): List<RotationCandidate> =
        quran()?.candidates().orEmpty().map { c ->
            RotationCandidate(
                ref = c.ref,
                postId = c.ref, // "AYAH:surah:ayah" is already stable
                category = RotationCategory.ADHKAR, // remembrance the user explicitly prioritised
                title = c.title,
                body = c.body,
                route = c.route.orEmpty().ifBlank { "daily_quran" },
                actionLabel = "فتح المصحف",
            )
        }

    private suspend fun sentenceCandidates(): List<RotationCandidate> {
        val filter = reminders.settings.first().categoryFilter
        return reminders.eligiblePool(filter).map { s ->
            val intention = s.category == SentenceCategory.INTENTION
            RotationCandidate(
                ref = "SENTENCE:${s.ref}",
                postId = "sentence-${s.ref}",
                category = if (intention) RotationCategory.INTENTION else RotationCategory.HEREAFTER,
                title = if (intention) "تذكير بالنية" else "تذكير بالآخرة",
                body = s.text,
                route = "reminder",
                actionLabel = "فتح",
            )
        }
    }

    private suspend fun contentCandidates(enabledTypes: Set<String>, nowMs: Long): List<RotationCandidate> {
        val reposts = content.reposts().groupBy { it.postId }.mapValues { (_, v) -> v.maxBy { it.createdAtMs }.eventId }
        val media: Map<String, List<ContentMediaEntity>> = content.allMedia().groupBy { it.postId }
        return content.notifyEligibleItems().mapNotNull { item ->
            val type = sourceType(item.section)
            if (type !in enabledTypes) return@mapNotNull null
            if (item.expiresAtMs != null && item.expiresAtMs <= nowMs) return@mapNotNull null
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
                revision = item.postRevision,
                topicId = item.topicId,
                category = ContentCategoryMapper.categoryOf(item.section, item.topicId, item.notifyCategory),
                title = title,
                body = body,
                route = "content/${item.id}",
                actionLabel = if (videoPath != null) "مشاهدة" else "قراءة المنشور",
                repostEventId = serverId?.let { reposts[it] },
                expiresAtMs = item.expiresAtMs,
                hasVideo = videoPath != null || uploadedVideo != null,
                thumbnailPath = thumb,
                fullBody = item.bodyAr?.trim()?.takeIf { it.isNotBlank() } ?: body,
                videoPath = videoPath,
                videoPending = videoPath == null && uploadedVideo != null,
            )
        }
    }

    private fun sourceType(section: String): String = when (section) {
        ContentSection.POSTS.name -> "POST"
        ContentSection.INTENTION.name -> "INTENTION"
        ContentSection.CHARACTER.name -> "CHARACTER"
        else -> section
    }

    private fun shortBody(item: ContentItemEntity): String {
        val raw = item.bodyAr?.takeIf { it.isNotBlank() }
            ?: item.sourceAr?.takeIf { it.isNotBlank() }
            ?: item.authorAr?.takeIf { it.isNotBlank() }
            ?: return ""
        val oneLine = raw.replace(WHITESPACE, " ").trim()
        return if (oneLine.length > MAX_BODY) oneLine.take(MAX_BODY - 1).trimEnd() + "…" else oneLine
    }

    private companion object {
        val WHITESPACE = Regex("\\s+")
        const val MAX_BODY = 140
    }
}
