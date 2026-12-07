package com.wadhakkir.feature.quran.data

import com.wadhakkir.feature.quran.domain.MushafIndex
import com.wadhakkir.feature.reminder.domain.NotificationCandidate

/**
 * Bridges the user's preferred ayat ("أولوية التذكير") into the reminder candidate pool. The app no
 * longer carries any Quran text of its own, so a candidate names the sura and ayah and opens the
 * official Madinah Mushaf on the verified page that holds it; the ayah is read there, from the
 * official page image. References the index cannot place are skipped, never guessed.
 */
class QuranNotificationProvider(
    private val prefs: QuranNotifyPrefs,
    private val repo: QuranTextRepository,
    private val index: () -> MushafIndex,
) {
    suspend fun candidates(): List<NotificationCandidate> {
        val refs = prefs.refsOnce()
        if (refs.isEmpty()) return emptyList()
        val idx = runCatching { index() }.getOrNull() ?: return emptyList()
        return refs.mapNotNull { ref ->
            val parts = ref.split(":")
            val surah = parts.getOrNull(0)?.toIntOrNull() ?: return@mapNotNull null
            val ayah = parts.getOrNull(1)?.toIntOrNull() ?: return@mapNotNull null
            val page = idx.pageForAyah(surah, ayah) ?: return@mapNotNull null
            val name = repo.surahOnce(surah)?.nameAr ?: return@mapNotNull null
            NotificationCandidate(
                ref = "AYAH:$surah:$ayah",
                type = "AYAH",
                title = "سورة $name • الآية ${ar(ayah)}",
                body = "اقرأها في مصحف المدينة النبوية — الصفحة ${ar(page)}",
                route = "mushaf?page=$page",
            )
        }
    }

    private fun ar(n: Int): String =
        n.toString().map { c -> if (c in '0'..'9') ('٠' + (c - '0')) else c }.joinToString("")
}
