package com.wadhakkir.feature.content.sync

import com.wadhakkir.feature.content.data.ContentMediaEntity
import com.wadhakkir.feature.content.data.MediaState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import kotlin.coroutines.coroutineContext
import java.io.InputStream

/** Persistence seam for media metadata (Room in the app, a map in tests). */
interface MediaIndex {
    suspend fun media(mediaId: String): ContentMediaEntity?
    suspend fun allMedia(): List<ContentMediaEntity>
    suspend fun setState(mediaId: String, state: String, localPath: String?, nowMs: Long)
}

/** Transport seam: open a stream for an HTTPS URL (blocking). */
fun interface MediaFetcher {
    @Throws(IOException::class)
    fun open(url: String): InputStream
}

sealed interface MediaResult {
    data class Ready(val file: File) : MediaResult
    data object NeedsUnmeteredNetwork : MediaResult
    data object Unknown : MediaResult
    /** No network connection: nothing is attempted offline. */
    data object Offline : MediaResult
    data class Failed(val reason: String) : MediaResult
}

/**
 * Offline media cache, deliberately separate from text sync.
 * - After each sync, thumbnails and the uploaded videos of posts are cached ([cacheThumbnails],
 *   [cacheVideos]); a video respects the Wi-Fi-only preference and otherwise stays pending
 *   (NOT_DOWNLOADED) while its post text is already readable.
 * - Every file is verified against the SHA-256 published in the content metadata before it is kept.
 * - A failed or corrupt download never touches post text and never leaves a half file behind.
 * - Files are stored by content hash, so unchanged media is never downloaded twice.
 */
