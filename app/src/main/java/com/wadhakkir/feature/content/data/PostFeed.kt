package com.wadhakkir.feature.content.data

import java.text.Normalizer

/** A topic filter entry with its live post count (topics without published posts are not listed). */
data class TopicCount(val topic: ContentTopicEntity, val count: Int)

/**
 * The unified «كل المنشورات» feed: pure filtering over the Room rows, JVM-tested.
 *
 * One card per post: rows are de-duplicated by the stable post id before anything else, so a post can
 * never appear twice whatever filter is active. Topics are data-driven filters on the same feed.
 */
object PostFeed {
    fun isVideo(item: ContentItemEntity, uploaded: Boolean): Boolean =
        uploaded || item.typeEnum == ContentType.VIDEO ||
            !item.videoAssetPath.isNullOrBlank() || !item.videoUrl.isNullOrBlank()

    private val DIACRITICS = Regex("[\\u064B-\\u0652\\u0670\\u0640]")

    fun normalize(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFKC).replace(DIACRITICS, "")
            .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ة', 'ه').replace('ى', 'ي')
            .lowercase().trim()

    fun filter(
        items: List<ContentItemEntity>,
        topicId: String? = null,
        favoritesOnly: Boolean = false,
        favorites: Set<String> = emptySet(),
        query: String = "",
    ): List<ContentItemEntity> {
        val q = normalize(query)
        return items.asSequence()
            .filter { it.status == ContentStatus.PUBLISHED }
            .distinctBy { it.stablePostId }
            .filter { topicId == null || it.topicId == topicId }
            .filter { !favoritesOnly || it.stablePostId in favorites }
            .filter { q.isEmpty() || normalize(it.titleAr).contains(q) || normalize(it.bodyAr.orEmpty()).contains(q) }
            .toList()
    }

    /** Topics that currently hold at least one published post, with their counts, in topic order. */
    fun topicCounts(topics: List<ContentTopicEntity>, items: List<ContentItemEntity>): List<TopicCount> {
        val counts = filter(items).groupingBy { it.topicId }.eachCount()
        return topics.distinctBy { it.id }.mapNotNull { t -> counts[t.id]?.takeIf { it > 0 }?.let { TopicCount(t, it) } }
    }

    /** The cover attachment shown on a feed card: the primary one, else the first in order. */
    fun primary(attachments: List<ContentAttachmentEntity>): ContentAttachmentEntity? =
        attachments.firstOrNull { it.isPrimary } ?: attachments.minByOrNull { it.sortOrder }
}
