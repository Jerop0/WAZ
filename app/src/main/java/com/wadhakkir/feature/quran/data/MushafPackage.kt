package com.wadhakkir.feature.quran.data

import android.content.res.AssetManager
import com.wadhakkir.feature.quran.domain.MushafIndex
import java.io.InputStream

/**
 * The official 604-page Madinah Mushaf (KFGQPC, Hafs), packaged INSIDE the app: `assets/mushaf/pages/
 * NNN.webp`, one official page per file, built and verified from the official archive at preparation
 * time (tools/build_mushaf_package.py + tools/verify_mushaf_package.py). Nothing is downloaded on the
 * device: the Quran is readable offline immediately after installation.
 *
 * The page hashes in the bundled manifest are checked against these files by a unit test, and the APK
 * signature protects them on the device.
 */
class MushafPages(
    private val assets: AssetManager,
    private val indexProvider: () -> MushafIndex,
) {
    val index: MushafIndex get() = indexProvider()

    fun assetPath(page: Int): String = "$DIR/%03d.webp".format(page)

    fun open(page: Int): InputStream = assets.open(assetPath(page))

    /** Pages missing from the installed package (empty for a correct build). Call off the main thread. */
    fun missingPages(): List<Int> {
        val present = assets.list(DIR)?.toSet().orEmpty()
        return (1..MushafIndex.PAGE_COUNT).filter { "%03d.webp".format(it) !in present }
    }

    companion object {
        const val DIR = "mushaf/pages"
    }
}
