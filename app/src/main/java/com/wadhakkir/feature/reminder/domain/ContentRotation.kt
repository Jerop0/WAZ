package com.wadhakkir.feature.reminder.domain

import kotlin.random.Random

/**
 * Primary category of an item in the GENERAL rotating notification stream.
 *
 * Fixed prayer alerts, morning/evening adhkar and sleep adhkar are independent alarms and never
 * pass through this stream. This enum only classifies the rotating reminders.
 *
 * [POST] is the editorial-post SOURCE (any published post from the content platform), independent
 * of the post's own subject topic, which stays in [RotationCandidate.topicId]. [ADHKAR] no longer
 * carries raw supplications: the adhkar reader is where they are recited; here it only holds
 * remembrance content the user explicitly chose (e.g. preferred ayat).
 */
enum class RotationCategory(val labelAr: String) {
    POST("المنشورات"),
    ADHKAR("الذكر والتذكّر"),
    PRAYER("الصلاة"),
    HEREAFTER("الموت والآخرة"),
    WORK_RIZQ("العمل والرزق"),
    INTENTION("النية");

    companion object {
        fun parse(value: String?): RotationCategory? =
            entries.firstOrNull { it.name.equals(value?.trim(), ignoreCase = true) }
    }
}

/** One deliverable item of the general stream, from any source (adhkar, post, sentence, intention). */
data class RotationCandidate(
    /** Unique reference of the source row; used only for diagnostics. */
    val ref: String,
    /** Stable post identity. An edit keeps it; a repost keeps it and adds [repostEventId]. */
    val postId: String,
    val revision: Int = 1,
    val topicId: String? = null,
    val category: RotationCategory,
    val title: String,
    val body: String,
    /** In-app route opened when the reminder is tapped. */
    val route: String,
    val actionLabel: String = "فتح",
    /** Latest explicit repost/re-notify event for this post, if any. */
    val repostEventId: String? = null,
    /** Server creation time of [repostEventId]; immediate delivery ignores events older than its window. */
    val repostCreatedAtMs: Long? = null,
    /** Deferred-queue gate: not deliverable before this time (0 = no gate). */
    val notBeforeMs: Long = 0L,
    /** Time-sensitive content stops being deliverable after this time (null = evergreen). */
    val expiresAtMs: Long? = null,
    val hasVideo: Boolean = false,
    /** Absolute path of an already cached thumbnail; never a remote URL. */
    val thumbnailPath: String? = null,
    /** Complete text of the post ([body] is only the preview). */
    val fullBody: String = body,
    /** Author, book and number as the post gives them. */
    val sources: List<String> = emptyList(),
    /** Playable LOCAL video: an app-private file path or an `asset:///` URI. Never a remote URL. */
    val videoPath: String? = null,
    /** The post has an uploaded video that is not cached on the device yet. */
    val videoPending: Boolean = false,
    /** Media id of the uploaded video (for a "download now" action); never a URL. */
    val videoMediaId: String? = null,
    /** The pending video is being downloaded right now. */
    val videoDownloading: Boolean = false,
    val remoteId: String? = null,
) {
    val dedupeKey: String get() = DeliveryRecord.keyOf(postId, repostEventId)
}

/** A delivered item as persisted locally. History never leaves the device. */
data class DeliveryRecord(
    val postId: String,
    val revision: Int,
    val topicId: String?,
    val category: RotationCategory,
    val deliveredAtMs: Long,
    val repostEventId: String?,
) {
    val dedupeKey: String get() = keyOf(postId, repostEventId)

    companion object {
        /**
         * A plain edit keeps the same key (so it is NOT delivered again); an explicit repost carries
         * a new event id and therefore a new key.
         */
        fun keyOf(postId: String, repostEventId: String?): String =
            if (repostEventId.isNullOrBlank()) postId else "$postId#$repostEventId"
    }
}

