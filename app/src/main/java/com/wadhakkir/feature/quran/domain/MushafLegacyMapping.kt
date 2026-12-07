package com.wadhakkir.feature.quran.domain

/** An ayah reference saved by the retired text reader (bookmark or last-read position). */
data class LegacyAyahRef(val sura: Int, val aya: Int)

/** Result of placing a legacy ayah reference in the official Mushaf. */
sealed interface LegacyPlacement {
    /** The reference exists in this edition; [page] is its verified official page. */
    data class OnPage(val ref: LegacyAyahRef, val page: Int) : LegacyPlacement

    /** Not a valid sura:aya; kept untouched as a recoverable record, never silently dropped. */
    data class Unmapped(val ref: LegacyAyahRef) : LegacyPlacement
}

/**
 * Maps references saved by the retired text reader onto the official Mushaf. It uses only the verified
 * page index of the bundled edition ([MushafIndex.pageForAyah]), so a mapping is either exact or absent;
 * nothing is guessed and the original sura:aya is always kept.
 */
object MushafLegacyMapping {
    fun place(ref: LegacyAyahRef, index: MushafIndex): LegacyPlacement =
        index.pageForAyah(ref.sura, ref.aya)?.let { LegacyPlacement.OnPage(ref, it) } ?: LegacyPlacement.Unmapped(ref)

    /**
     * One-time resume page for an existing user: the Mushaf's own last page wins; otherwise the text
     * reader's last-read ayah is placed on its official page. Null when there is nothing to migrate.
     */
    fun resumePage(mushafLastPage: Int?, legacySura: Int, legacyAya: Int, index: MushafIndex): Int? {
        if (mushafLastPage != null) return null
        if (legacySura <= 0 || legacyAya <= 0) return null
        return index.pageForAyah(legacySura, legacyAya)
    }
}
