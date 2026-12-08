package com.wadhakkir.content

import com.wadhakkir.feature.content.data.ContentItemEntity
import com.wadhakkir.feature.content.data.ContentSection
import com.wadhakkir.feature.content.data.ContentTopicEntity
import com.wadhakkir.feature.content.data.UnifiedFeed
import org.junit.Assert.assertEquals
import org.junit.Test

/** The المنشورات feed merges every educational section (posts, good character, intention). */
class UnifiedFeedTest {
    private fun topic(id: String, section: ContentSection, order: Int) =
        ContentTopicEntity(id = id, section = section.name, titleAr = id, sortOrder = order)

    private fun item(id: Long, section: ContentSection, topic: String, order: Int, published: Long = 0) =
        ContentItemEntity(id = id, section = section.name, topicId = topic, type = "ARTICLE", titleAr = "t$id", sortOrder = order, publishedAtMs = published)

    @Test
    fun postsFeedCoversPostsCharacterAndIntention() {
        assertEquals(
            listOf(ContentSection.POSTS, ContentSection.CHARACTER, ContentSection.INTENTION),
            UnifiedFeed.POSTS_FEED,
        )
    }

    @Test
    fun topicsAreOrderedBySectionThenTheirOwnOrder() {
        val topics = listOf(
            topic("intention_general", ContentSection.INTENTION, 0),
            topic("character_neighbors", ContentSection.CHARACTER, 1),
            topic("repentance", ContentSection.POSTS, 1),
            topic("character_general", ContentSection.CHARACTER, 0),
            topic("death_hereafter", ContentSection.POSTS, 0),
        )
        assertEquals(
            listOf("death_hereafter", "repentance", "character_general", "character_neighbors", "intention_general"),
            UnifiedFeed.orderTopics(topics, UnifiedFeed.POSTS_FEED).map { it.id },
        )
    }

    @Test
    fun itemsOfEverySectionAreKeptAndOrderedDeterministically() {
        val items = listOf(
            item(3, ContentSection.INTENTION, "intention_general", 0),
            item(2, ContentSection.CHARACTER, "character_neighbors", 0),
            item(1, ContentSection.POSTS, "death_hereafter", 1),
            item(4, ContentSection.POSTS, "death_hereafter", 0, published = 5),
            item(5, ContentSection.POSTS, "death_hereafter", 0, published = 9),
        )
        assertEquals(listOf(5L, 4L, 1L, 2L, 3L), UnifiedFeed.orderItems(items, UnifiedFeed.POSTS_FEED).map { it.id })
        // An intention-topic post filed under the POSTS section is still in the feed (by topic, not section).
        val crossFiled = item(6, ContentSection.POSTS, "intention_general", 0)
        assertEquals(6L, UnifiedFeed.orderItems(listOf(crossFiled), UnifiedFeed.POSTS_FEED).single().id)
    }
}
