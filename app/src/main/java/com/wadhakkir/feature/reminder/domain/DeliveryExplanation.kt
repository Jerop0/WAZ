package com.wadhakkir.feature.reminder.domain

/** Why one delivery of a post happened again after an earlier one (derived only from local history). */
enum class RepeatReason {
    /** The editor explicitly re-sent the post: a new repost event, deliberately deliverable again. */
    EXPLICIT_REPOST,
    /** No unseen content was available and the post's long recycle cooldown had passed. */
    RECYCLED_AFTER_COOLDOWN,
    /** Last resort for a small library: repeated after the minimum gap, before the long cooldown. */
    LAST_RESORT_REPEAT,
}

data class RepeatExplanation(val atMs: Long, val previousAtMs: Long, val reason: RepeatReason)

/** Local delivery facts of one post, as recorded on THIS device (never sent anywhere). */
data class PostDeliverySummary(
    val deliveries: Int,
    val lastDeliveredAtMs: Long?,
    val lastRevision: Int?,
    val lastRepostEventId: String?,
    val repeats: List<RepeatExplanation>,
    /** The local history keeps only the most recent deliveries, so older ones may be missing. */
    val historyMayBeTruncated: Boolean,
)

/**
 * Explains, from the device's own delivery history only, how often a post was shown and why it was
 * selected again. It never invents counts: it reports exactly the records it is given.
 */
object DeliveryExplanation {
    fun summarize(
        records: List<DeliveryRecord>,
        config: RotationConfig = RotationConfig(),
        historyCapacity: Int = 400,
        totalHistorySize: Int = records.size,
    ): PostDeliverySummary {
        val ordered = records.sortedBy { it.deliveredAtMs }
        val repeats = ordered.zipWithNext().map { (prev, next) ->
            val reason = when {
                next.repostEventId != null && next.repostEventId != prev.repostEventId -> RepeatReason.EXPLICIT_REPOST
                next.deliveredAtMs - prev.deliveredAtMs >= config.recycleCooldownMs -> RepeatReason.RECYCLED_AFTER_COOLDOWN
                else -> RepeatReason.LAST_RESORT_REPEAT
            }
            RepeatExplanation(next.deliveredAtMs, prev.deliveredAtMs, reason)
        }
        val last = ordered.lastOrNull()
        return PostDeliverySummary(
            deliveries = ordered.size,
            lastDeliveredAtMs = last?.deliveredAtMs,
            lastRevision = last?.revision,
            lastRepostEventId = last?.repostEventId,
            repeats = repeats,
            historyMayBeTruncated = totalHistorySize >= historyCapacity,
        )
    }
}