data class RotationConfig(
    val weights: Map<RotationCategory, Int> = DEFAULT_WEIGHTS,
    val enabled: Set<RotationCategory> = RotationCategory.entries.toSet(),
    /** Hard ceiling for standalone intention messages within the rolling window. */
    val maxIntentionShare: Double = 0.05,
    /** Rolling window (number of most recent deliveries) the shares are measured over. */
    val window: Int = 50,
    /** Do not deliver another item of the same topic within this period. */
    val topicCooldownMs: Long = 6 * HOUR_MS,
    /** A delivered item may be recycled only after this long. */
    val recycleCooldownMs: Long = 14 * DAY_MS,
    /** Max consecutive deliveries of the dominant [POST] category when another is available. */
    val runLimitPost: Int = 3,
    val runLimitOther: Int = 1,
) {
    companion object {
        const val HOUR_MS = 60 * 60 * 1000L
        const val DAY_MS = 24 * HOUR_MS
        /**
         * Approved default: published posts are 60% of the general stream over a rolling window;
         * the remaining 40% is contextual reminders. Standalone intentions are additionally
         * hard-capped by [maxIntentionShare]. These are shares, never a daily quota.
         */
        val DEFAULT_WEIGHTS: Map<RotationCategory, Int> = mapOf(
            RotationCategory.POST to 60,
            RotationCategory.HEREAFTER to 12,
            RotationCategory.WORK_RIZQ to 12,
            RotationCategory.ADHKAR to 6,
            RotationCategory.PRAYER to 5,
            RotationCategory.INTENTION to 5,
        )
    }
}

data class RotationSelection(
    val candidate: RotationCandidate,
    /** True when the unseen pool was exhausted and an older item was recycled. */
    val recycled: Boolean,
    /** The best-scoring category when it had nothing eligible and another was used instead. */
    val fellBackFrom: RotationCategory?,
)

/**
 * Weighted category rotation over a rolling delivery history. Pure and deterministic given a
 * [Random]; it never invents content, it only chooses among the candidates it is given.
 *
 * Rules, in order:
 * 1. Candidates must be enabled, released from the deferred queue, unexpired and not blocked by a
 *    topic cooldown.
 * 2. Unseen items (by post id + repost event) are always preferred; a category is recycled only when
 *    no enabled category has anything unseen, and then only items older than the recycle cooldown.
 * 3. The category is chosen by largest deficit against its target share in the last N deliveries,
 *    standalone intentions are hard-capped, and category runs are limited.
 * 4. If the best category has nothing eligible, the next one is used (reported as a fallback).
 */
object ContentRotation {

    fun select(
        candidates: List<RotationCandidate>,
        history: List<DeliveryRecord>,
        nowMs: Long,
        config: RotationConfig = RotationConfig(),
        random: Random = Random.Default,
    ): RotationSelection? {
        selectWith(candidates, history, nowMs, config, random, config.topicCooldownMs)?.let { return it }
        // Every candidate was blocked only by the topic cooldown: relax it rather than go silent.
        selectWith(candidates, history, nowMs, config, random, 0L)?.let { return it }
        // Nothing unseen and nothing past the recycle cooldown: stay silent. A short "last resort"
        // repeat would silently bypass the cooldown and make the same post appear again and again.
        return null
    }

