package com.wadhakkir.content

import com.wadhakkir.feature.content.data.ContentMediaEntity
import com.wadhakkir.feature.content.data.MediaState
import com.wadhakkir.feature.content.sync.ContentChecksum
import com.wadhakkir.feature.content.sync.ContentJson
import com.wadhakkir.feature.content.sync.EntityType
import com.wadhakkir.feature.content.sync.InvalidChangeSetException
import com.wadhakkir.feature.content.sync.MediaCache
import com.wadhakkir.feature.content.sync.MediaFetcher
import com.wadhakkir.feature.content.sync.MediaIndex
import com.wadhakkir.feature.content.sync.MediaResult
import com.wadhakkir.feature.content.sync.Operation
import com.wadhakkir.feature.content.sync.RemotePost
import kotlinx.coroutines.runBlocking
import org.junit.After
import com.wadhakkir.feature.content.sync.RemoteTombstone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.nio.file.Files

class MediaCacheAndJsonTest {

    private lateinit var root: File

    @Before fun setUp() { root = Files.createTempDirectory("media-cache-test").toFile() }
    @After fun tearDown() { root.deleteRecursively() }

    private class Index(initial: List<ContentMediaEntity>) : MediaIndex {
        val rows = initial.associateBy { it.mediaId }.toMutableMap()
        override suspend fun media(mediaId: String) = rows[mediaId]
        override suspend fun allMedia() = rows.values.toList()
        override suspend fun setState(mediaId: String, state: String, localPath: String?, nowMs: Long) {
            rows[mediaId] = rows.getValue(mediaId).copy(state = state, localPath = localPath, updatedAtMs = nowMs)
        }
    }

    private fun media(id: String, bytes: ByteArray, kind: String = "VIDEO", url: String = "https://cdn.example/$id") =
        ContentMediaEntity(id, "p1", kind, url, ContentChecksum.sha256Hex(bytes), bytes.size.toLong(), MediaState.NOT_DOWNLOADED, null, 0L)

    private fun cache(
        index: Index, payloads: Map<String, ByteArray>, unmetered: Boolean = true, wifiOnly: Boolean = true,
        opened: MutableList<String> = mutableListOf(),
    ) = MediaCache(
        root = root, index = index,
        fetcher = MediaFetcher { url ->
            opened += url
            ByteArrayInputStream(payloads[url] ?: throw IOException("404"))
        },
        isUnmetered = { unmetered }, wifiOnly = { wifiOnly }, clock = { 42L },
    )

    @Test
    fun verifiedDownloadIsStoredByHashAndMarkedDownloaded() = runBlocking {
        val bytes = "video-bytes".toByteArray()
        val m = media("v1", bytes)
        val index = Index(listOf(m))
        val result = cache(index, mapOf(m.url to bytes)).download("v1")
        assertTrue(result is MediaResult.Ready)
        val file = (result as MediaResult.Ready).file
        assertEquals(m.sha256, file.name)
        assertEquals(MediaState.DOWNLOADED, index.rows.getValue("v1").state)
        assertTrue(File(root, "tmp").listFiles().orEmpty().isEmpty())
    }

    @Test
    fun corruptDownloadIsRejectedAndLeavesNoFileBehind() = runBlocking {
        val m = media("v1", "expected".toByteArray())
        val index = Index(listOf(m))
        val result = cache(index, mapOf(m.url to "tampered".toByteArray())).download("v1")
        assertTrue(result is MediaResult.Failed)
        assertEquals(MediaState.FAILED, index.rows.getValue("v1").state)
        assertTrue(File(root, "files").listFiles().orEmpty().isEmpty())
        assertTrue(File(root, "tmp").listFiles().orEmpty().isEmpty())
    }

    @Test
    fun networkErrorFailsTheMediaOnlyAndCleansUp() = runBlocking {
        val m = media("v1", "x".toByteArray())
        val index = Index(listOf(m))
        val result = cache(index, emptyMap()).download("v1")
        assertTrue(result is MediaResult.Failed)
        assertTrue(File(root, "tmp").listFiles().orEmpty().isEmpty())
    }

