package com.wadhakkir.feature.reminder.domain

/**
 * Explicit resend ("إعادة إرسال الإشعار الآن") on the device.
 *
 * Identities are kept apart:
 * - post identity: the stable `postId`;
 * - content identity: the post revision (a plain edit never re-notifies);
 * - notification identity: the server's unique resend `eventId`.
 *
 * A resend event the device has never shown is delivered as soon as a sync brings it, as its own
 * notification. A retried sync of the same event is ignored because its key ("postId#eventId") is
 * already in the persisted delivery history. Events older than [MAX_AGE_MS] (a phone that was offline
 * for days) are not shown immediately; they still go through the normal rotation.
 */
object ImmediateResend {
    const val MAX_AGE_MS: Long = 72L * 60 * 60 * 1000

    /** Undelivered, recent resend events, oldest first, one per event. */
    fun due(
        candidates: List<RotationCandidate>,
        seenKeys: Set<String>,
        nowMs: Long,
        maxAgeMs: Long = MAX_AGE_MS,
    ): List<RotationCandidate> =
        candidates
            .asSequence()
            .filter { it.repostEventId != null && it.dedupeKey !in seenKeys }
            .filter { c -> c.repostCreatedAtMs?.let { nowMs - it <= maxAgeMs } == true }
            .filter { it.expiresAtMs == null || it.expiresAtMs > nowMs }
            .distinctBy { it.dedupeKey }
            .sortedBy { it.repostCreatedAtMs }
            .toList()

    /**
     * Notification id of one resend event: derived from the event, never from the post, so a resend
     * of an already shown post is a new notification instead of silently replacing the old one.
     * Kept in its own range so it never equals the fixed reminder ids (1001, 1002, ...).
     */
    fun notificationIdOf(eventId: String): Int = 0x40000000 or (eventId.hashCode() and 0x0FFFFFFF)
}

/** The one-post-a-day rule shared by the evening slot and editor resends. Pure. */
object ResendPolicy {
    fun deliveredOnSameDay(deliveries: List<Long>, nowMs: Long, zone: java.time.ZoneId): Boolean {
        val today = com.wadhakkir.core.time.WaDates.epochDayOf(nowMs, zone)
        return deliveries.any { com.wadhakkir.core.time.WaDates.epochDayOf(it, zone) == today }
    }
}