    private fun selectWith(
        candidates: List<RotationCandidate>,
        history: List<DeliveryRecord>,
        nowMs: Long,
        config: RotationConfig,
        random: Random,
        topicCooldownMs: Long,
    ): RotationSelection? {
        val live = candidates.filter {
            it.category in config.enabled &&
                it.notBeforeMs <= nowMs &&
                (it.expiresAtMs == null || it.expiresAtMs > nowMs)
        }
        if (live.isEmpty()) return null

        val lastDelivered: Map<String, Long> = history
            .groupBy { it.dedupeKey }
            .mapValues { (_, v) -> v.maxOf { it.deliveredAtMs } }
        val lastEntry = history.firstOrNull()
        val blockedTopics: Set<String> = if (topicCooldownMs <= 0L) emptySet() else
            history.filter { nowMs - it.deliveredAtMs < topicCooldownMs }.mapNotNull { it.topicId }.toSet()

        fun topicOk(c: RotationCandidate) = c.topicId == null || c.topicId !in blockedTopics

        val ordered = orderCategories(live.map { it.category }.toSet(), history, config, random)
        if (ordered.isEmpty()) return null
        val best = ordered.first()

        // Pass 1: unseen only.
        for (cat in ordered) {
            val pool = live.filter { it.category == cat && it.dedupeKey !in lastDelivered && topicOk(it) }
            pickFrom(pool, lastEntry, random)?.let {
                return RotationSelection(it, recycled = false, fellBackFrom = best.takeIf { b -> b != cat })
            }
        }
        // Pass 2: every enabled category's unseen pool is exhausted - recycle old items, randomized.
        for (cat in ordered) {
            val pool = live.filter {
                val seenAt = lastDelivered[it.dedupeKey]
                it.category == cat && seenAt != null &&
                    nowMs - seenAt >= config.recycleCooldownMs &&
                    it.dedupeKey != lastEntry?.dedupeKey &&
                    topicOk(it)
            }
            pickFrom(pool, lastEntry, random)?.let {
                return RotationSelection(it, recycled = true, fellBackFrom = best.takeIf { b -> b != cat })
            }
        }
        return null
    }

    /** Prefer a different topic than the previous delivery, then pick at random. */
    private fun pickFrom(pool: List<RotationCandidate>, last: DeliveryRecord?, random: Random): RotationCandidate? {
        if (pool.isEmpty()) return null
        val differentTopic = pool.filter { it.topicId == null || it.topicId != last?.topicId }
        val finalPool = differentTopic.ifEmpty { pool }
        return finalPool[random.nextInt(finalPool.size)]
    }

    /** Categories that have at least one live candidate, best first. */
    internal fun orderCategories(
        available: Set<RotationCategory>,
        history: List<DeliveryRecord>,
        config: RotationConfig,
        random: Random,
    ): List<RotationCategory> {
        val recent = history.take(config.window)
        val total = recent.size
        val counts = recent.groupingBy { it.category }.eachCount()

        val intentionWeightCap = (config.maxIntentionShare * 100).toInt()
        val weights = available.associateWith { cat ->
            val w = (config.weights[cat] ?: 0).coerceAtLeast(0)
            if (cat == RotationCategory.INTENTION) minOf(w, intentionWeightCap) else w
        }
        // A category with zero weight is never chosen on its own (it only exists as a candidate).
        val sumW = weights.values.sum().takeIf { it > 0 } ?: return emptyList()

        val eligible = available.filter { cat ->
            if ((weights[cat] ?: 0) <= 0) return@filter false
            if (cat != RotationCategory.INTENTION) return@filter true
            // Hard cap: this delivery must not push intentions above the maximum share.
            val after = (counts[cat] ?: 0) + 1
            after.toDouble() / (total + 1) <= config.maxIntentionShare + 1e-9
        }

        val scored = eligible.map { cat ->
            val target = (weights.getValue(cat).toDouble() / sumW) * (total + 1)
            Triple(cat, target - (counts[cat] ?: 0), random.nextDouble())
        }.sortedWith(compareByDescending<Triple<RotationCategory, Double, Double>> { it.second }.thenBy { it.third })
            .map { it.first }

        // Limit runs: push a category to the end if it already filled its run allowance.
        val runCat = recent.firstOrNull()?.category
        if (runCat != null && scored.size > 1) {
            val run = recent.takeWhile { it.category == runCat }.size
            val limit = if (runCat == RotationCategory.POST) config.runLimitPost else config.runLimitOther
            if (run >= limit) return scored.filter { it != runCat } + scored.filter { it == runCat }
        }
        return scored
    }

    /** Actual share per category over the last [window] deliveries (diagnostics). */
    fun distribution(history: List<DeliveryRecord>, window: Int = 50): Map<RotationCategory, Double> {
        val recent = history.take(window)
        if (recent.isEmpty()) return RotationCategory.entries.associateWith { 0.0 }
        val counts = recent.groupingBy { it.category }.eachCount()
        return RotationCategory.entries.associateWith { (counts[it] ?: 0) * 100.0 / recent.size }
    }
}

