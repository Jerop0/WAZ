package com.wadhakkir.feature.reminder.domain

/**
 * Pure content-selection logic for rich notifications (beyond the 100 editorial sentences).
 * The candidate pool spans whatever approved content exists — posts, videos, Quran verses,
 * verified hadith, character/intention items, short reminders. The selector avoids immediate
 * repeats, diversifies content type, and degrades gracefully when the pool is thin. It never
 * fabricates content: it only chooses among candidates it is given. JVM-tested.
 */
data class NotificationCandidate(
    val ref: String,          // stable unique id, e.g. "POST:42" or "HADITH:7"
    val type: String,         // e.g. POST / VIDEO / AYAH / HADITH / SENTENCE
    val topicId: String? = null,
    val title: String,
    val body: String,
    /** Deep-link route into the app (e.g. "content/42"); null => open home. */
    val route: String? = null,
)

object NotificationContentSelector {

    /**
     * Pick the next candidate from [pool], avoiding the [recentRefs] (most-recent-first) and
     * preferring a different [lastType] and topic than the previous notification. Returns null
     * only when [pool] is empty. [recentWindow] caps how many recent refs block a repeat.
     */
    fun next(
        pool: List<NotificationCandidate>,
        recentRefs: List<String>,
        lastType: String? = null,
        lastTopicId: String? = null,
        recentWindow: Int = 10,
    ): NotificationCandidate? {
        if (pool.isEmpty()) return null
        val blocked = recentRefs.take(recentWindow).toSet()

        // Candidates not shown recently; if everything was shown recently, only block the very last.
        var eligible = pool.filter { it.ref !in blocked }
        if (eligible.isEmpty()) {
            val lastRef = recentRefs.firstOrNull()
            eligible = pool.filter { it.ref != lastRef }.ifEmpty { pool }
        }

        // Prefer a different type than the previous one, then a different topic.
        val differentType = eligible.filter { it.type != lastType }
        val typePreferred = differentType.ifEmpty { eligible }
        val differentTopic = typePreferred.filter { it.topicId == null || it.topicId != lastTopicId }
        val finalPool = differentTopic.ifEmpty { typePreferred }

        return finalPool.first()
    }

    /** Append [ref] to the front of history, de-duplicated, capped at [max]. */
    fun recordShown(history: List<String>, ref: String, max: Int = 50): List<String> =
        (listOf(ref) + history.filter { it != ref }).take(max)
}
