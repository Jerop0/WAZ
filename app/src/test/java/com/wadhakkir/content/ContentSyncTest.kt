package com.wadhakkir.content

import com.wadhakkir.feature.content.data.ContentItemEntity
import com.wadhakkir.feature.content.data.ContentMediaEntity
import com.wadhakkir.feature.content.data.ContentStatus
import com.wadhakkir.feature.content.data.ContentSyncStateEntity
import com.wadhakkir.feature.content.data.ContentTopicEntity
import com.wadhakkir.feature.content.data.ContentWritePlan
import com.wadhakkir.feature.content.data.LegacyPostIds
import com.wadhakkir.feature.content.sync.ChangeSet
import com.wadhakkir.feature.content.sync.ContentApi
import com.wadhakkir.feature.content.sync.ContentChangePlanner
import com.wadhakkir.feature.content.sync.ContentChecksum
import com.wadhakkir.feature.content.sync.ContentSyncEngine
import com.wadhakkir.feature.content.sync.EntityType
import com.wadhakkir.feature.content.sync.InvalidChangeSetException
import com.wadhakkir.feature.content.sync.Manifest
import com.wadhakkir.feature.content.sync.ManifestResponse
import com.wadhakkir.feature.content.sync.Operation
import com.wadhakkir.feature.content.sync.RemoteChange
import com.wadhakkir.feature.content.sync.RemoteMedia
import com.wadhakkir.feature.content.sync.RemotePost
import com.wadhakkir.feature.content.sync.RemoteRepost
import com.wadhakkir.feature.content.sync.RemoteTopic
import com.wadhakkir.feature.content.sync.SyncResult
import com.wadhakkir.feature.content.sync.SyncStore
import com.wadhakkir.feature.reminder.domain.ContentRotation
import com.wadhakkir.feature.reminder.domain.DeliveryRecord
import com.wadhakkir.feature.reminder.domain.RotationCandidate
import com.wadhakkir.feature.reminder.domain.RotationCategory
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import kotlin.random.Random

/** In-memory [SyncStore] with all-or-nothing [apply], mirroring the Room transaction. */
class FakeSyncStore : SyncStore {
    var state = ContentSyncStateEntity()
    val items = LinkedHashMap<String, ContentItemEntity>()
    val topics = LinkedHashMap<String, ContentTopicEntity>()
    val media = LinkedHashMap<String, ContentMediaEntity>()
    var reposts = emptyList<String>()
    var failNextApply = false
    private var nextId = 1L

    override suspend fun state() = state
    override suspend fun existingItems(remoteIds: List<String>) = items.filterKeys { it in remoteIds }
    override suspend fun existingTopics(): Map<String, ContentTopicEntity> = topics.toMap()
    override suspend fun existingMedia(): Map<String, ContentMediaEntity> = media.toMap()

    override suspend fun apply(plan: ContentWritePlan) {
        // Stage first, commit last: an exception leaves every map and the revision untouched.
        val stagedItems = LinkedHashMap(items)
        val stagedTopics = LinkedHashMap(topics)
        var id = nextId
        plan.topics.forEach { stagedTopics[it.id] = it }
        plan.items.forEach {
            val rid = it.remoteId!!
            val assigned = if (it.id == 0L) id++ else it.id
            stagedItems[rid] = it.copy(id = assigned)
        }
        if (failNextApply) {
            failNextApply = false
            throw IllegalStateException("disk full")
        }
        items.clear(); items.putAll(stagedItems)
        topics.clear(); topics.putAll(stagedTopics)
        plan.media.forEach { media[it.mediaId] = it }
        plan.deletedMediaIds.forEach { media.remove(it) }
        reposts = reposts + plan.reposts.map { it.eventId }
        nextId = id
        state = plan.newState
    }

    override suspend fun recordAttempt(state: ContentSyncStateEntity) { this.state = state }

    val deletedFiles = mutableListOf<String>()
    override suspend fun deleteCachedFiles(paths: List<String>) { deletedFiles += paths }
}

class ContentSyncTest {

    private fun post(
        id: String, rev: Int, title: String = "title $id", body: String = "body $id r$rev",
        topic: String = "death_hereafter", eligible: Boolean = true, expires: Long? = null,
    ) = RemotePost(
        postId = id, topicId = topic, section = "POSTS", type = "ARTICLE", title = title, body = body,
        category = "hereafter", language = "ar", source = null, author = null, reference = null, grade = null,
        thumbnailUrl = null, videoUrl = null, videoSha256 = null, videoSizeBytes = null,
        notificationEligible = eligible, publishedAtMs = 1L, expiresAtMs = expires, sortOrder = 0, postRevision = rev,
    )