/**
 * Persistent deferred queue: when many items become available at once (for example after a content
 * sync), only a small number are released per day; the rest receive a future `notBefore` gate.
 * Time-sensitive items are never gated past their expiry.
 */
object DeliveryQueue {
    private const val DAY_MS = RotationConfig.DAY_MS

    /**
     * Assign release times to [fresh] candidates that are neither delivered nor already queued.
     * Returns the full updated `dedupeKey -> notBeforeMs` map.
     */
    fun plan(
        fresh: List<RotationCandidate>,
        existing: Map<String, Long>,
        history: List<DeliveryRecord>,
        nowMs: Long,
        perDayBudget: Int = 3,
    ): Map<String, Long> {
        val seen = history.map { it.dedupeKey }.toSet()
        val toPlan = fresh
            // An explicit repost is never deferred: it is what the editor asked to send now.
            .filter { it.repostEventId == null }
            .filter { it.dedupeKey !in seen && it.dedupeKey !in existing }
            .distinctBy { it.dedupeKey }
            // Time-sensitive first (soonest expiry first), then stable order.
            .sortedWith(compareBy<RotationCandidate> { it.expiresAtMs ?: Long.MAX_VALUE }.thenBy { it.dedupeKey })
        val result = existing.toMutableMap()
        val budget = perDayBudget.coerceAtLeast(1)
        toPlan.forEachIndexed { index, c ->
            val dayOffset = index / budget
            var release = if (dayOffset == 0) nowMs else nowMs + dayOffset * DAY_MS
            val expiry = c.expiresAtMs
            if (expiry != null && release >= expiry) release = nowMs // never defer past validity
            result[c.dedupeKey] = release
        }
        return result
    }

    fun applyGates(candidates: List<RotationCandidate>, queue: Map<String, Long>): List<RotationCandidate> =
        candidates.map { c -> queue[c.dedupeKey]?.let { c.copy(notBeforeMs = it) } ?: c }

    /** The queue without any key of [postIds] (plain key or "postId#repostEvent"). */
    fun without(queue: Map<String, Long>, postIds: Collection<String>): Map<String, Long> {
        val ids = postIds.toSet()
        return queue.filterKeys { key -> key.substringBefore('#') !in ids }
    }

    /** Drop entries whose release time has passed; they no longer gate anything. */
    fun prune(queue: Map<String, Long>, nowMs: Long): Map<String, Long> =
        queue.filterValues { it > nowMs }
}

/** Line codec for local history/queue persistence. IDs may not contain control characters. */
object RotationCodec {
    private fun enc(s: String): String =
        s.replace("%", "%25").replace("|", "%7C").replace("\n", "%0A").replace("\r", "%0D")

    private fun dec(s: String): String =
        s.replace("%0D", "\r").replace("%0A", "\n").replace("%7C", "|").replace("%25", "%")

    fun encodeHistory(records: List<DeliveryRecord>): String = records.joinToString("\n") { r ->
        listOf(
            enc(r.postId), r.revision.toString(), enc(r.topicId.orEmpty()), r.category.name,
            r.deliveredAtMs.toString(), enc(r.repostEventId.orEmpty()),
        ).joinToString("|")
    }

    /** Malformed lines are skipped, never fatal: history is a convenience, not a source of truth. */
    fun decodeHistory(text: String?): List<DeliveryRecord> {
        if (text.isNullOrBlank()) return emptyList()
        return text.lines().mapNotNull { line ->
            val p = line.split("|")
            if (p.size != 6) return@mapNotNull null
            val category = RotationCategory.parse(p[3]) ?: return@mapNotNull null
            val ts = p[4].toLongOrNull() ?: return@mapNotNull null
            DeliveryRecord(
                postId = dec(p[0]),
                revision = p[1].toIntOrNull() ?: 1,
                topicId = dec(p[2]).ifBlank { null },
                category = category,
                deliveredAtMs = ts,
                repostEventId = dec(p[5]).ifBlank { null },
            )
        }
    }

