package com.wadhakkir.content

import com.wadhakkir.feature.content.data.ContentAttachmentEntity
import com.wadhakkir.feature.content.data.ContentItemEntity
import com.wadhakkir.feature.content.data.ContentStatus
import com.wadhakkir.feature.content.data.ContentTopicEntity
import com.wadhakkir.feature.content.data.PostFeed
import com.wadhakkir.feature.content.sync.ChangeSet
import com.wadhakkir.feature.content.sync.ContentChangePlanner
import com.wadhakkir.feature.content.sync.ContentChecksum
import com.wadhakkir.feature.content.sync.ContentJson
import com.wadhakkir.feature.content.sync.EntityType
import com.wadhakkir.feature.content.sync.Operation
import com.wadhakkir.feature.content.sync.RemoteChange
import com.wadhakkir.feature.content.sync.RemotePost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The unified «كل المنشورات» feed, topic filters, favorites, search, and image/audio attachments in sync. */
class PostFeedAndMediaTest {
    @Test
    fun videoMetadataOverridesAnArticleLabel() {
        val post = item(7, "work")
        assertEquals(false, PostFeed.isVideo(post, false))
        assertTrue(PostFeed.isVideo(post, true))
        assertTrue(PostFeed.isVideo(post.copy(type = "VIDEO"), false))
        assertTrue(PostFeed.isVideo(post.copy(videoUrl = "https://example.com/watch"), false))
    }

    private fun item(id: Long, topic: String, title: String = "منشور $id", body: String = "نص", remote: String? = "srv-$id", status: String = ContentStatus.PUBLISHED) =
        ContentItemEntity(id = id, section = "POSTS", topicId = topic, type = "ARTICLE", titleAr = title, bodyAr = body, remoteId = remote, status = status)

    private fun topic(id: String) = ContentTopicEntity(id = id, section = "POSTS", titleAr = id, sortOrder = 0, enabled = true)

    private val feed = listOf(
        item(1, "death_hereafter", title = "الموت مش بعيد"),
        item(2, "character_general", title = "حُسن الخُلق"),
        item(3, "intention_general", title = "النية في العمل", body = "إنما الأعمال بالنيات"),
        item(4, "repentance_istighfar"),
        item(5, "death_hereafter", status = ContentStatus.ARCHIVED),
    )

    @Test
    fun allPublishedPostsShowByDefaultAndClearingFiltersRestoresThem() {
        assertEquals(listOf(1L, 2L, 3L, 4L), PostFeed.filter(feed).map { it.id })
        assertEquals(listOf(1L), PostFeed.filter(feed, topicId = "death_hereafter").map { it.id })
        assertEquals(PostFeed.filter(feed), PostFeed.filter(feed, null, false, emptySet(), ""))
    }

    @Test
    fun aPostNeverAppearsTwiceWhateverTheFilter() {
        // The same logical post present twice (e.g. two sections before v28 or a duplicate row).
        val dup = feed + item(9, "character_general", title = "حُسن الخُلق", remote = "srv-2")
        val shown = PostFeed.filter(dup)
        assertEquals(shown.size, shown.map { it.stablePostId }.toSet().size)
        assertEquals(1, PostFeed.filter(dup, topicId = "character_general").size)
    }

    @Test
    fun goodCharacterAndIntentionAreTopicsOfTheSameFeed() {
        val counts = PostFeed.topicCounts(
            listOf(topic("death_hereafter"), topic("character_general"), topic("intention_general"), topic("empty_topic")),
            feed,
        )
        assertEquals(listOf("death_hereafter" to 1, "character_general" to 1, "intention_general" to 1), counts.map { it.topic.id to it.count })
    }

    @Test
    fun favoritesAndDiacriticInsensitiveSearchFilterTheSameFeed() {
        assertEquals(listOf(2L), PostFeed.filter(feed, favoritesOnly = true, favorites = setOf("srv-2")).map { it.id })
        assertEquals(listOf(2L), PostFeed.filter(feed, query = "حسن الخلق").map { it.id }) // typed without tashkeel
        assertEquals(listOf(3L), PostFeed.filter(feed, query = "بالنيات").map { it.id })  // matches the body
    }