    private fun upsert(rev: Long, p: RemotePost, checksum: String? = null) = RemoteChange(
        revision = rev, entityType = EntityType.POST, entityId = p.postId, operation = Operation.UPSERT,
        entityRevision = p.postRevision,
        checksum = checksum ?: ContentChecksum.postChecksum(p.postId, p.postRevision, p.title, p.body),
        payload = p,
    )

    private fun tombstone(rev: Long, id: String) = RemoteChange(
        rev, EntityType.POST, id, Operation.TOMBSTONE, entityRevision = 9, checksum = null, payload = null,
    )

    private fun set(since: Long, revision: Long, vararg changes: RemoteChange, more: Boolean = false) =
        ChangeSet(1, since, revision, more, changes.toList())

    private fun plan(set: ChangeSet, store: FakeSyncStore) = runBlocking {
        ContentChangePlanner.plan(
            set, store.state.revision,
            store.items, store.topics, store.media, nowMs = 1_000L,
        )
    }

    private fun applyTo(store: FakeSyncStore, set: ChangeSet) = runBlocking { store.apply(plan(set, store).plan) }

    // --- topic and post versioning ---------------------------------------------------------------

    @Test
    fun deathTopicProgressesFromV10ToV11ToV20WithStablePostIdsAndOnlyChangedPostsDownloaded() {
        val store = FakeSyncStore()
        val topic = { v: String, rev: Long ->
            RemoteChange(
                rev, EntityType.TOPIC, "death_hereafter", Operation.UPSERT, 1, null,
                RemoteTopic("death_hereafter", "POSTS", "الموت والآخرة", v, null, "PUBLISHED", 0, 1L),
            )
        }
        // v1.0: three posts.
        applyTo(store, set(0, 4, topic("1.0", 1), upsert(2, post("p1", 1)), upsert(3, post("p2", 1)), upsert(4, post("p3", 1))))
        assertEquals(3, store.items.size)
        assertEquals("1.0", store.topics.getValue("death_hereafter").currentVersion)
        val idsBefore = store.items.mapValues { it.value.id }

        // v1.1: ONE post edited. The change set carries only that post.
        val v11 = set(4, 6, topic("1.1", 5), upsert(6, post("p2", 2, body = "corrected wording")))
        assertEquals(1, v11.changes.count { it.entityType == EntityType.POST })
        applyTo(store, v11)
        assertEquals(3, store.items.size) // not a fourth post
        assertEquals(idsBefore, store.items.mapValues { it.value.id }) // stable identity
        assertEquals(2, store.items.getValue("p2").postRevision)
        assertEquals(1, store.items.getValue("p1").postRevision)
        assertEquals("1.1", store.topics.getValue("death_hereafter").currentVersion)
        assertEquals(6L, store.state.revision) // manifest revision is its own counter

        // v2.0: a new fourth post; existing posts untouched.
        applyTo(store, set(6, 8, topic("2.0", 7), upsert(8, post("p4", 1))))
        assertEquals(4, store.items.size)
        assertEquals(2, store.items.getValue("p2").postRevision)
        assertEquals("2.0", store.topics.getValue("death_hereafter").currentVersion)
    }

    @Test
    fun editedPostKeepsItsRowIdAndPreservesLocalOnlyFields() {
        val store = FakeSyncStore()
        applyTo(store, set(0, 1, upsert(1, post("p1", 1))))
        val first = store.items.getValue("p1")
        store.items["p1"] = first.copy(coverAssetPath = "local/cover.png")
        applyTo(store, set(1, 2, upsert(2, post("p1", 2, title = "better title"))))
        val edited = store.items.getValue("p1")
        assertEquals(first.id, edited.id)
        assertEquals("better title", edited.titleAr)
        assertEquals("local/cover.png", edited.coverAssetPath)
    }

    @Test
    fun newPostsAreDetectedButPlainEditsAreNotTreatedAsNew() {
        val store = FakeSyncStore()
        val created = plan(set(0, 1, upsert(1, post("p1", 1))), store)
        assertEquals(listOf("p1"), created.freshKeys)
        runBlocking { store.apply(created.plan) }
        val edited = plan(set(1, 2, upsert(2, post("p1", 2))), store)
        assertTrue("a normal edit must not re-notify", edited.freshKeys.isEmpty())
    }

