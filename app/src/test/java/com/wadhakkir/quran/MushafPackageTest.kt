package com.wadhakkir.quran

import com.wadhakkir.feature.content.sync.ContentChecksum
import com.wadhakkir.feature.content.sync.MediaFetcher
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
import java.io.IOException

class MushafPackageTest {
    @get:Rule val tmp = TemporaryFolder()

    private val edition = MushafPackageStore.DEFAULT_EDITION
    private val pageBytes: Map<Int, ByteArray> = (1..604).associateWith { "page-$it".toByteArray() }

    // A sample of the real Madinah 604-page index (sura/juz start pages) used to exercise navigation.
    private val suraStarts = (1..114).map { s ->
        when (s) { 1 -> 1; 2 -> 2; 3 -> 50; 4 -> 77; 112, 113, 114 -> 604; else -> (77 + (s - 4) * 4).coerceAtMost(603) }
    }
    private val juzStarts = listOf(1, 22) + (3..30).map { 22 + (it - 2) * 20 }

    private fun manifest(pages: Int = 604, sura: List<Int> = suraStarts, juz: List<Int> = juzStarts): String {
        val arr = JSONArray()
        for (n in 1..pages) {
            arr.put(JSONObject().put("page", n).put("file", "pages/%03d.webp".format(n))
                .put("sha256", ContentChecksum.sha256Hex(pageBytes.getValue(n))).put("bytes", pageBytes.getValue(n).size)
                .put("width", 1200).put("height", 1714).put("firstSura", 1).put("firstAya", 1))
        }
        return JSONObject().put("edition", edition).put("pageCount", 604).put("pages", arr)
            .put("suraStartPages", JSONArray(sura)).put("juzStartPages", JSONArray(juz)).toString()
    }

    private inner class FakeFetcher(var manifestJson: String = manifest(), val failOn: Set<Int> = emptySet(), val corrupt: Set<Int> = emptySet()) : MediaFetcher {
        val requested = mutableListOf<String>()
        override fun open(url: String): java.io.InputStream {
            requested += url
            if (url.endsWith("/manifest")) return ByteArrayInputStream(manifestJson.toByteArray())
            val n = Regex("pages/(\\d{3})\\.webp$").find(url)!!.groupValues[1].toInt()
            if (n in failOn) throw IOException("network")
            val bytes = if (n in corrupt) "xxxx-$n".toByteArray() else pageBytes.getValue(n)
            return ByteArrayInputStream(bytes)
        }
    }

    @Test
    fun indexNavigatesBySuraAndJuz() {
        val index = MushafIndex.parse(manifest())
        assertEquals(604, index.pageCount)
        assertEquals(50, index.pageForSura(3))
        assertEquals(22, index.pageForJuz(2))
        assertEquals(3, index.suraForPage(50))
        assertEquals(2, index.suraForPage(49))
        assertEquals(114, index.suraForPage(604))
        assertEquals(1, index.juzForPage(21))
        assertEquals(2, index.juzForPage(22))
    }

    @Test(expected = IllegalArgumentException::class)
    fun incompleteEditionIsRejected() {
        MushafIndex.parse(manifest(pages = 603))
    }

    @Test(expected = IllegalArgumentException::class)
    fun unorderedNavigationIsRejected() {
        MushafIndex.parse(manifest(juz = juzStarts.reversed()))
    }

    @Test
    fun installVerifiesEveryPageAndOnlyThenReportsInstalled() = runTest {
        val store = MushafPackageStore(tmp.root)
        assertTrue(store.state() is MushafInstallState.NotInstalled)
        val result = MushafInstaller(store, "https://x/api/v1", FakeFetcher()).install()
        assertTrue(result is MushafInstallResult.Installed)
        assertTrue(store.state() is MushafInstallState.Installed)
        assertEquals("page-50", store.pageFile(50).readText())
    }

    @Test
    fun aCorruptPageIsRejectedAndThePackageIsNotInstalled() = runTest {
        val store = MushafPackageStore(tmp.root)
        val result = MushafInstaller(store, "https://x/api/v1", FakeFetcher(corrupt = setOf(300))).install()
        assertTrue(result is MushafInstallResult.Failed)
        assertEquals(299, (result as MushafInstallResult.Failed).verifiedPages)
        assertFalse(store.pageFile(300).exists())
        val state = store.state()
        assertTrue(state is MushafInstallState.Partial && state.verifiedPages == 299)
    }

    @Test
    fun anInterruptedInstallResumesWithoutRedownloadingVerifiedPages() = runTest {
        val store = MushafPackageStore(tmp.root)
        val first = MushafInstaller(store, "https://x/api/v1", FakeFetcher(failOn = setOf(400))).install()
        assertTrue(first is MushafInstallResult.Failed)
        val resume = FakeFetcher()
        assertTrue(MushafInstaller(store, "https://x/api/v1", resume).install() is MushafInstallResult.Installed)
        val pagesFetched = resume.requested.count { it.contains("/pages/") }
        assertEquals(205, pagesFetched) // pages 400..604 only
    }

    @Test
    fun aTamperedPageOnDiskMeansNotInstalled() = runTest {
        val store = MushafPackageStore(tmp.root)
        MushafInstaller(store, "https://x/api/v1", FakeFetcher()).install()
        store.pageFile(10).writeText("tampered!")
        assertTrue(store.state() is MushafInstallState.Partial)
    }

    @Test
    fun aDifferentEditionIsRefused() = runTest {
        val store = MushafPackageStore(tmp.root)
        val other = FakeFetcher(manifestJson = manifest().replace(edition, "some-other-mushaf"))
        val result = MushafInstaller(store, "https://x/api/v1", other).install()
        assertTrue(result is MushafInstallResult.Failed)
        assertTrue(store.state() is MushafInstallState.NotInstalled)
    }
}
