package com.wadhakkir

import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.wadhakkir.core.data.db.WaDhakkirDatabase
import com.wadhakkir.feature.content.data.ContentItemEntity
import com.wadhakkir.feature.content.data.ContentRepostEntity
import com.wadhakkir.feature.content.data.ContentStatus
import com.wadhakkir.feature.content.data.ContentSyncStateEntity
import com.wadhakkir.feature.content.data.ContentTopicEntity
import com.wadhakkir.feature.content.data.ContentWritePlan
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Real-SQLite checks of the versioned content tables: atomic apply, rollback, tombstones. */
@RunWith(AndroidJUnit4::class)
class ContentPlatformDbTest {
    private lateinit var db: WaDhakkirDatabase

    @Before
    fun open() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, WaDhakkirDatabase::class.java).allowMainThreadQueries().build()
    }

    @After fun close() = db.close()

    private fun item(remoteId: String, rev: Int = 1, status: String = ContentStatus.PUBLISHED) = ContentItemEntity(
        section = "POSTS", topicId = "death_hereafter", type = "ARTICLE", titleAr = "t-$remoteId", bodyAr = "b",
        notifyEligible = true, remoteId = remoteId, postRevision = rev, status = status,
    )

    private fun plan(revision: Long, vararg items: ContentItemEntity) = ContentWritePlan(
        topics = listOf(ContentTopicEntity("death_hereafter", "POSTS", "الموت والآخرة", 0, currentVersion = "1.1")),
        items = items.toList(),
        archivedPostIds = emptyList(),
        reposts = listOf(ContentRepostEntity("evt-1", "p1", "repost", 5L)),
        media = emptyList(),
        newState = ContentSyncStateEntity(id = 1, revision = revision, lastSuccessAtMs = 9L),
    )

    @Test
    fun applyingAPlanStoresRowsRevisionAndRepostTogether() = runTest {
        val dao = db.contentLibraryDao()
        dao.applyWritePlan(plan(7, item("p1")))
        assertEquals(7L, dao.syncState()?.revision)
        assertEquals(1, dao.itemsByRemoteIds(listOf("p1")).size)
        assertEquals("1.1", dao.allTopics().first { it.id == "death_hereafter" }.currentVersion)
        assertEquals(listOf("evt-1"), dao.reposts().map { it.eventId })
    }

    @Test
    fun aFailureInsideTheTransactionRollsEverythingBack() = runTest {
        val dao = db.contentLibraryDao()
        try {
            db.withTransaction {
                dao.applyWritePlan(plan(3, item("p1")))
                throw IllegalStateException("simulated failure after writing")
            }
        } catch (expected: IllegalStateException) {
            // expected
        }
        assertNull(dao.syncState())
        assertTrue(dao.itemsByRemoteIds(listOf("p1")).isEmpty())
        assertTrue(dao.reposts().isEmpty())
    }

    @Test
    fun archivedPostsAreHiddenFromReadingAndNotificationsButKept() = runTest {
        val dao = db.contentLibraryDao()
        dao.applyWritePlan(plan(1, item("p1")))
        assertEquals(1, dao.observeItems("POSTS").first().count { it.remoteId == "p1" })
        dao.archiveByRemoteId("p1")
        assertEquals(0, dao.observeItems("POSTS").first().count { it.remoteId == "p1" })
        assertFalse(dao.notifyEligibleItems().any { it.remoteId == "p1" })
        val kept = dao.itemsByRemoteIds(listOf("p1")).single()
        assertEquals(ContentStatus.ARCHIVED, kept.status)
        assertEquals("p1", kept.stablePostId)
    }

    @Test
    fun bundledRowsKeepAStableLocalIdentityAcrossTheUpgrade() = runTest {
        val dao = db.contentLibraryDao()
        val id = dao.upsertItem(
            ContentItemEntity(section = "POSTS", topicId = null, type = "ARTICLE", titleAr = "مضمّن"),
        )
        val row = dao.getItem(id)!!
        assertNull(row.remoteId)
        assertEquals("local-$id", row.stablePostId)
        assertEquals(1, row.postRevision)
        assertEquals(ContentStatus.PUBLISHED, row.status)
    }
}