    @Test
    fun explicitRepostCreatesADistinctDeliverableEventForTheSameStablePost() {
        val store = FakeSyncStore()
        applyTo(store, set(0, 1, upsert(1, post("p1", 1))))
        val repost = RemoteChange(
            2, EntityType.REPOST, "evt-1", Operation.UPSERT, 1, null,
            RemoteRepost("evt-1", "p1", "repost", 5L),
        )
        val result = plan(set(1, 2, repost), store)
        assertEquals(listOf("p1#evt-1"), result.freshKeys)
        assertEquals(1, store.items.size) // identity unchanged
    }

    @Test
    fun tombstoneHidesAndUnnotifiesButKeepsTheRowForHistory() {
        val store = FakeSyncStore()
        applyTo(store, set(0, 1, upsert(1, post("p1", 1))))
        applyTo(store, set(1, 2, tombstone(2, "p1")))
        val row = store.items.getValue("p1")
        assertEquals(ContentStatus.ARCHIVED, row.status)
        assertFalse(row.notifyEligible)
        assertEquals(2L, store.state.revision)
        // A tombstone for something this device never had is harmless.
        applyTo(store, set(2, 3, tombstone(3, "never-seen")))
        assertEquals(3L, store.state.revision)
    }

    @Test
    fun serverCannotForceANotificationOnOverTheUsersOwnOptOut() {
        val store = FakeSyncStore()
        applyTo(store, set(0, 1, upsert(1, post("p1", 1))))
        store.items["p1"] = store.items.getValue("p1").copy(notifyEligible = false) // user opted out
        applyTo(store, set(1, 2, upsert(2, post("p1", 2, eligible = true))))
        assertFalse(store.items.getValue("p1").notifyEligible)
    }

    @Test
    fun staleOlderRevisionIsIgnored() {
        val store = FakeSyncStore()
        applyTo(store, set(0, 1, upsert(1, post("p1", 3))))
        applyTo(store, set(1, 2, upsert(2, post("p1", 2, body = "old"))))
        assertEquals(3, store.items.getValue("p1").postRevision)
    }

    @Test
    fun mediaMetadataIsStoredAndUnchangedMediaKeepsItsCachedState() {
        val store = FakeSyncStore()
        val m = RemoteMedia("m1", "p1", "VIDEO", "https://x/v.mp4", "a".repeat(64), 10)
        val change = RemoteChange(1, EntityType.MEDIA, "m1", Operation.UPSERT, 1, null, m)
        applyTo(store, set(0, 1, change))
        assertEquals("NOT_DOWNLOADED", store.media.getValue("m1").state)
        store.media["m1"] = store.media.getValue("m1").copy(state = "DOWNLOADED", localPath = "/data/m1")
        applyTo(store, set(1, 2, change.copy(revision = 2)))
        assertEquals("DOWNLOADED", store.media.getValue("m1").state)
        // Same id but new bytes (different hash): must be fetched again.
        applyTo(store, set(2, 3, change.copy(revision = 3, payload = m.copy(sha256 = "b".repeat(64)))))
        assertEquals("NOT_DOWNLOADED", store.media.getValue("m1").state)
    }

    @Test
    fun serverCopyOfBundledContentAdoptsTheLocalRowInsteadOfDuplicatingIt() {
        val bundled = ContentItemEntity(
            id = 1001L, section = "POSTS", topicId = "death_hereafter", type = "ARTICLE", titleAr = "قديم",
            bodyAr = "نص قديم", notifyEligible = true, videoAssetPath = "videos/x.mp4",
        )
        val change = upsert(1, post("11111111-1111-4111-8111-111111111111", 1).copy(legacyLocalId = 1001L))
        val result = ContentChangePlanner.plan(
            set(0, 1, change), 0L, emptyMap(), emptyMap(), emptyMap(), 1_000L, legacyItems = mapOf(1001L to bundled),
        )
        val row = result.plan.items.single()
        assertEquals(1001L, row.id) // same Room row: no duplicate
        assertEquals("11111111-1111-4111-8111-111111111111", row.remoteId)
        assertEquals("videos/x.mp4", row.videoAssetPath) // local-only fields survive
        assertEquals("local-1001", row.stablePostId) // notification history identity is preserved
        assertTrue("adopting existing content must not re-notify", result.freshKeys.isEmpty())
    }

    // --- duplicates ------------------------------------------------------------------------------