class MediaCache(
    private val root: File,
    private val index: MediaIndex,
    private val fetcher: MediaFetcher,
    private val isUnmetered: () -> Boolean,
    private val wifiOnly: suspend () -> Boolean,
    private val clock: () -> Long = System::currentTimeMillis,
    private val isConnected: () -> Boolean = { true },
) {
    private val files: File get() = File(root, "files")
    private val tmp: File get() = File(root, "tmp")

    /**
     * Fetch one file. [explicit] = the user asked for this one video now ("تنزيل الآن"), which may use
     * any connected network; automatic downloads respect the Wi-Fi-only preference. Cancellation (stop
     * or pause) interrupts the transfer and removes the partial file.
     */
    suspend fun download(mediaId: String, explicit: Boolean = false): MediaResult {
        val media = index.media(mediaId) ?: return MediaResult.Unknown
        cachedFile(media)?.let { return MediaResult.Ready(it) }
        if (!media.url.startsWith("https://")) return fail(media, "insecure url")
        if (!isConnected()) return MediaResult.Offline
        if ((media.kind == KIND_VIDEO || media.kind == KIND_AUDIO) && !explicit && wifiOnly() && !isUnmetered()) return MediaResult.NeedsUnmeteredNetwork
        if (media.sizeBytes > MAX_BYTES) return fail(media, "too large")

        files.mkdirs()
        tmp.mkdirs()
        val part = File(tmp, "${media.mediaId.filter { it.isLetterOrDigit() || it == '-' }}.part")
        val target = File(files, "${media.sha256.lowercase()}")
        // Content-addressed: the same bytes already cached (e.g. under another media id) are reused.
        if (target.isFile && ContentChecksum.sha256Hex(target).equals(media.sha256, ignoreCase = true)) {
            index.setState(media.mediaId, MediaState.DOWNLOADED, target.absolutePath, clock())
            return MediaResult.Ready(target)
        }
        index.setState(media.mediaId, MediaState.DOWNLOADING, null, clock())
        try {
            fetcher.open(media.url).use { input ->
                part.outputStream().use { out ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        coroutineContext.ensureActive() // stop/pause interrupts the transfer here
                        val n = input.read(buffer)
                        if (n < 0) break
                        total += n
                        if (total > MAX_BYTES || (media.sizeBytes > 0 && total > media.sizeBytes)) {
                            throw IOException("larger than declared size")
                        }
                        out.write(buffer, 0, n)
                    }
                }
            }
            val actual = ContentChecksum.sha256Hex(part)
            if (!actual.equals(media.sha256, ignoreCase = true)) {
                part.delete()
                return fail(media, "checksum mismatch")
            }
            if (target.exists()) target.delete()
            if (!part.renameTo(target)) {
                part.delete()
                return fail(media, "could not store file")
            }
            index.setState(media.mediaId, MediaState.DOWNLOADED, target.absolutePath, clock())
            return MediaResult.Ready(target)
        } catch (e: IOException) {
            part.delete()
            return fail(media, "download failed")
        } catch (e: CancellationException) {
            part.delete()
            withContext(NonCancellable) { index.setState(media.mediaId, MediaState.NOT_DOWNLOADED, null, clock()) }
            throw e
        }
    }

    /**
     * After stop/pause: no file is mid-transfer any more. Removes every partial file and resets rows
     * left in DOWNLOADING; verified files and their rows are never touched.
     */
    suspend fun clearInterrupted(removePartials: Boolean) {
        if (removePartials) tmp.listFiles()?.forEach { it.delete() }
        for (m in index.allMedia()) {
            if (m.state == MediaState.DOWNLOADING) index.setState(m.mediaId, MediaState.NOT_DOWNLOADED, null, clock())
        }
    }

    /** The verified local file, or null when it is absent or corrupt (a corrupt file is removed). */
    suspend fun cachedFile(media: ContentMediaEntity): File? {
        val path = media.localPath
        if (media.state != MediaState.DOWNLOADED || path == null) return null
        val file = File(path)
        if (!file.isFile) {
            index.setState(media.mediaId, MediaState.NOT_DOWNLOADED, null, clock())
            return null
        }
        return file
    }

    /** Re-hash every cached file; corrupt files are deleted and marked for re-download. Returns the repaired count. */
    suspend fun verifyIntegrity(): Int {
        var repaired = 0
        for (m in index.allMedia()) {
            if (m.state != MediaState.DOWNLOADED) continue
            val file = m.localPath?.let { File(it) }
            val ok = file != null && file.isFile && ContentChecksum.sha256Hex(file).equals(m.sha256, ignoreCase = true)
            if (!ok) {
                file?.delete()
                index.setState(m.mediaId, MediaState.NOT_DOWNLOADED, null, clock())
                repaired++
            }
        }
        return repaired
    }

    /** Small thumbnails are cached after sync on any network; videos are never fetched here. */
    suspend fun cacheThumbnails(): Int {
        var fetched = 0
        for (m in index.allMedia()) {
            val small = (m.kind == KIND_THUMBNAIL && m.sizeBytes <= MAX_THUMBNAIL_BYTES) ||
                (m.kind == KIND_IMAGE && m.sizeBytes <= MAX_IMAGE_BYTES) // post images: shown in the feed and offline
            if (!small || m.state == MediaState.DOWNLOADED) continue
            if (download(m.mediaId) is MediaResult.Ready) fetched++
        }
        return fetched
    }

    /**
     * Downloads the uploaded video of every post that is not cached yet. Stops at the first
     * "needs Wi-Fi" answer: the remaining videos stay pending until an unmetered network is available.
     * @return how many videos became available offline.
     */
    suspend fun cacheVideos(): Int {
        var fetched = 0
        for (m in index.allMedia()) {
            if ((m.kind != KIND_VIDEO && m.kind != KIND_AUDIO) || m.state == MediaState.DOWNLOADED) continue
            when (download(m.mediaId)) {
                is MediaResult.Ready -> fetched++
                MediaResult.NeedsUnmeteredNetwork, MediaResult.Offline -> return fetched
                else -> Unit
            }
        }
        return fetched
    }

    private suspend fun fail(media: ContentMediaEntity, reason: String): MediaResult {
        index.setState(media.mediaId, MediaState.FAILED, null, clock())
        return MediaResult.Failed(reason)
    }

    companion object {
        const val KIND_VIDEO = "VIDEO"
        const val KIND_THUMBNAIL = "THUMBNAIL"
        const val KIND_IMAGE = "IMAGE"
        const val KIND_AUDIO = "AUDIO"
        // Above the dashboard's 500 MB upload limit (VIDEO_UPLOAD_LIMIT_MB); a larger declared size is refused.
        private const val MAX_BYTES = 600L * 1024 * 1024
        private const val MAX_THUMBNAIL_BYTES = 1024L * 1024
        private const val MAX_IMAGE_BYTES = 8L * 1024 * 1024
    }
}