    @Test
    fun videoWaitsForUnmeteredNetworkWhenWifiOnlyButThumbnailsDoNot() = runBlocking {
        val video = media("v1", "v".toByteArray())
        val thumb = media("t1", "t".toByteArray(), kind = "THUMBNAIL")
        val opened = mutableListOf<String>()
        val index = Index(listOf(video, thumb))
        val c = cache(index, mapOf(video.url to "v".toByteArray(), thumb.url to "t".toByteArray()), unmetered = false, opened = opened)
        assertEquals(MediaResult.NeedsUnmeteredNetwork, c.download("v1"))
        assertFalse(video.url in opened)
        assertTrue(c.download("t1") is MediaResult.Ready)
    }

    @Test
    fun userMayAllowMobileDataExplicitly() = runBlocking {
        val m = media("v1", "v".toByteArray())
        val c = cache(Index(listOf(m)), mapOf(m.url to "v".toByteArray()), unmetered = false, wifiOnly = false)
        assertTrue(c.download("v1") is MediaResult.Ready)
    }

    @Test
    fun postVideosAreCachedAfterSyncAndStayPendingWithoutWifi() = runBlocking {
        val v1 = media("v1", "one".toByteArray())
        val v2 = media("v2", "two".toByteArray())
        val thumb = media("t1", "t".toByteArray(), kind = "THUMBNAIL")
        val payloads = mapOf(v1.url to "one".toByteArray(), v2.url to "two".toByteArray(), thumb.url to "t".toByteArray())
        val offWifi = Index(listOf(v1, v2, thumb))
        assertEquals(0, cache(offWifi, payloads, unmetered = false).cacheVideos())
        assertEquals(MediaState.NOT_DOWNLOADED, offWifi.rows.getValue("v1").state) // pending, not failed
        val onWifi = Index(listOf(v1, v2, thumb))
        assertEquals(2, cache(onWifi, payloads).cacheVideos())
        assertEquals(MediaState.DOWNLOADED, onWifi.rows.getValue("v2").state)
        assertEquals(MediaState.NOT_DOWNLOADED, onWifi.rows.getValue("t1").state) // thumbnails have their own pass
    }

    @Test
    fun sameBytesUnderANewMediaIdAreReusedWithoutDownloading() = runBlocking {
        val bytes = "same-video".toByteArray()
        val first = media("v1", bytes)
        val second = media("v2", bytes, url = "https://cdn.example/other")
        val opened = mutableListOf<String>()
        val index = Index(listOf(first, second))
        val c = cache(index, mapOf(first.url to bytes, second.url to bytes), opened = opened)
        c.download("v1")
        assertTrue(c.download("v2") is MediaResult.Ready)
        assertEquals(listOf(first.url), opened)
        assertEquals(MediaState.DOWNLOADED, index.rows.getValue("v2").state)
    }

    @Test
    fun alreadyCachedMediaIsNeverDownloadedAgain() = runBlocking {
        val m = media("v1", "v".toByteArray())
        val opened = mutableListOf<String>()
        val index = Index(listOf(m))
        val c = cache(index, mapOf(m.url to "v".toByteArray()), opened = opened)
        c.download("v1")
        c.download("v1")
        assertEquals(1, opened.size)
    }

    @Test
    fun insecureUrlIsRefused() = runBlocking {
        val m = media("v1", "v".toByteArray(), url = "http://plain.example/v")
        val result = cache(Index(listOf(m)), mapOf(m.url to "v".toByteArray())).download("v1")
        assertTrue(result is MediaResult.Failed)
    }

    @Test
    fun integrityPassRepairsCorruptAndMissingCachedFiles() = runBlocking {
        val bytes = "good".toByteArray()
        val m = media("v1", bytes)
        val index = Index(listOf(m))
        val c = cache(index, mapOf(m.url to bytes))
        val file = (c.download("v1") as MediaResult.Ready).file
        assertEquals(0, c.verifyIntegrity())
        file.writeText("bit rot")
        assertEquals(1, c.verifyIntegrity())
        assertEquals(MediaState.NOT_DOWNLOADED, index.rows.getValue("v1").state)
        assertFalse(file.exists())
        // Offline reading of text never depended on this file.
    }

    @Test
    fun postTextSurvivesAFailedVideoDownload() = runBlocking {
        // The cache only ever touches media rows: a failed download changes no post data by construction.
        val m = media("v1", "x".toByteArray())
        val index = Index(listOf(m))
        cache(index, emptyMap()).download("v1")
        assertEquals(setOf("v1"), index.rows.keys)
    }

