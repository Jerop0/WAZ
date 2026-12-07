package com.wadhakkir.content

import com.wadhakkir.feature.content.data.ContentStatus
import com.wadhakkir.feature.content.sync.ChangeSet
import com.wadhakkir.feature.content.sync.ContentApi
import com.wadhakkir.feature.content.sync.ContentChangePlanner
import com.wadhakkir.feature.content.sync.ContentChecksum
import com.wadhakkir.feature.content.sync.ContentJson
import com.wadhakkir.feature.content.sync.ContentSyncEngine
import com.wadhakkir.feature.content.sync.EntityType
import com.wadhakkir.feature.content.sync.Manifest
import com.wadhakkir.feature.content.sync.ManifestResponse
import com.wadhakkir.feature.content.sync.Operation
import com.wadhakkir.feature.content.sync.PlanResult
import com.wadhakkir.feature.content.sync.RemoteChange
import com.wadhakkir.feature.content.sync.RemoteMedia
import com.wadhakkir.feature.content.sync.RemotePost
import com.wadhakkir.feature.content.sync.RemoteRepost
import com.wadhakkir.feature.content.sync.RemoteTombstone
import com.wadhakkir.feature.content.sync.SyncResult
import com.wadhakkir.feature.reminder.domain.DeliveryExplanation
import com.wadhakkir.feature.reminder.domain.DeliveryQueue
import com.wadhakkir.feature.reminder.domain.DeliveryRecord
import com.wadhakkir.feature.reminder.domain.RepeatReason
import com.wadhakkir.feature.reminder.domain.RotationCategory
import com.wadhakkir.feature.reminder.domain.RotationConfig
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Archive, unpublish and permanent deletion arriving through sync: durable, queue-safe, cache-safe. */
class ContentDeletionSyncTest {

    private fun post(id: String, rev: Int, body: String = "body $id r$rev") = RemotePost(
        postId = id, topicId = "death_hereafter", section = "POSTS", type = "ARTICLE", title = "title $id", body = body,
        category = "hereafter", language = "ar", source = "src", author = "auth", reference = null, grade = null,
        thumbnailUrl = null, videoUrl = null, videoSha256 = null, videoSizeBytes = null,
        notificationEligible = true, publishedAtMs = 1L, expiresAtMs = null, sortOrder = 0, postRevision = rev,
    )

    private fun upsert(rev: Long, p: RemotePost) = RemoteChange(
        rev, EntityType.POST, p.postId, Operation.UPSERT, p.postRevision,
        ContentChecksum.postChecksum(p.postId, p.postRevision, p.title, p.body), p,
    )

    private fun tombstone(rev: Long, id: String, entityRev: Int, reason: String?) =
        RemoteChange(rev, EntityType.POST, id, Operation.TOMBSTONE, entityRev, null, RemoteTombstone(reason))

    private fun media(rev: Long, id: String, postId: String, sha: String) = RemoteChange(
        rev, EntityType.MEDIA, id, Operation.UPSERT, 1, sha, RemoteMedia(id, postId, "VIDEO", "https://x/$id", sha, 10),
    )

    private fun set(since: Long, revision: Long, vararg c: RemoteChange) = ChangeSet(1, since, revision, false, c.toList())

    private fun plan(store: FakeSyncStore, s: ChangeSet): PlanResult =
        ContentChangePlanner.plan(s, store.state.revision, store.items, store.topics, store.media, nowMs = 1_000L)

    private fun apply(store: FakeSyncStore, s: ChangeSet): PlanResult = runBlocking {
        plan(store, s).also { store.apply(it.plan) }
    }

    @Test
    fun anArchivedPostIsNotRevivedByAReplayedUpsertButIsRestoredByAHigherRevision() {
        val store = FakeSyncStore()
        apply(store, set(0, 1, upsert(1, post("p1", 1))))
        val archived = apply(store, set(1, 2, tombstone(2, "p1", 1, null)))
        assertEquals(listOf("p1"), archived.removedPostIds)
        assertEquals(ContentStatus.ARCHIVED, store.items.getValue("p1").status)
        // The same (older) payload downloaded again, e.g. from a cache, is ignored.
        apply(store, set(2, 3, upsert(3, post("p1", 1))))
        assertEquals(ContentStatus.ARCHIVED, store.items.getValue("p1").status)
        // Restore on the server = republish with the next revision.
        val restored = apply(store, set(3, 4, upsert(4, post("p1", 2))))
        assertEquals(ContentStatus.PUBLISHED, store.items.getValue("p1").status)
        assertEquals(2, store.items.getValue("p1").postRevision)
        assertEquals(listOf("p1"), restored.freshKeys) // offered again; history decides it was already seen
    }

    @Test
    fun unpublishBehavesLikeArchiveAndKeepsTheContent() {
        val store = FakeSyncStore()
        apply(store, set(0, 1, upsert(1, post("p1", 1))))
        apply(store, set(1, 2, tombstone(2, "p1", 1, "unpublished")))
        val row = store.items.getValue("p1")
        assertEquals(ContentStatus.ARCHIVED, row.status)
        assertEquals("body p1 r1", row.bodyAr)
    }

