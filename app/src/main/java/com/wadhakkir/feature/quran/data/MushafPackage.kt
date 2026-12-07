package com.wadhakkir.feature.quran.data

import com.wadhakkir.feature.content.sync.ContentChecksum
import com.wadhakkir.feature.content.sync.MediaFetcher
import com.wadhakkir.feature.quran.domain.MushafIndex
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.IOException
import kotlin.coroutines.coroutineContext

/** Install state of the offline page package. Only [Installed] means "the full Mushaf is offline". */
sealed interface MushafInstallState {
    data class NotInstalled(val presentPages: Int, val totalPages: Int, val remainingBytes: Long) : MushafInstallState
    data class Installed(val index: MushafIndex) : MushafInstallState
}

enum class MushafFailure { NETWORK, CHECKSUM, STORAGE }

sealed interface MushafInstallResult {
    data class Installed(val index: MushafIndex) : MushafInstallResult
    data class Failed(val reason: MushafFailure, val verifiedPages: Int, val missingBytes: Long = 0) : MushafInstallResult
}

data class MushafProgress(val verifiedPages: Int, val totalPages: Int, val verifiedBytes: Long, val totalBytes: Long)

/**
 * The offline 604-page Mushaf on disk (app-private `filesDir`).
 *
 * The page list and every page's SHA-256 come from the manifest BUNDLED in the APK ([index]); nothing
 * downloaded can change them. Layout: `<root>/<edition>/pages/NNN.webp` plus an `installed` marker that
 * is written only after all 604 pages matched their pinned hashes. The marker names the edition and the
 * pinned manifest hash, so a different edition or manifest never counts as installed.
 */
class MushafPackageStore(
    private val root: File,
    private val indexProvider: () -> MushafIndex,
    private val manifestSha256: () -> String,
) {
    val index: MushafIndex get() = indexProvider()
    private val dir: File get() = File(root, index.edition)
    private val marker: File get() = File(dir, "installed")
    private fun markerText(): String = index.edition + ":" + manifestSha256()

    fun pageFile(page: Int): File = File(dir, "pages/%03d.webp".format(page))

    /** Cheap check (no hashing): marker plus all 604 files with their pinned sizes. Call off the main thread. */
    fun state(): MushafInstallState {
        val idx = index
        val missing = idx.pages.filterNot { p -> pageFile(p.page).let { it.isFile && it.length() == p.bytes } }
        val markerOk = marker.isFile && marker.readText().trim() == markerText()
        return if (markerOk && missing.isEmpty()) {
            MushafInstallState.Installed(idx)
        } else {
            MushafInstallState.NotInstalled(idx.pageCount - missing.size, idx.pageCount, missing.sumOf { it.bytes })
        }
    }

    internal fun dir(): File = dir
    internal fun markInstalled() = marker.writeText(markerText())
    internal fun clearMarker() { marker.delete() }

    /** Removes page folders of other (older) editions once this one is installed. */
    internal fun removeOtherEditions() {
        root.listFiles()?.filter { it.isDirectory && it.name != index.edition }?.forEach { it.deleteRecursively() }
    }
}

/**
 * Downloads and verifies all 604 pages. Resumable: pages already on disk with the pinned hash are kept,
 * so an interrupted install continues where it stopped, and a verified install is never downloaded
 * again. A failure never deletes verified pages and never marks the package installed.
 */
class MushafInstaller(
    private val store: MushafPackageStore,
    private val baseUrl: String,
    private val fetcher: MediaFetcher,
    private val usableBytes: (File) -> Long = { it.usableSpace },
) {
    suspend fun install(onProgress: suspend (MushafProgress) -> Unit = {}): MushafInstallResult {
        val index = store.index
        if (store.state() is MushafInstallState.Installed) return MushafInstallResult.Installed(index)
        store.clearMarker()
        val pagesDir = File(store.dir(), "pages").apply { mkdirs() }

        // Verify what is already on disk; only the rest is downloaded.
        val missing = index.pages.filterNot { p -> verified(store.pageFile(p.page), p.sha256, p.bytes) }
        var verifiedPages = index.pageCount - missing.size
        var verifiedBytes = index.totalBytes - missing.sumOf { it.bytes }
        onProgress(MushafProgress(verifiedPages, index.pageCount, verifiedBytes, index.totalBytes))

        val needed = missing.sumOf { it.bytes }
        if (needed > 0 && usableBytes(pagesDir) < needed + STORAGE_MARGIN_BYTES) {
            return MushafInstallResult.Failed(MushafFailure.STORAGE, verifiedPages, needed + STORAGE_MARGIN_BYTES)
        }

        for (p in missing) {
            coroutineContext.ensureActive()
            val target = store.pageFile(p.page)
            val part = File(pagesDir, target.name + ".part")
            try {
                download("$baseUrl/mushaf/${index.edition}/${p.file}", part, maxBytes = p.bytes)
            } catch (e: IOException) {
                part.delete()
                return MushafInstallResult.Failed(MushafFailure.NETWORK, verifiedPages)
            }
            if (!verified(part, p.sha256, p.bytes)) {
                part.delete()
                return MushafInstallResult.Failed(MushafFailure.CHECKSUM, verifiedPages)
            }
            target.delete()
            if (!part.renameTo(target)) {
                part.delete()
                return MushafInstallResult.Failed(MushafFailure.STORAGE, verifiedPages, p.bytes)
            }
            verifiedPages++
            verifiedBytes += p.bytes
            onProgress(MushafProgress(verifiedPages, index.pageCount, verifiedBytes, index.totalBytes))
        }

        // Final gate: every page re-checked against its pinned hash before the package counts as offline.
        if (index.pages.any { !verified(store.pageFile(it.page), it.sha256, it.bytes) }) {
            return MushafInstallResult.Failed(MushafFailure.CHECKSUM, verifiedPages)
        }
        store.markInstalled()
        store.removeOtherEditions()
        return MushafInstallResult.Installed(index)
    }

    private fun verified(file: File, sha256: String, bytes: Long): Boolean =
        file.isFile && file.length() == bytes && ContentChecksum.sha256Hex(file) == sha256

    private fun download(url: String, dest: File, maxBytes: Long) {
        fetcher.open(url).use { input ->
            dest.outputStream().use { out ->
                val buffer = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    total += n
                    if (total > maxBytes) throw IOException("larger than pinned size")
                    out.write(buffer, 0, n)
                }
            }
        }
    }

    private companion object {
        const val STORAGE_MARGIN_BYTES = 20L * 1024 * 1024
    }
}
