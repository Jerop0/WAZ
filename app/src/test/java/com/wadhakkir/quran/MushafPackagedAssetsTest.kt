package com.wadhakkir.quran

import com.wadhakkir.feature.quran.domain.MushafIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest

/**
 * The official Mushaf is packaged in the APK (no download): exactly pages 001..604, each byte-identical
 * to the page the verified manifest names (built from the official KFGQPC archive, SHA-256 C2FA8D93…).
 */
class MushafPackagedAssetsTest {
    private val assets = listOf("src/main/assets", "app/src/main/assets").map(::File).first { it.isDirectory }
    private val index = MushafIndex.parse(File(assets, MushafIndex.ASSET_PATH).readText())
    private val pagesDir = File(assets, "mushaf/pages")

    private fun sha256(f: File): String =
        MessageDigest.getInstance("SHA-256").digest(f.readBytes()).joinToString("") { "%02x".format(it) }

    @Test
    fun exactlyTheSixHundredFourOfficialPagesArePackaged() {
        val names = pagesDir.list().orEmpty().sorted()
        assertEquals((1..604).map { "%03d.webp".format(it) }, names)
        assertEquals("c2fa8d93a7c4f689b58eb32756e1ae56cd1b7ce4826f63e09723be8b092224fb", index.archiveSha256)
    }

    @Test
    fun everyPackagedPageMatchesItsVerifiedHashAndSize() {
        var total = 0L
        for (p in index.pages) {
            val f = File(pagesDir, "%03d.webp".format(p.page))
            assertEquals("size of page ${p.page}", p.bytes, f.length())
            assertEquals("hash of page ${p.page}", p.sha256, sha256(f))
            // WebP container: "RIFF....WEBP"
            val head = f.inputStream().use { s -> ByteArray(12).also { s.read(it) } }
            assertTrue(String(head, 0, 4, Charsets.US_ASCII) == "RIFF" && String(head, 8, 4, Charsets.US_ASCII) == "WEBP")
            total += f.length()
        }
        assertEquals(index.totalBytes, total)
    }
}