    fun encodeQueue(queue: Map<String, Long>): String =
        queue.entries.joinToString("\n") { "${enc(it.key)}|${it.value}" }

    fun decodeQueue(text: String?): Map<String, Long> {
        if (text.isNullOrBlank()) return emptyMap()
        return text.lines().mapNotNull { line ->
            val p = line.split("|")
            if (p.size != 2) return@mapNotNull null
            val ts = p[1].toLongOrNull() ?: return@mapNotNull null
            dec(p[0]) to ts
        }.toMap()
    }
}

/** A cycle pick: the selection and the cycle start to persist (changes only when a new cycle began). */
data class CycleSelection(val selection: RotationSelection, val cycleStartMs: Long)

/**
 * The general stream's post rotation: every eligible post is shown once per cycle, and a new cycle starts
 * only when none is left unseen. "Seen" is by dedupe key, so an edit (same key) does not make a post new
 * again while an explicit repost (new event key) does. A post published mid-cycle simply joins the
 * current cycle. Topics are spread (topic cooldown and "different from the last topic"), but a topic rule
 * never makes the stream silent while posts remain. The same post never comes back within
 * [MIN_REPEAT_MS] (seven days), even when a small library starts a new cycle: then nothing is sent until
 * one is old enough. Pure; [cycleStartMs] 0 = all history counts.
 */
object PostCycle {
    /** The owner's rule: no post twice in the same week. */
    const val MIN_REPEAT_MS = 7 * RotationConfig.DAY_MS

    fun select(
        candidates: List<RotationCandidate>,
        history: List<DeliveryRecord>,
        cycleStartMs: Long,
        nowMs: Long,
        config: RotationConfig,
        random: Random = Random.Default,
    ): CycleSelection? {
        val live = candidates.filter {
            it.category in config.enabled && it.notBeforeMs <= nowMs && (it.expiresAtMs == null || it.expiresAtMs > nowMs)
        }.distinctBy { it.dedupeKey }
        if (live.isEmpty()) return null
        val last = history.firstOrNull()
        // An explicit repost (or edit-with-notification) the device has never shown goes first: the editor
        // asked for this post to be sent again, so it must not wait behind the rest of the cycle or a
        // topic cooldown. It does not reset the cycle.
        val everSeen = history.asSequence().map { it.dedupeKey }.toSet()
        val reposts = live.filter { it.repostEventId != null && it.dedupeKey !in everSeen }
        if (reposts.isNotEmpty()) {
            val pick = reposts[random.nextInt(reposts.size)]
            return CycleSelection(RotationSelection(pick, recycled = false, fellBackFrom = null), cycleStartMs)
        }
        val seenInCycle = history.asSequence().filter { it.deliveredAtMs >= cycleStartMs }.map { it.dedupeKey }.toSet()
        var start = cycleStartMs
        var newCycle = false
        val recent = history.asSequence().filter { nowMs - it.deliveredAtMs < MIN_REPEAT_MS }.map { it.postId }.toSet()
        var pool = live.filter { it.dedupeKey !in seenInCycle }
        if (pool.isEmpty()) {
            // Every eligible post was shown in this cycle: begin the next one.
            start = nowMs
            newCycle = true
            pool = live
        }
        pool = pool.filter { it.postId !in recent }
        if (pool.isEmpty()) return null
        val blocked = if (config.topicCooldownMs <= 0L) emptySet() else
            history.asSequence().filter { nowMs - it.deliveredAtMs < config.topicCooldownMs }.mapNotNull { it.topicId }.toSet()
        val cooled = pool.filter { it.topicId == null || it.topicId !in blocked }.ifEmpty { pool }
        val varied = cooled.filter { it.topicId == null || it.topicId != last?.topicId }.ifEmpty { cooled }
        val pick = varied[random.nextInt(varied.size)]
        return CycleSelection(RotationSelection(pick, recycled = newCycle, fellBackFrom = null), start)
    }
}
