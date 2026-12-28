package com.wadhakkir.feature.content.data

import com.wadhakkir.core.time.WaDates

/**
 * One ayah, or a few in a row, by its place alone. The words are read from the app's one copy of the Quran
 * (assets/quran/quran_hafs20.json, in Room) when they are shown: there is no second copy that could differ from it.
 */
data class Ayah(val surahNumber: Int, val surahNameAr: String, val ayahStart: Int, val ayahEnd: Int = ayahStart) {
    val ref: String get() = if (ayahStart == ayahEnd) "$surahNumber:$ayahStart" else "$surahNumber:$ayahStart-$ayahEnd"

    /** «آل عمران، الآية ١٧٣». */
    val referenceAr: String get() = surahNameAr + "، " +
        if (ayahStart == ayahEnd) "الآية " + WaDates.formatNumber(ayahStart.toLong())
        else "الآيات " + WaDates.formatNumber(ayahStart.toLong()) + "–" + WaDates.formatNumber(ayahEnd.toLong())
}

/** [place] with its words from the Quran file, each with its number. */
data class DayAyah(val place: Ayah, val parts: List<Pair<Int, String>>) {
    val text: String get() = parts.joinToString(" ") { it.second }

    companion object {
        /** [stored] are the rows of the sura. */
        fun of(place: Ayah, stored: Map<Int, String>): DayAyah? {
            val parts = (place.ayahStart..place.ayahEnd).map { n ->
                n to (stored[n] ?: return null)
            }
            return DayAyah(place, parts)
        }
    }
}

/** Editorial reminder of death / the Hereafter. Thoughtful, never guilt-based or frightening. */
data class AkhirahReflection(val textAr: String)

object ContentCatalog {

    /** Verses on time, death, the Hereafter and trust in Allah. */
    val ayat: List<Ayah> = listOf(
        Ayah(3, "آل عمران", 173),
        Ayah(103, "العصر", 1, 2),
        Ayah(67, "الملك", 2),
        Ayah(59, "الحشر", 18),
        Ayah(3, "آل عمران", 185),
        Ayah(2, "البقرة", 197),
        Ayah(51, "الذاريات", 56),
        Ayah(28, "القصص", 77),
        Ayah(29, "العنكبوت", 64),
        Ayah(99, "الزلزلة", 7, 8),
        Ayah(82, "الانفطار", 5),
        Ayah(23, "المؤمنون", 115),
        Ayah(13, "الرعد", 28),
        Ayah(35, "فاطر", 5),
    )

    /** Editorial — the app's own words. Never presented as Qur'an or hadith. */
    val reflections: List<AkhirahReflection> = listOf(
        AkhirahReflection("ماذا قدّمتَ اليوم لآخرتك؟ عملٌ صالح واحد يكفي ليكون يومك رابحًا."),
        AkhirahReflection("لو انتهى يومك الآن، فما الذي أعددتَه للقاء الله؟"),
        AkhirahReflection("ما الأثر الذي تحب أن يبقى بعدك؟ ابدأ خطوة صغيرة نحوه اليوم."),
        AkhirahReflection("لا تدع انشغال الدنيا يُنسيك الغاية التي خُلقت لأجلها."),
        AkhirahReflection("الوقت يمضي ولا يعود؛ اجعل لكل يوم نصيبًا لآخرتك."),
        AkhirahReflection("تذكّر الموت لا ليحزنك، بل ليوقظك ويعينك على حسن العمل."),
        AkhirahReflection("خيرُ الزاد ما ينفعك يوم لا ينفع مالٌ ولا بنون."),
        AkhirahReflection("نيّةٌ صادقة في عملٍ مباح تجعله عبادةً تنفعك في آخرتك."),
    )
}
