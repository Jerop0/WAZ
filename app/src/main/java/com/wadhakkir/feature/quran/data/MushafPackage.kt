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
    data object NotInstalled : MushafInstallState
    data class Partial(val verifiedPages: Int, val totalPages: Int) : MushafInstallState
    data class Installed(val index: MushafIndex) : MushafInstallState
}

sealed interface MushafInstallResult {
    data class Installed(val index: MushafIndex) : MushafInstallResult
    data class Failed(val reason: String, val verifiedPages: Int) : MushafInstallResult
}

/**
 * The offline 604-page Mushaf package on disk (app-private storage).
 *
 * Layout: `<root>/<edition>/manifest.json`, `<root>/<edition>/pages/NNN.webp`, and an `installed`
 * marker written only after EVERY page has been downloaded and matched its published SHA-256.
 * The marker records the manifest hash, so a different or edited manifest never counts as installed.
 */
class MushafPackageStore(private val root: File, val edition: String = DEFAULT_EDITION) {
    private val dir: File get() = File(root, edition)
    val manifestFile: File get() = File(dir, "manifest.json")
    private val marker: File get() = File(dir, "installed")

    fun pageFile(page: Int): File = File(dir, "pages/%03d.webp".format(page))

    /** Cheap check for the reader: marker, manifest and all 604 files with their published sizes. */
    fun state(): MushafInstallState {
        val index = runCatching { MushafIndex.parse(manifestFile.readText()) }.getOrNull()
            ?: return MushafInstallState.NotInstalled
        val present = index.pages.count { p -> pageFile(p.page).let { it.isFile && it.length() == p.bytes } }
        val markerOk = marker.isFile && marker.readText().trim() == ContentChecksum.sha256Hex(manifestFile)
        return if (markerOk && present == index.pageCount) MushafInstallState.Installed(index)
        else MushafInstallState.Partial(present, index.pageCount)
    }

    internal fun dir(): File = dir
    internal fun markInstalled() = marker.writeText(ContentChecksum.sha256Hex(manifestFile))
    internal fun clearMarker() { marker.delete() }

    companion object {
        const val DEFAULT_EDITION = "kfgqpc-madinah-hafs-v39"
    }
}

/**
 * Downloads and verifies the package. Resumable: pages already on disk with the right hash are kept,
 * so an interrupted install continues where it stopped. A failure never deletes verified pages and
 * never marks the package installed; the text reader remains the fallback meanwhile.
 */
class MushafInstaller(
    private val store: MushafPackageStore,
    private val baseUrl: String,
    private val fetcher: MediaFetcher,
) {
    suspend fun install(onProgress: suspend (verified: Int, total: Int) -> Unit = { _, _ -> }): MushafInstallResult {
        var verified = 0
        try {
            val dir = store.dir().apply { mkdirs() }
            File(dir, "pages").mkdirs()
            val tmpManifest = File(dir, "manifest.json.part")
            download("$baseUrl/mushaf/${store.edition}/manifest", tmpManifest, maxBytes = MAX_MANIFEST_BYTES)
            val index = try {
                MushafIndex.parse(tmpManifest.readText())
            } catch (e: Exception) {
                tmpManifest.delete()
                return MushafInstallResult.Failed("invalid manifest", 0)
            }
            if (index.edition != store.edition) {
                tmpManifest.delete()
                return MushafInstallResult.Failed("unexpected edition", 0)
            }
            val oldManifest = store.manifestFile
            if (!oldManifest.isFile || ContentChecksum.sha256Hex(oldManifest) != ContentChecksum.sha256Hex(tmpManifest)) {
                store.clearMarker()
                oldManifest.delete()
                if (!tmpManifest.renameTo(oldManifest)) throw IOException("could not store manifest")
            } else {
                tmpManifest.delete()
            }

            for (p in index.pages) {
                coroutineContext.ensureActive()
                val target = store.pageFile(p.page)
                if (!(target.isFile && target.length() == p.bytes && ContentChecksum.sha256Hex(target) == p.sha256)) {
                    val part = File(target.parentFile, target.name + ".part")
                    download("$baseUrl/mushaf/${store.edition}/${p.file}", part, maxBytes = p.bytes)
                    if (part.length() != p.bytes || ContentChecksum.sha256Hex(part) != p.sha256) {
                        part.delete()
                        return MushafInstallResult.Failed("checksum mismatch on page ${p.page}", verified)
                    }
                    target.delete()
                    if (!part.renameTo(target)) throw IOException("could not store page ${p.page}")
                }
                verified++
                onProgress(verified, index.pageCount)
            }
            store.markInstalled()
            return MushafInstallResult.Installed(index)
        } catch (e: IOException) {
            return MushafInstallResult.Failed("download failed", verified)
        }
    }

    private fun download(url: String, dest: File, maxBytes: Long) {
        fetcher.open(url).use { input ->
            dest.outputStream().use { out ->
                val buffer = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    total += n
                    if (total > maxBytes) {
                        out.close()
                        dest.delete()
                        throw IOException("larger than declared")
                    }
                    out.write(buffer, 0, n)
                }
            }
        }
    }

    private companion object {
        const val MAX_MANIFEST_BYTES = 1L * 1024 * 1024
    }
}
