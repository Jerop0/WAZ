package com.wadhakkir.feature.quran.find

/** One quarter of a hizb. [number] is 1..240; a juz has two أحزاب and eight أرباع. */
data class Quarter(val number: Int, val surah: Int, val ayah: Int) {
    val juz: Int get() = (number - 1) / 8 + 1
    val hizb: Int get() = (number - 1) / 4 + 1
    /** 0 is the start of the hizb itself. */
    val part: Int get() = (number - 1) % 4

    val labelAr: String get() = when (part) {
        0 -> "بداية الحزب"
        1 -> "ربع الحزب"
        2 -> "نصف الحزب"
        else -> "ثلاثة أرباع الحزب"
    }
}

/**
 * The 240 quarters of the Mushaf. The Quran text marks 199 of them with ۞; it has no sign where a quarter begins with a new
 * sura, so these 41 are listed here. The test counts eight quarters in every juz and compares their starts with the index.
 */
object QuranQuarters {
    private const val SIGN = '\u06DE'
    private val AT_A_SURAH = setOf(
        1, 4, 5, 7, 8, 9, 15, 16, 17, 20, 21, 22, 23, 24, 25, 26, 27, 29, 30, 33, 40, 46, 49, 55, 56, 62, 65, 66, 67, 68, 69, 72, 75,
        78, 80, 82, 84, 87, 90, 94, 58,
    )

    fun of(quran: List<List<String>>): List<Quarter> = quran.flatMapIndexed { s, ayat ->
        ayat.mapIndexedNotNull { a, text -> if (SIGN in text || (a == 0 && s + 1 in AT_A_SURAH)) (s + 1) to (a + 1) else null }
    }.mapIndexed { i, (surah, ayah) -> Quarter(i + 1, surah, ayah) }

    /** The quarter that holds this ayah. */
    fun at(quarters: List<Quarter>, surah: Int, ayah: Int): Quarter =
        quarters.last { it.surah < surah || it.surah == surah && it.ayah <= ayah }
}