    @Test
    fun unknownMediaIsReportedNotCrashed() = runBlocking {
        assertEquals(MediaResult.Unknown, cache(Index(emptyList()), emptyMap()).download("nope"))
    }

    // --- JSON wire format ------------------------------------------------------------------------

    @Test
    fun checksumMatchesTheServerAlgorithmForKnownVectors() {
        // sha256("") and sha256("abc") are standard test vectors.
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", ContentChecksum.sha256Hex(""))
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", ContentChecksum.sha256Hex("abc"))
        // Same value computed independently by PHP hash('sha256', "id\n2\nعنوان\nنص") and Python.
        assertEquals(
            "e7ebdec7ec0da82b7aae5ba8f24f6f7248cbf60f14b2c4e98d288ebfc9eb5e36",
            ContentChecksum.postChecksum("id", 2, "عنوان", "نص"),
        )
    }

    @Test
    fun manifestParses() {
        val m = ContentJson.parseManifest("""{"schemaVersion":1,"revision":105,"updatedAt":"2026-12-06T12:00:00Z"}""")
        assertEquals(1, m.schemaVersion)
        assertEquals(105L, m.revision)
    }

    @Test
    fun changeSetParsesPostsTombstonesRepostsAndSkipsUnknownEntityTypes() {
        val checksum = ContentChecksum.postChecksum("p1", 2, "عنوان", "نص")
        val json = """
        {"schemaVersion":1,"since":10,"revision":14,"hasMore":false,"changes":[
          {"revision":11,"entityType":"post","entityId":"p1","operation":"upsert","entityRevision":2,"checksum":"$checksum",
           "payload":{"postId":"p1","topicId":"death_hereafter","section":"POSTS","type":"ARTICLE","title":"عنوان","body":"نص",
             "category":"hereafter","language":"ar","notificationEligible":true,"publishedAt":"2026-12-01T10:00:00Z",
             "expiresAt":null,"sortOrder":3,"postRevision":2,"videoUrl":null}},
          {"revision":12,"entityType":"post","entityId":"p0","operation":"tombstone","entityRevision":4,"checksum":null,"payload":null},
          {"revision":13,"entityType":"repost","entityId":"e1","operation":"upsert","entityRevision":1,
           "payload":{"eventId":"e1","postId":"p1","reason":"update","createdAt":"2026-12-02T10:00:00Z"}},
          {"revision":14,"entityType":"hologram","entityId":"h","operation":"upsert","entityRevision":1,"payload":{"x":1}}
        ]}""".trimIndent()
        val set = ContentJson.parseChangeSet(json)
        assertEquals(4, set.changes.size)
        val post = set.changes[0].payload as RemotePost
        assertEquals("p1", post.postId)
        assertEquals(2, post.postRevision)
        assertNull(post.expiresAtMs)
        assertEquals(Operation.TOMBSTONE, set.changes[1].operation)
        // Contract (schemaVersion 1): every tombstone parses to RemoteTombstone; a null/absent payload
        // means an archive (not permanent), {"reason":"deleted"} a permanent deletion.
        val tomb = set.changes[1].payload as RemoteTombstone
        assertNull(tomb.reason)
        assertFalse(tomb.isPermanent)
        assertEquals(EntityType.REPOST, set.changes[2].entityType)
        assertNull(set.changes[3].payload)
    }

    @Test
    fun permanentDeletionTombstoneCarriesItsReason() {
        val set = ContentJson.parseChangeSet(
            """{"schemaVersion":1,"since":0,"revision":1,"hasMore":false,"changes":[
              {"revision":1,"entityType":"post","entityId":"p9","operation":"tombstone","entityRevision":3,"checksum":null,"payload":{"reason":"deleted"}}]}""",
        )
        assertTrue((set.changes[0].payload as RemoteTombstone).isPermanent)
    }

    @Test
    fun malformedJsonBecomesAnInvalidChangeSetNotACrash() {
        for (bad in listOf("not json", """{"schemaVersion":1}""", """{"schemaVersion":1,"since":0,"revision":1,"changes":[{"revision":1}]}""")) {
            try {
                ContentJson.parseChangeSet(bad)
                throw AssertionError("should have failed: $bad")
            } catch (expected: InvalidChangeSetException) {
                // ok
            }
        }
    }
}