    @Test
    fun aBundledPostsServerCopyArrivingBeforeTheSeederTakesTheBundledId() {
        // Fresh install: the sync runs before the seeder wrote row 1001.
        val change = upsert(1, post(LegacyPostIds.serverIdOf(1001), 1).copy(legacyLocalId = 1001L))
        val row = ContentChangePlanner.plan(set(0, 1, change), 0L, emptyMap(), emptyMap(), emptyMap(), 1_000L).plan.items.single()
        assertEquals(1001L, row.id) // the seeder then finds row 1001 (server-owned) and never adds a copy
        assertEquals("local-1001", row.stablePostId)
    }

    @Test
    fun anOccupiedBundledIdIsNeverOverwrittenByAnotherServerPost() {
        val other = ContentItemEntity(id = 1001L, section = "POSTS", topicId = "t", type = "ARTICLE", titleAr = "x", remoteId = "srv-other")
        val change = upsert(1, post("srv-new", 1).copy(legacyLocalId = 1001L))
        val row = ContentChangePlanner.plan(
            set(0, 1, change), 0L, emptyMap(), emptyMap(), emptyMap(), 1_000L, legacyItems = mapOf(1001L to other),
        ).plan.items.single()
        assertEquals(0L, row.id) // Room assigns a fresh id; row 1001 is untouched
    }

    @Test
    fun repeatedResponsesAndOverlappingPagesUpdateOneRowPerPost() {
        val store = FakeSyncStore()
        // The same post revised twice across two pages, plus an identical replay of the first page.
        applyTo(store, set(0, 2, upsert(1, post("p1", 1)), upsert(2, post("p2", 1))))
        applyTo(store, set(2, 4, upsert(3, post("p1", 2)), upsert(4, post("p1", 3))))
        applyTo(store, set(4, 5, upsert(5, post("p1", 1)))) // stale replay
        assertEquals(2, store.items.size)
        assertEquals(3, store.items.getValue("p1").postRevision)
        assertEquals(store.items.size, store.items.values.map { it.id }.toSet().size)
    }

    @Test
    fun legacyServerIdsMatchTheBackendAlgorithm() {
        // Values produced by backend Uuid::fromName('post-<id>').
        assertEquals("6938035c-9797-5b1b-93e4-30d1ea6a8d84", LegacyPostIds.serverIdOf(1001))
        assertEquals("736e0638-5c2f-57a7-a67a-7096cad01b15", LegacyPostIds.serverIdOf(1101))
        assertEquals("4b4caedb-4142-56ef-aa53-c04afef46a43", LegacyPostIds.serverIdOf(1301))
        assertEquals(ContentItemEntity.LEGACY_SEED_IDS.size, LegacyPostIds.BY_SERVER_ID.size)
    }

    @Test
    fun overlappingSyncRunsAreSerialised() = runBlocking {
        val store = FakeSyncStore()
        val api = FakeApi(Manifest(1, 1, ""))
        api.pages += set(0, 1, upsert(1, post("p1", 1)))
        val engine = ContentSyncEngine(store, api, Etags(), clock = { 5_000L })
        kotlinx.coroutines.coroutineScope {
            repeat(4) { launch(kotlinx.coroutines.Dispatchers.Default) { engine.sync() } }
        }
        assertEquals(1, store.items.size)
        assertEquals(1, api.changeRequests) // later runs see the stored revision and stop
    }

    // --- validation: nothing is written for an invalid change set ----------------------------------

    private fun assertRejected(set: ChangeSet, store: FakeSyncStore = FakeSyncStore()) {
        try {
            plan(set, store)
            fail("expected InvalidChangeSetException")
        } catch (expected: InvalidChangeSetException) {
            // ok
        }
    }

    @Test
    fun tamperedPayloadFailsTheChecksum() {
        assertRejected(set(0, 1, upsert(1, post("p1", 1), checksum = "0".repeat(64))))
        // Body edited after the checksum was computed.
        val good = upsert(1, post("p1", 1))
        val tampered = good.copy(payload = (good.payload as RemotePost).copy(body = "evil"))
        assertRejected(set(0, 1, tampered))
    }

    @Test
    fun checksumBindsTheRevisionSoAStalePayloadCannotPassAsNewer() {
        val p = post("p1", 1)
        val replay = RemoteChange(
            1, EntityType.POST, "p1", Operation.UPSERT, 2,
            ContentChecksum.postChecksum("p1", 1, p.title, p.body), p.copy(postRevision = 2),
        )
        assertRejected(set(0, 1, replay))
    }

