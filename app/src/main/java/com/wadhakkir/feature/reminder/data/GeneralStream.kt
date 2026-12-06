package com.wadhakkir.feature.reminder.data

import com.wadhakkir.feature.azkar.data.AzkarRepository
import com.wadhakkir.feature.content.data.ContentItemEntity
import com.wadhakkir.feature.content.data.ContentLibraryRepository
import com.wadhakkir.feature.content.data.ContentMediaEntity
import com.wadhakkir.feature.content.data.ContentSection
import com.wadhakkir.feature.content.data.ContentType
import com.wadhakkir.feature.content.data.MediaState
import com.wadhakkir.feature.prayer.data.PrayerLearningRepository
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
 * The GENERAL rotating notification stream. It gathers candidates from every offline source and lets
 * [ContentRotation] choose with weighted categories, persistent history, cooldowns and a deferred queue.
 *
 * It never queries the network: remote content reaches it only through Room after a sync.
 * Fixed prayer alerts and morning/evening/sleep adhkar are separate alarms and never pass through here.
 */
class GeneralStream(
    private val history: NotificationHistoryStore,
    private val content: ContentLibraryRepository,
    private val azkar: AzkarRepository,
    private val prayerLearning: PrayerLearningRepository,
    private val reminders: ReminderRepository,
    private val quran: () -> QuranNotificationProvider?,
    private val prefs: ReminderPreferencesRepository,
) {
    suspend fun candidates(nowMs: Long): List<RotationCandidate> {
        val settings = prefs.contentNotificationSettingsOnce()
        val out = ArrayList<RotationCandidate>()
        out += adhkarCandidates()
        out += prayerCandidates()
        out += quranCandidates()
        out += sentenceCandidates()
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

    /** Actual share per category over the last 50 deliveries, in percent (diagnostics). */
    suspend fun distribution(): Map<RotationCategory, Double> = ContentRotation.distribution(history.history())

    // --- sources -------------------------------------------------------------------------------

    private fun adhkarCandidates(): List<RotationCandidate> = azkar.sections().flatMap { section ->
        val category = if (section.id.startsWith("mosque")) RotationCategory.PRAYER else RotationCategory.ADHKAR
        val title = if (category == RotationCategory.PRAYER) "من أذكار المسجد" else "ذكر وتذكير"
        section.items.mapIndexedNotNull { index, item ->
            // Verbatim only: a supplication that does not fit a notification is skipped, never shortened.
            if (item.text.isBlank() || item.text.length > MAX_VERBATIM) return@mapIndexedNotNull null
            RotationCandidate(
                ref = "ADHKAR:${section.id}:$index",
                postId = "adhkar-${section.id}-$index",
                topicId = null,
                category = category,
                title = title,
                body = item.text.trim(),
                route = "adhkar/${section.id}",
                actionLabel = "فتح الأذكار",
            )
        }
    }

    private fun prayerCandidates(): List<RotationCandidate> = prayerLearning.lessons().mapNotNull { lesson ->
        if (lesson.note.isBlank()) return@mapNotNull null
        RotationCandidate(
            ref = "PRAYER_LESSON:${lesson.id}",
            postId = "prayer-lesson-${lesson.id}",
            category = RotationCategory.PRAYER,
            title = lesson.title,
            body = "${lesson.note.trim()} (${lesson.school})",
            route = "prayer_learning/${lesson.id}",
            actionLabel = "تعلّم الصلاة",
        )
    }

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
            val thumb = serverId?.let { media[it] }.orEmpty()
                .firstOrNull { it.kind == "THUMBNAIL" && it.state == MediaState.DOWNLOADED }?.localPath
            RotationCandidate(
                ref = "CONTENT:${item.id}",
                postId = postId,
                revision = item.postRevision,
                topicId = item.topicId,
                category = ContentCategoryMapper.categoryOf(item.section, item.topicId, item.notifyCategory),
                title = title,
                body = body,
                route = "content/${item.id}",
                actionLabel = if (item.typeEnum == ContentType.VIDEO) "مشاهدة" else "مشاهدة المنشور",
                repostEventId = serverId?.let { reposts[it] },
                expiresAtMs = item.expiresAtMs,
                hasVideo = item.typeEnum == ContentType.VIDEO || !item.videoUrl.isNullOrBlank() || !item.videoAssetPath.isNullOrBlank(),
                thumbnailPath = thumb,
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
        const val MAX_VERBATIM = 260
    }
}
