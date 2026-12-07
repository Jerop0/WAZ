package com.wadhakkir.content

import com.wadhakkir.feature.content.data.ContentMediaEntity
import com.wadhakkir.feature.content.data.MediaState
import com.wadhakkir.feature.content.sync.ContentChecksum
import com.wadhakkir.feature.content.sync.DownloadControl
import com.wadhakkir.feature.content.sync.MediaCache
import com.wadhakkir.feature.content.sync.MediaFetcher
import com.wadhakkir.feature.content.sync.MediaIndex
import com.wadhakkir.feature.content.sync.MediaResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.nio.file.Files

/** User control of video downloads: never offline, explicit "download now", stop/pause cleanup. */
class MediaDownloadControlTest {
    private lateinit var root: File

    @Before fun setUp() { root = Files.createTempDirectory("media-control-test").toFile() }
    @After fun tearDown() { root.deleteRecursively() }

    private class Index(initial: List<ContentMediaEntity>) : MediaIndex {
        val rows = initial.associateBy { it.mediaId }.toMutableMap()
        override suspend fun media(mediaId: String) = rows[mediaId]
        override suspend fun allMedia() = rows.values.toList()
        override suspend fun setState(mediaId: String, state: String, localPath: String?, nowMs: Long) {
            rows[mediaId] = rows.getValue(mediaId).copy(state = state, localPath = localPath, updatedAtMs = nowMs)
        }
    }

    private fun media(id: String, bytes: ByteArray, state: String = MediaState.NOT_DOWNLOADED, path: String? = null) =
        ContentMediaEntity(id, "p1", "VIDEO", "https://cdn.example/$id", ContentChecksum.sha256Hex(bytes), bytes.size.toLong(), state, path, 0L)

    private fun cache(
        index: Index, fetcher: MediaFetcher, connected: Boolean = true, unmetered: Boolean = true, wifiOnly: Boolean = true,
    ) = MediaCache(root, index, fetcher, isUnmetered = { unmetered }, wifiOnly = { wifiOnly }, clock = { 7L }, isConnected = { connected })

    @Test
    fun nothingIsDownloadedWhileOffline() = runBlocking {
        val m = media("v1", "v".toByteArray())
        val index = Index(listOf(m))
        val opened = mutableListOf<String>()
        val c = cache(index, MediaFetcher { opened += it; ByteArrayInputStream("v".toByteArray()) }, connected = false)
        assertEquals(MediaResult.Offline, c.download("v1", explicit = true))
        assertEquals(0, c.cacheVideos())
        assertTrue(opened.isEmpty())
        assertEquals(MediaState.NOT_DOWNLOADED, index.rows.getValue("v1").state)
    }

    @Test
    fun anExplicitDownloadMayUseMobileDataButAutomaticOnesWaitForWifi() = runBlocking {
        val bytes = "video".toByteArray()
        val index = Index(listOf(media("v1", bytes)))
        val c = cache(index, MediaFetcher { ByteArrayInputStream(bytes) }, unmetered = false, wifiOnly = true)
        assertEquals(MediaResult.NeedsUnmeteredNetwork, c.download("v1"))
        assertTrue(c.download("v1", explicit = true) is MediaResult.Ready)
        assertEquals(MediaState.DOWNLOADED, index.rows.getValue("v1").state)
    }

    @Test
    fun stoppingMidTransferRemovesThePartialFileAndResetsTheState() = runBlocking {
        val bytes = ByteArray(512 * 1024) { 1 }
        val index = Index(listOf(media("v1", bytes)))
        lateinit var job: Job
        val stream = object : InputStream() {
            var sent = 0
            override fun read(): Int = throw UnsupportedOperationException()
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (sent > 0) job.cancel() // the user pressed stop while bytes were flowing
                val n = minOf(len, 64 * 1024)
                sent += n
                return n
            }
        }
        val c = cache(index, MediaFetcher { stream })
        val deferred = async { c.download("v1") }
        job = deferred
        val outcome = runCatching { deferred.await() }
        assertTrue(outcome.exceptionOrNull() is CancellationException)
        assertEquals(MediaState.NOT_DOWNLOADED, index.rows.getValue("v1").state)
        assertTrue(File(root, "tmp").listFiles().orEmpty().isEmpty())
        assertTrue(File(root, "files").listFiles().orEmpty().isEmpty())
    }

    @Test
    fun stopClearsPartialsAndInFlightRowsButKeepsVerifiedVideos() = runBlocking {
        val done = File(root, "files").apply { mkdirs() }.resolve("abc").apply { writeText("ok") }
        File(root, "tmp").apply { mkdirs() }.resolve("v2.part").writeText("half")
        val index = Index(
            listOf(
                media("v1", "ok".toByteArray(), MediaState.DOWNLOADED, done.absolutePath),
                media("v2", "x".toByteArray(), MediaState.DOWNLOADING),
            ),
        )
        cache(index, MediaFetcher { throw AssertionError("no network use") }).clearInterrupted(removePartials = true)
        assertEquals(MediaState.DOWNLOADED, index.rows.getValue("v1").state)
        assertTrue(done.isFile)
        assertEquals(MediaState.NOT_DOWNLOADED, index.rows.getValue("v2").state)
        assertTrue(File(root, "tmp").listFiles().orEmpty().isEmpty())
    }

    @Test
    fun downloadControlParsesSafely() {
        assertEquals(DownloadControl.ACTIVE, DownloadControl.parse(null))
        assertEquals(DownloadControl.STOPPED, DownloadControl.parse("STOPPED"))
        assertEquals(DownloadControl.ACTIVE, DownloadControl.parse("garbage"))
    }
}