    @Test
    fun outOfOrderGappedAndUnsupportedChangeSetsAreRejected() {
        assertRejected(set(0, 2, upsert(2, post("a", 1)), upsert(1, post("b", 1)))) // not ascending
        assertRejected(set(5, 6, upsert(6, post("a", 1))), FakeSyncStore()) // starts at 5, local is 0
        assertRejected(ChangeSet(2, 0, 1, false, listOf(upsert(1, post("a", 1))))) // schema 2
        assertRejected(set(0, 1, upsert(3, post("a", 1)))) // change beyond declared revision
    }

    // --- the engine ------------------------------------------------------------------------------

    private class FakeApi(
        var manifest: Manifest = Manifest(1, 0, ""),
        val pages: MutableList<ChangeSet> = mutableListOf(),
        var failWith: IOException? = null,
        var configured: Boolean = true,
        var etagSeen: String? = null,
        var notModified: Boolean = false,
        var changeRequests: Int = 0,
    ) : ContentApi {
        override val isConfigured get() = configured
        override fun manifest(etag: String?): ManifestResponse {
            failWith?.let { throw it }
            etagSeen = etag
            return if (notModified) ManifestResponse.NotModified else ManifestResponse.Fresh(manifest, "W/\"rev-${manifest.revision}\"")
        }
        override fun changes(since: Long, limit: Int): ChangeSet {
            failWith?.let { throw it }
            changeRequests++
            return pages.first { it.since == since }
        }
    }

    private class Etags : ContentSyncEngine.EtagStore {
        var value: String? = null
        override suspend fun etag() = value
        override suspend fun saveEtag(etag: String?) { value = etag }
    }

    private fun engine(store: FakeSyncStore, api: FakeApi, fresh: MutableList<String> = mutableListOf(), etags: Etags = Etags()) =
        ContentSyncEngine(store, api, etags, onFreshContent = { fresh += it }, clock = { 5_000L })

    @Test
    fun incrementalSyncPullsOnlyMissingChangesAndAdvancesRevisionAfterApply() = runBlocking {
        val store = FakeSyncStore()
        val api = FakeApi(Manifest(1, 3, ""))
        api.pages += set(0, 3, upsert(1, post("p1", 1)), upsert(2, post("p2", 1)), upsert(3, post("p3", 1)))
        val fresh = mutableListOf<String>()
        val first = engine(store, api, fresh).sync()
        assertEquals(SyncResult.Updated(3, 3), first)
        assertEquals(3L, store.state.revision)
        assertEquals(setOf("p1", "p2", "p3"), fresh.toSet())

        // Remote moves to 4 with one edit: only since=3 is requested.
        api.manifest = Manifest(1, 4, "")
        api.pages += set(3, 4, upsert(4, post("p2", 2)))
        api.changeRequests = 0
        assertEquals(SyncResult.Updated(1, 4), engine(store, api).sync())
        assertEquals(1, api.changeRequests)
        assertEquals(2, store.items.getValue("p2").postRevision)

        // Nothing new: up to date, zero change requests.
        api.changeRequests = 0
        assertEquals(SyncResult.UpToDate, engine(store, api).sync())
        assertEquals(0, api.changeRequests)
    }

    @Test
    fun resendDeliveryRunsAfterIncrementalSyncsButNeverOnAFreshInstallsFirstSync() = runBlocking {
        val store = FakeSyncStore()
        val api = FakeApi(Manifest(1, 2, ""))
        // A fresh install receives the post and an old resend event together: no immediate burst.
        api.pages += set(
            0, 2, upsert(1, post("p1", 1)),
            RemoteChange(2, EntityType.REPOST, "evt-1", Operation.UPSERT, 1, null, RemoteRepost("evt-1", "p1", "repost", 5L)),
        )
        var calls = 0
        fun eng() = ContentSyncEngine(store, api, Etags(), clock = { 5_000L }, onIncrementalFresh = { calls++ })
        eng().sync()
        assertEquals(0, calls)

        // The editor resends the unchanged post: the next incremental sync delivers it now.
        api.manifest = Manifest(1, 3, "")
        api.pages += set(2, 3, RemoteChange(3, EntityType.REPOST, "evt-2", Operation.UPSERT, 1, null, RemoteRepost("evt-2", "p1", "repost", 6L)))
        eng().sync()
        assertEquals(1, calls)
        assertEquals(1, store.items.size) // a resend is an event, never a new post or revision
    }