    @Test
    fun theCardCoverIsThePrimaryAttachmentElseTheFirst() {
        val a = ContentAttachmentEntity("p", "m1", "AUDIO", 0, false)
        val b = ContentAttachmentEntity("p", "m2", "IMAGE", 1, true)
        assertEquals("m2", PostFeed.primary(listOf(a, b))?.mediaId)
        assertEquals("m1", PostFeed.primary(listOf(a, b.copy(isPrimary = false)))?.mediaId)
        assertNull(PostFeed.primary(emptyList()))
    }

    private fun upsert(rev: Long, p: RemotePost) = RemoteChange(
        revision = rev, entityType = EntityType.POST, entityId = p.postId, operation = Operation.UPSERT,
        entityRevision = p.postRevision, checksum = ContentChecksum.postChecksum(p.postId, p.postRevision, p.title, p.body), payload = p,
    )

    @Test
    fun attachmentsAndAltTextTranscriptAndOrderArriveThroughTheChangeFeed() {
        val checksum = ContentChecksum.postChecksum("p1", 3, "عنوان", "نص")
        val json = """
        {"schemaVersion":1,"since":0,"revision":1,"hasMore":false,"changes":[
          {"revision":1,"entityType":"post","entityId":"p1","operation":"upsert","entityRevision":3,"checksum":"$checksum",
           "payload":{"postId":"p1","topicId":"t","section":"CHARACTER","type":"ARTICLE","title":"عنوان","body":"نص",
             "language":"ar","notificationEligible":true,"publishedAt":"2026-12-01T10:00:00Z","sortOrder":0,"postRevision":3,
             "attachments":[
               {"mediaId":"a1","kind":"AUDIO","sortOrder":1,"primary":false,"caption":"تلاوة","transcript":"النص المكتوب","durationSec":187},
               {"mediaId":"i1","kind":"IMAGE","sortOrder":0,"primary":true,"altText":"شروق الشمس","width":1200,"height":800},
               {"mediaId":"x1","kind":"EXECUTABLE","sortOrder":2}
             ]}}
        ]}""".trimIndent()
        val set = ContentJson.parseChangeSet(json)
        val post = set.changes.single().payload as RemotePost
        assertEquals(listOf("a1", "i1"), post.attachments.map { it.mediaId }) // unknown kinds are dropped
        val plan = ContentChangePlanner.plan(set, 0L, emptyMap(), emptyMap(), emptyMap(), 1_000L).plan
        assertEquals("POSTS", plan.items.single().section) // the former CHARACTER section is a topic in POSTS
        assertEquals(listOf("p1"), plan.attachmentPostIds)
        val image = plan.attachments.single { it.kind == "IMAGE" }
        assertEquals("شروق الشمس", image.altText)
        assertTrue(image.isPrimary)
        val audio = plan.attachments.single { it.kind == "AUDIO" }
        assertEquals("النص المكتوب", audio.transcript)
        assertEquals(187, audio.durationSec)

        // A later revision without attachments clears them (the list is always complete).
        val next = (set.changes.single().payload as RemotePost).copy(postRevision = 4, attachments = emptyList())
        val plan2 = ContentChangePlanner.plan(ChangeSet(1, 1, 2, false, listOf(upsert(2, next))), 1L, emptyMap(), emptyMap(), emptyMap(), 2_000L).plan
        assertEquals(listOf("p1"), plan2.attachmentPostIds)
        assertTrue(plan2.attachments.isEmpty())
    }

    @Test
    fun formerSectionsAreUnifiedOnlyForCharacterAndIntention() {
        assertEquals("POSTS", ContentChangePlanner.unifiedSection("CHARACTER"))
        assertEquals("POSTS", ContentChangePlanner.unifiedSection("INTENTION"))
        assertEquals("POSTS", ContentChangePlanner.unifiedSection("POSTS"))
        assertEquals("PRAYER_LEARNING", ContentChangePlanner.unifiedSection("PRAYER_LEARNING"))
    }
}
