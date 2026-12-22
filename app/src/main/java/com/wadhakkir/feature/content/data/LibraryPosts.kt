package com.wadhakkir.feature.content.data

import com.wadhakkir.feature.worship.domain.PostSubject
import com.wadhakkir.feature.worship.domain.WorshipItem
import com.wadhakkir.feature.worship.domain.WorshipLibrary

/**
 * The worship library as ordinary posts in المنشورات: the names of Allah, the intentions, and the benefits
 * of dhikr in the words of the scholars. They rotate with every other post and are bookmarked, searched
 * and opened the same way. Ids come from the library id, so re-seeding updates a post and never adds a
 * second copy.
 */
object LibraryPosts {
    const val TOPIC_NAMES = "names_of_allah"
    const val TOPIC_DHIKR = "dhikr_benefits"
    const val TOPIC_INTENTION = "intention_general"

    val TOPICS = listOf(
        ContentTopicEntity(id = TOPIC_NAMES, section = ContentSection.POSTS.name, titleAr = "أسماء الله الحسنى", sortOrder = 3),
        ContentTopicEntity(id = TOPIC_DHIKR, section = ContentSection.POSTS.name, titleAr = "فوائد الذكر", sortOrder = 4),
    )

    private val CATEGORY_TOPIC = linkedMapOf(
        "allah_names" to TOPIC_NAMES, "allah_names_posts" to TOPIC_NAMES, "dhikr_benefits" to TOPIC_DHIKR,
        "prayer_intentions" to TOPIC_INTENTION, "after_prayer_intentions" to TOPIC_INTENTION,
        "work_intentions" to TOPIC_INTENTION, "daily_intentions" to TOPIC_INTENTION,
    )

    fun subjectOf(topicId: String?): PostSubject = when (topicId) {
        TOPIC_NAMES -> PostSubject.NAME
        TOPIC_INTENTION -> PostSubject.INTENTION
        else -> PostSubject.OTHER
    }

    fun items(library: WorshipLibrary): List<ContentItemEntity> =
        CATEGORY_TOPIC.entries.flatMap { (category, topic) -> library.byCategory(category).map { it to topic } }
            .mapIndexed { index, (item, topic) ->
                ContentItemEntity(
                    id = idOf(item.id),
                    section = ContentSection.POSTS.name,
                    topicId = topic,
                    type = ContentType.ARTICLE.name,
                    titleAr = item.title,
                    bodyAr = body(item),
                    sortOrder = 100 + index,
                    notifyEligible = true,
                )
            }

    /** The full post, then the short line and the practical step when the post does not already say them. */
    private fun body(item: WorshipItem): String = listOfNotNull(
        item.short.takeIf { it.isNotBlank() && !item.isName && it !in item.fullPost },
        item.fullPost,
        item.action.takeIf { it.isNotBlank() && it !in item.fullPost }?.let { "تطبيق عملي: $it" },
    ).joinToString("\n\n")

    /** FNV-1a (32 bit) above every id the app has used; uniqueness over the library is checked by a test. */
    fun idOf(itemId: String): Long {
        var h = 0x811C9DC5L
        for (c in itemId) h = ((h xor c.code.toLong()) * 0x01000193L) and 0xFFFFFFFFL
        return 10_000_000_000L + h
    }
}