    @Test
    fun conditionalRequestSendsTheStoredEtagAndHonoursNotModified() = runBlocking {
        val store = FakeSyncStore()
        store.state = ContentSyncStateEntity(revision = 7)
        val etags = Etags().also { it.value = "W/\"rev-7\"" }
        val api = FakeApi(notModified = true)
        assertEquals(SyncResult.UpToDate, engine(store, api, etags = etags).sync())
        assertEquals("W/\"rev-7\"", api.etagSeen)
    }

    @Test
    fun multiPageChangeSetsAreAppliedPageByPage() = runBlocking {
        val store = FakeSyncStore()
        val api = FakeApi(Manifest(1, 2, ""))
        api.pages += set(0, 1, upsert(1, post("p1", 1)), more = true)
        api.pages += set(1, 2, upsert(2, post("p2", 1)))
        assertEquals(SyncResult.Updated(2, 2), engine(store, api).sync())
        assertEquals(2, store.items.size)
    }

    @Test
    fun invalidPayloadOnALaterPageKeepsEarlierPagesAndNeverAdvancesPastThem() = runBlocking {
        val store = FakeSyncStore()
        val api = FakeApi(Manifest(1, 2, ""))
        api.pages += set(0, 1, upsert(1, post("p1", 1)), more = true)
        api.pages += set(1, 2, upsert(2, post("p2", 1), checksum = "bad"))
        val result = engine(store, api).sync()
        assertTrue(result is SyncResult.Failed && !result.retryable)
        assertEquals(1L, store.state.revision) // page 1 was applied atomically, page 2 never
        assertEquals(setOf("p1"), store.items.keys)
        assertNotNull(store.state.lastError)
    }

    @Test
    fun failedTransactionRollsBackEverythingAndLeavesTheRevisionUnchanged() = runBlocking {
        val store = FakeSyncStore()
        val api = FakeApi(Manifest(1, 2, ""))
        api.pages += set(0, 2, upsert(1, post("p1", 1)), upsert(2, post("p2", 1)))
        store.failNextApply = true
        try {
            engine(store, api).sync()
            fail("the storage failure must surface, not be swallowed")
        } catch (expected: IllegalStateException) {
            // ok
        }
        assertEquals(0L, store.state.revision)
        assertTrue(store.items.isEmpty())
        // The next attempt succeeds from the same base.
        assertEquals(SyncResult.Updated(2, 2), engine(store, api).sync())
    }

    @Test
    fun offlineSyncPreservesAllLocalDataAndIsRetryable() = runBlocking {
        val store = FakeSyncStore()
        applyTo(store, set(0, 1, upsert(1, post("p1", 1))))
        val api = FakeApi(failWith = IOException("no network"))
        val result = engine(store, api).sync()
        assertTrue(result is SyncResult.Failed && result.retryable)
        assertEquals(setOf("p1"), store.items.keys) // offline reading still works
        assertEquals(1L, store.state.revision)
    }

    @Test
    fun unconfiguredBackendDisablesSyncWithoutTouchingTheNetwork() = runBlocking {
        val api = FakeApi(configured = false)
        assertEquals(SyncResult.Disabled, engine(FakeSyncStore(), api).sync())
    }

    // --- notification interplay ------------------------------------------------------------------

    private fun candidateOf(item: ContentItemEntity, repostEventId: String? = null) = RotationCandidate(
        ref = "CONTENT:${item.id}", postId = item.stablePostId, revision = item.postRevision,
        topicId = item.topicId, category = RotationCategory.HEREAFTER, title = item.titleAr,
        body = item.bodyAr.orEmpty(), route = "content/${item.id}", repostEventId = repostEventId,
    )

    @Test
    fun noDuplicateDeliveryAfterAnEditButARepostIsDeliverable() {
        val store = FakeSyncStore()
        applyTo(store, set(0, 1, upsert(1, post("p1", 1))))
        val delivered = DeliveryRecord("p1", 1, "death_hereafter", RotationCategory.HEREAFTER, 1_000L, null)
        val now = 1_000L + 2 * 60_000L

        applyTo(store, set(1, 2, upsert(2, post("p1", 2, body = "edited"))))
        val afterEdit = candidateOf(store.items.getValue("p1"))
        assertEquals(2, afterEdit.revision)
        assertNull(ContentRotation.select(listOf(afterEdit), listOf(delivered), now, random = Random(1)))

        val reposted = afterEdit.copy(repostEventId = "evt-1")
        assertEquals("p1", ContentRotation.select(listOf(reposted), listOf(delivered), now, random = Random(1))?.candidate?.postId)
    }
}
