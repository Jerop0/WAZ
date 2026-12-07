package com.wadhakkir.quran

import com.wadhakkir.feature.content.sync.ContentChecksum
import com.wadhakkir.feature.content.sync.MediaFetcher
import com.wadhakkir.feature.quran.data.MushafFailure
import com.wadhakkir.feature.quran.data.MushafInstallResult
import com.wadhakkir.feature.quran.data.MushafInstallState
import com.wadhakkir.feature.quran.data.MushafInstaller
import com.wadhakkir.feature.quran.data.MushafPackageStore
import com.wadhakkir.feature.quran.domain.MushafIndex
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException

/** Installer and store behaviour against a synthetic (but structurally valid) pinned 604-page manifest. */
class MushafPackageTest {
    @get:Rule val tmp = TemporaryFolder()

    private val edition = "test-edition-v1"
    private val pageBytes: Map<Int, ByteArray> = (1..604).associateWith { "page-$it".toByteArray() }

    /**
     * Synthetic but valid layout: page 1 = sura 1 (7 ayat); page s = sura s for s in 2..113 (10 ayat each);
     * sura 114 holds the remaining ayat and spans pages 114..604, 10 ayat per page.
     */
    private fun manifest(): String {
        val counts = List(114) { i -> if (i == 0) 7 else 10 }.toMutableList()
        counts[113] = 6236 - counts.subList(0, 113).sum()
        val arr = JSONArray()
        for (n in 1..604) {
            val (sura, aya) = if (n <= 114) n to 1 else 114 to 1 + (n - 114) * 10
            arr.put(
                JSONObject().put("page", n).put("file", "pages/%03d.webp".format(n))
                    .put("sha256", ContentChecksum.sha256Hex(pageBytes.getValue(n))).put("bytes", pageBytes.getValue(n).size)
                    .put("width", 1440).put("height", 2058).put("firstSura", sura).put("firstAya", aya),
            )
        }
        return JSONObject().put("edition", edition).put("pageCount", 604).put("pages", arr)
            .put("suraAyahCounts", JSONArray(counts)).put("suraStartPages", JSONArray((1..114).toList()))
            .put("juzStartPages", JSONArray((0 until 30).map { 1 + it * 20 }))
            .put("totalBytes", pageBytes.values.sumOf { it.size }).toString()
    }

    private val json by lazy { manifest() }

    private fun store(root: File = tmp.root) =
        MushafPackageStore(root, { MushafIndex.parse(json) }, { ContentChecksum.sha256Hex(json) })

    private class FakeFetcher(
        val pages: Map<Int, ByteArray>,
        val failOn: Set<Int> = emptySet(),
        val corrupt: Set<Int> = emptySet(),
    ) : MediaFetcher {
        val requested = mutableListOf<String>()
        override fun open(url: String): java.io.InputStream {
            requested += url
            val n = Regex("pages/(\\d{3})\\.webp$").find(url)!!.groupValues[1].toInt()
            if (n in failOn) throw IOException("network")
            return ByteArrayInputStream(if (n in corrupt) "xxxx-$n".toByteArray() else pages.getValue(n))
        }
    }

    private fun installer(store: MushafPackageStore, fetcher: MediaFetcher, free: Long = Long.MAX_VALUE) =
        MushafInstaller(store, "https://x/api/v1", fetcher, usableBytes = { free })

    @Test
    fun installVerifiesEveryPageAndOnlyThenReportsInstalled() = runTest {
        val store = store()
        assertTrue(store.state() is MushafInstallState.NotInstalled)
        val fetcher = FakeFetcher(pageBytes)
        assertTrue(installer(store, fetcher).install() is MushafInstallResult.Installed)
        assertTrue(store.state() is MushafInstallState.Installed)
        assertEquals("page-50", store.pageFile(50).readText())
        assertEquals(604, fetcher.requested.size)
        assertTrue(fetcher.requested.all { it.startsWith("https://x/api/v1/mushaf/$edition/pages/") })
    }

    @Test
    fun anInstalledPackageIsNeverDownloadedAgain() = runTest {
        val store = store()
        installer(store, FakeFetcher(pageBytes)).install()
        val again = FakeFetcher(pageBytes)
        assertTrue(installer(store, again).install() is MushafInstallResult.Installed)
        assertTrue(again.requested.isEmpty())
    }

    @Test
    fun aCorruptPageIsRejectedAndThePackageIsNotInstalled() = runTest {
        val store = store()
        val result = installer(store, FakeFetcher(pageBytes, corrupt = setOf(300))).install()
        assertEquals(MushafFailure.CHECKSUM, (result as MushafInstallResult.Failed).reason)
        assertEquals(299, result.verifiedPages)
        assertFalse(store.pageFile(300).exists())
        val state = store.state() as MushafInstallState.NotInstalled
        assertEquals(299, state.presentPages)
    }

    @Test
    fun anInterruptedInstallResumesWithoutRedownloadingVerifiedPages() = runTest {
        val store = store()
        val first = installer(store, FakeFetcher(pageBytes, failOn = setOf(400))).install()
        assertEquals(MushafFailure.NETWORK, (first as MushafInstallResult.Failed).reason)
        assertTrue(store.state() is MushafInstallState.NotInstalled)
        val resume = FakeFetcher(pageBytes)
        assertTrue(installer(store, resume).install() is MushafInstallResult.Installed)
        assertEquals(205, resume.requested.size) // pages 400..604 only
    }

    @Test
    fun insufficientStorageFailsBeforeDownloadingAndKeepsPages() = runTest {
        val store = store()
        installer(store, FakeFetcher(pageBytes, failOn = setOf(10))).install()
        val fetcher = FakeFetcher(pageBytes)
        val result = installer(store, fetcher, free = 1024).install()
        assertEquals(MushafFailure.STORAGE, (result as MushafInstallResult.Failed).reason)
        assertEquals(9, result.verifiedPages)
        assertTrue(result.missingBytes > 0)
        assertTrue(fetcher.requested.isEmpty())
        assertTrue(store.pageFile(9).isFile)
    }

    @Test
    fun aTamperedPageOnDiskMeansNotInstalled() = runTest {
        val store = store()
        installer(store, FakeFetcher(pageBytes)).install()
        store.pageFile(10).writeText("tampered, different length")
        assertTrue(store.state() is MushafInstallState.NotInstalled)
    }

    @Test
    fun aMarkerFromAnotherManifestDoesNotCount() = runTest {
        val store = store()
        installer(store, FakeFetcher(pageBytes)).install()
        val otherPin = MushafPackageStore(tmp.root, { MushafIndex.parse(json) }, { "0".repeat(64) })
        assertTrue(otherPin.state() is MushafInstallState.NotInstalled)
    }

    @Test
    fun olderEditionFoldersAreRemovedAfterInstall() = runTest {
        val old = File(tmp.root, "kfgqpc-madinah-hafs-v39/pages").apply { mkdirs() }
        File(old, "001.webp").writeText("old")
        installer(store(), FakeFetcher(pageBytes)).install()
        assertFalse(File(tmp.root, "kfgqpc-madinah-hafs-v39").exists())
    }
}
