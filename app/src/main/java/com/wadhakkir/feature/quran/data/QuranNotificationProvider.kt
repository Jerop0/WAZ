package com.wadhakkir.feature.quran.data

import com.wadhakkir.feature.quran.domain.QuranPassageAssembler
import com.wadhakkir.feature.reminder.domain.NotificationCandidate

/**
 * Bridges the user's preferred ayat ("أولوية التذكير") into the reminder candidate pool consumed by
 * [com.wadhakkir.feature.reminder.domain.NotificationContentSelector]. Each preferred ayah becomes
 * an "AYAH" candidate whose body is a coherent whole-ayah passage (see [QuranPassageAssembler]),
 * titled with the surah name and verse range, and deep-linked to the exact context in the reader.
 * Offline and non-fabricating: it only arranges the bundled Quran text the user explicitly chose.
 */
class QuranNotificationProvider(
    private val prefs: QuranNotifyPrefs,
    private val repo: QuranTextRepository,
) {
    suspend fun candidates(): List<NotificationCandidate> {
        val refs = prefs.refsOnce()
        if (refs.isEmpty()) return emptyList()
        return refs.mapNotNull { ref ->
            val parts = ref.split(":")
            val surah = parts.getOrNull(0)?.toIntOrNull() ?: return@mapNotNull null
            val ayah = parts.getOrNull(1)?.toIntOrNull() ?: return@mapNotNull null
            val ayat = repo.ayatOnce(surah)
            if (ayat.isEmpty()) return@mapNotNull null
            val name = repo.surahOnce(surah)?.nameAr ?: return@mapNotNull null
            val passage = QuranPassageAssembler.assemble(ayat, name, ayah) ?: return@mapNotNull null
            NotificationCandidate(
                ref = "AYAH:$surah:$ayah",
                type = "AYAH",
                title = "سورة ${passage.surahNameAr} • ${rangeLabel(passage.startAyah, passage.endAyah)}",
                body = passage.text,
                route = "quran_reader/$surah?ayah=${passage.startAyah}",
            )
        }
    }

    private fun rangeLabel(start: Int, end: Int): String =
        if (start == end) "الآية ${ar(start)}" else "الآيات ${ar(start)}–${ar(end)}"

    private fun ar(n: Int): String =
        n.toString().map { c -> if (c in '0'..'9') ('٠' + (c - '0')) else c }.joinToString("")
}