    @Test
    fun aPermanentlyDeletedPostLosesItsContentAndNeverComesBack() {
        val store = FakeSyncStore()
        apply(store, set(0, 1, upsert(1, post("p1", 3))))
        val r = apply(store, set(1, 2, tombstone(2, "p1", 3, RemoteTombstone.REASON_DELETED)))
        val row = store.items.getValue("p1")
        assertEquals(ContentStatus.DELETED, row.status)
        assertFalse(row.notifyEligible)
        assertEquals("", row.titleAr)
        assertNull(row.bodyAr)
        assertNull(row.authorAr)
        assertEquals(listOf("p1"), r.removedPostIds)
        // Not even a higher revision resurrects a deleted id (the server never reuses it).
        apply(store, set(2, 3, upsert(3, post("p1", 9))))
        assertEquals(ContentStatus.DELETED, store.items.getValue("p1").status)
        assertEquals(3L, store.state.revision)
    }

    @Test
    fun aPermanentDeletionAlsoRemovesTheFavoriteButAnArchiveKeepsIt() {
        val store = FakeSyncStore()
        apply(store, set(0, 2, upsert(1, post("p1", 1)), upsert(2, post("p2", 1))))
        val archived = apply(store, set(2, 3, tombstone(3, "p1", 1, null)))
        assertTrue(archived.plan.removedFavoriteKeys.isEmpty()) // restorable: the star stays
        val deleted = apply(store, set(3, 4, tombstone(4, "p2", 1, RemoteTombstone.REASON_DELETED)))
        assertEquals(listOf("p2"), deleted.plan.removedFavoriteKeys)
    }

    @Test
    fun deletionDropsItsMediaRowsAndOnlyUnsharedCachedFiles() {
        val store = FakeSyncStore()
        val sha = "a".repeat(64)
        apply(store, set(0, 3, upsert(1, post("p1", 1)), upsert(2, post("p2", 1)), media(3, "m1", "p1", sha)))
        apply(store, set(3, 4, media(4, "m2", "p2", sha)))
        // Both rows point at the same content-addressed file, and one more unshared file for p1.
        store.media["m1"] = store.media.getValue("m1").copy(state = "DOWNLOADED", localPath = "/c/$sha")
        store.media["m2"] = store.media.getValue("m2").copy(state = "DOWNLOADED", localPath = "/c/$sha")
        apply(store, set(4, 5, media(5, "m3", "p1", "b".repeat(64))))
        store.media["m3"] = store.media.getValue("m3").copy(state = "DOWNLOADED", localPath = "/c/bbbb")

        val r = apply(store, set(5, 6, tombstone(6, "p1", 1, RemoteTombstone.REASON_DELETED)))
        assertEquals(setOf("m1", "m3"), r.plan.deletedMediaIds.toSet())
        assertEquals(listOf("/c/bbbb"), r.obsoleteFiles) // the shared file is still used by p2
        assertTrue("m2" in store.media)
        assertFalse("m1" in store.media)
    }

    @Test
    fun aServerMediaTombstoneRemovesTheRowAndItsFile() {
        val store = FakeSyncStore()
        apply(store, set(0, 1, media(1, "m1", "p1", "c".repeat(64))))
        store.media["m1"] = store.media.getValue("m1").copy(state = "DOWNLOADED", localPath = "/c/cccc")
        val r = apply(store, set(1, 2, RemoteChange(2, EntityType.MEDIA, "m1", Operation.TOMBSTONE, 1, null, RemoteTombstone("deleted"))))
        assertEquals(listOf("/c/cccc"), r.obsoleteFiles)
        assertFalse("m1" in store.media)
    }

    @Test
    fun freshKeysOfAPostDeletedInTheSameBatchAreNotQueued() {
        val store = FakeSyncStore()
        val r = apply(
            store,
            set(
                0, 3, upsert(1, post("p1", 1)),
                RemoteChange(2, EntityType.REPOST, "e1", Operation.UPSERT, 1, null, RemoteRepost("e1", "p1", "repost", 1L)),
                tombstone(3, "p1", 1, RemoteTombstone.REASON_DELETED),
            ),
        )
        assertTrue(r.freshKeys.isEmpty())
    }

    @Test
    fun aFreshInstallHidesTheBundledCopyOfADeletedPostAndNeverRevivesIt() {
        // Fresh install: the bundled copy (local id 5, no server id yet) was seeded before the first sync.
        val bundled = com.wadhakkir.feature.content.data.ContentItemEntity(
            id = 5, section = "POSTS", topicId = "death_hereafter", type = "ARTICLE", titleAr = "قديم", bodyAr = "نص",
            notifyEligible = true,
        )
        val store = FakeSyncStore()
        val tomb = RemoteChange(1, EntityType.POST, "srv-5", Operation.TOMBSTONE, 2, null, RemoteTombstone("deleted", legacyLocalId = 5))
        val r = ContentChangePlanner.plan(set(0, 1, tomb), 0, store.items, store.topics, store.media, 1_000L, legacyItems = mapOf(5L to bundled))
        val row = r.plan.items.single()
        assertEquals(5L, row.id)                      // the same local row is updated, not duplicated
        assertEquals("srv-5", row.remoteId)           // now owned by the server: the seeder skips it
        assertEquals(ContentStatus.DELETED, row.status)
        assertFalse(row.notifyEligible)
        assertEquals("", row.titleAr)
        assertTrue(r.removedPostIds.isNotEmpty())
        runBlocking { store.apply(r.plan) }
        apply(store, set(1, 2, upsert(2, post("srv-5", 1))))
        assertEquals(ContentStatus.DELETED, store.items.getValue("srv-5").status)
    }

