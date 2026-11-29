package com.wadhakkir.feature.content.data

/**
 * Daily content shown on اليوم. Two STRICTLY SEPARATE types (see docs/CONTENT_ACCURACY.md):
 *  - [Ayah]: real Qur'anic verses, each with exact surah/ayah reference and source. Never
 *    AI-generated, never paraphrased.
 *  - [AkhirahReflection]: the app's own editorial reminders about death and the Hereafter.
 *    These are NOT Qur'an or hadith and are labelled "تذكير", never attributed to a source.
 *
 * REVIEW STATUS (honest): the Arabic of the verses below is transcribed to the Ḥafṣ ʿan
 * ʿĀṣim reading and every reference is given so it is checkable, but it has NOT yet been
 * verified against a certified muṣḥaf by a qualified reviewer (see WAZ-033). The reader
 * can open the verified text in context via [Ayah.contextUrl].
 */
data class Ayah(
    val surahNumber: Int,
    val surahNameAr: String,
    val ayahStart: Int,
    val ayahEnd: Int = ayahStart,
    val textAr: String,
    /** Which digital source the transcription follows. */
    val source: String = "نص عثماني برواية حفص عن عاصم (tanzil.net)",
    val reviewedBy: String? = null, // null => pending scholarly review
) {
    val ref: String get() = if (ayahStart == ayahEnd) "$surahNumber:$ayahStart" else "$surahNumber:$ayahStart-$ayahEnd"
    val referenceAr: String get() = if (ayahStart == ayahEnd) "$surahNameAr · الآية $ayahStart" else "$surahNameAr · الآيات $ayahStart–$ayahEnd"
    /** quran.com opens the verified text with tafsir/translations for context. */
    val contextUrl: String get() = "https://quran.com/$surahNumber/$ayahStart"
}

/** Editorial reminder of death / the Hereafter. Thoughtful, never guilt-based or frightening. */
data class AkhirahReflection(val textAr: String)

object ContentCatalog {

    /**
     * Verses themed on time, death, the Hereafter and life's purpose. Keep this list to
     * well-known verses with exact references so any transcription error is catchable.
     */
    val ayat: List<Ayah> = listOf(
        Ayah(103, "العصر", 1, 2, "وَالْعَصْرِ ۝ إِنَّ الْإِنْسَانَ لَفِي خُسْرٍ"),
        Ayah(67, "المُلك", 2, textAr = "الَّذِي خَلَقَ الْمَوْتَ وَالْحَيَاةَ لِيَبْلُوَكُمْ أَيُّكُمْ أَحْسَنُ عَمَلًا ۚ وَهُوَ الْعَزِيزُ الْغَفُورُ"),
        Ayah(59, "الحشر", 18, textAr = "يَا أَيُّهَا الَّذِينَ آمَنُوا اتَّقُوا اللَّهَ وَلْتَنْظُرْ نَفْسٌ مَا قَدَّمَتْ لِغَدٍ ۖ وَاتَّقُوا اللَّهَ ۚ إِنَّ اللَّهَ خَبِيرٌ بِمَا تَعْمَلُونَ"),
        Ayah(3, "آل عمران", 185, textAr = "كُلُّ نَفْسٍ ذَائِقَةُ الْمَوْتِ ۗ وَإِنَّمَا تُوَفَّوْنَ أُجُورَكُمْ يَوْمَ الْقِيَامَةِ"),
        Ayah(2, "البقرة", 197, textAr = "وَتَزَوَّدُوا فَإِنَّ خَيْرَ الزَّادِ التَّقْوَىٰ ۚ وَاتَّقُونِ يَا أُولِي الْأَلْبَابِ"),
        Ayah(51, "الذاريات", 56, textAr = "وَمَا خَلَقْتُ الْجِنَّ وَالْإِنْسَ إِلَّا لِيَعْبُدُونِ"),
        Ayah(28, "القصص", 77, textAr = "وَابْتَغِ فِيمَا آتَاكَ اللَّهُ الدَّارَ الْآخِرَةَ ۖ وَلَا تَنْسَ نَصِيبَكَ مِنَ الدُّنْيَا"),
        Ayah(29, "العنكبوت", 64, textAr = "وَمَا هَٰذِهِ الْحَيَاةُ الدُّنْيَا إِلَّا لَهْوٌ وَلَعِبٌ ۚ وَإِنَّ الدَّارَ الْآخِرَةَ لَهِيَ الْحَيَوَانُ ۚ لَوْ كَانُوا يَعْلَمُونَ"),
        Ayah(99, "الزلزلة", 7, 8, "فَمَنْ يَعْمَلْ مِثْقَالَ ذَرَّةٍ خَيْرًا يَرَهُ ۝ وَمَنْ يَعْمَلْ مِثْقَالَ ذَرَّةٍ شَرًّا يَرَهُ"),
        Ayah(82, "الانفطار", 5, textAr = "عَلِمَتْ نَفْسٌ مَا قَدَّمَتْ وَأَخَّرَتْ"),
        Ayah(23, "المؤمنون", 115, textAr = "أَفَحَسِبْتُمْ أَنَّمَا خَلَقْنَاكُمْ عَبَثًا وَأَنَّكُمْ إِلَيْنَا لَا تُرْجَعُونَ"),
        Ayah(13, "الرعد", 28, textAr = "الَّذِينَ آمَنُوا وَتَطْمَئِنُّ قُلُوبُهُمْ بِذِكْرِ اللَّهِ ۗ أَلَا بِذِكْرِ اللَّهِ تَطْمَئِنُّ الْقُلُوبُ"),
        Ayah(35, "فاطر", 5, textAr = "يَا أَيُّهَا النَّاسُ إِنَّ وَعْدَ اللَّهِ حَقٌّ ۖ فَلَا تَغُرَّنَّكُمُ الْحَيَاةُ الدُّنْيَا ۖ وَلَا يَغُرَّنَّكُمْ بِاللَّهِ الْغَرُورُ"),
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