    @Test
    fun syncedTextIsStoredWithoutMarkupWhileTheChecksumIsVerifiedOnTheRawText() {
        val store = FakeSyncStore()
        apply(store, set(0, 1, upsert(1, post("p1", 1, body = "سطر<br>آخر&nbsp;هنا"))))
        assertEquals("سطر\nآخر هنا", store.items.getValue("p1").bodyAr)
    }

    @Test
    fun tombstoneReasonIsParsedAndOldTombstonesWithoutPayloadStillMeanArchive() {
        val json = """{"schemaVersion":1,"since":0,"revision":2,"hasMore":false,"changes":[
            {"revision":1,"entityType":"post","entityId":"p1","operation":"tombstone","entityRevision":2,"checksum":null,"payload":{"reason":"deleted"}},
            {"revision":2,"entityType":"post","entityId":"p2","operation":"tombstone","entityRevision":1,"checksum":null,"payload":null}]}"""
        val set = ContentJson.parseChangeSet(json)
        assertTrue((set.changes[0].payload as RemoteTombstone).isPermanent)
        assertFalse((set.changes[1].payload as RemoteTombstone).isPermanent)
    }

    @Test
    fun theEngineDropsRemovedPostsFromTheQueueAndDeletesFilesOnlyAfterTheCommit() = runBlocking {
        val store = FakeSyncStore()
        apply(store, set(0, 2, upsert(1, post("p1", 1)), media(2, "m1", "p1", "d".repeat(64))))
        store.media["m1"] = store.media.getValue("m1").copy(state = "DOWNLOADED", localPath = "/c/dddd")
        val page = set(2, 3, tombstone(3, "p1", 1, RemoteTombstone.REASON_DELETED))
        val api = object : ContentApi {
            override val isConfigured = true
            override fun manifest(etag: String?) = ManifestResponse.Fresh(Manifest(1, 3, ""), null)
            override fun changes(since: Long, limit: Int) = page
        }
        val removed = mutableListOf<String>()
        store.failNextApply = true
        val surfaced = runCatching { ContentSyncEngine(store, api, NoEtags, onRemovedContent = { removed += it }).sync() }
        assertTrue("the storage failure surfaces", surfaced.isFailure)
        assertTrue("a failed apply deletes nothing", store.deletedFiles.isEmpty() && removed.isEmpty())
        assertEquals(ContentStatus.PUBLISHED, store.items.getValue("p1").status)
        assertEquals(2L, store.state.revision)
        val ok = ContentSyncEngine(store, api, NoEtags, onRemovedContent = { removed += it }).sync()
        assertEquals(SyncResult.Updated(1, 3), ok)
        assertEquals(listOf("/c/dddd"), store.deletedFiles)
        assertEquals(listOf("p1"), removed)
    }

    private object NoEtags : ContentSyncEngine.EtagStore {
        override suspend fun etag(): String? = null
        override suspend fun saveEtag(etag: String?) = Unit
    }

    @Test
    fun queueRemovalDropsPlainAndRepostKeysButNothingElse() {
        val q = mapOf("p1" to 5L, "p1#e1" to 6L, "p10" to 7L, "p2#e2" to 8L)
        assertEquals(mapOf("p10" to 7L, "p2#e2" to 8L), DeliveryQueue.without(q, listOf("p1")))
    }

    @Test
    fun deliveryExplanationReportsOnlyRecordedDeliveriesAndWhyTheyRepeated() {
        val day = RotationConfig.DAY_MS
        fun rec(at: Long, event: String? = null) = DeliveryRecord("p1", 1, "t", RotationCategory.POST, at, event)
        val s = DeliveryExplanation.summarize(listOf(rec(20 * day, "e1"), rec(0), rec(15 * day), rec(15 * day + 13 * RotationConfig.HOUR_MS)))
        assertEquals(4, s.deliveries)
        assertEquals(20 * day, s.lastDeliveredAtMs)
        assertEquals("e1", s.lastRepostEventId)
        assertEquals(
            listOf(RepeatReason.RECYCLED_AFTER_COOLDOWN, RepeatReason.LAST_RESORT_REPEAT, RepeatReason.EXPLICIT_REPOST),
            s.repeats.map { it.reason },
        )
        assertFalse(s.historyMayBeTruncated)
        assertEquals(0, DeliveryExplanation.summarize(emptyList()).deliveries)
    }
}
