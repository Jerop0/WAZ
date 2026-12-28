package com.wadhakkir.feature.hadith.domain

import com.wadhakkir.feature.hadith.data.HadithEntity

/** The four parts of the library, in the order of the page. [section] is their name in the hadith file and in the dashboard. */
enum class HadithSet(val id: String, val labelAr: String, val section: String) {
    BUKHARI("bukhari40", "البخاري", "أربعون من صحيح البخاري"),
    CHARACTER("character", "حسن الخلق", "حسن الخلق"),
    DHIKR("dhikr", "الذكر", "الذكر"),
    DEATH("death", "الموت", "الموت");

    companion object {
        /** By the part the row was saved with, else by its section; a hadith the dashboard adds without one joins the first part. */
        fun of(h: HadithEntity): HadithSet =
            entries.firstOrNull { it.id == h.topicId } ?: entries.firstOrNull { it.section == h.sourceAr?.trim() } ?: BUKHARI
    }
}

/** What the app says about a hadith of its own library. It never decides a grade: «صحيح» stands only for the two Sahihs. */
object HadithLibrary {
    const val BUKHARI = "صحيح البخاري"
    const val MUSLIM = "صحيح مسلم"
    const val SAHIH = "حديث صحيح"

    /** Collections the owner removed in 1.1.0. They are never shown, whatever a phone or a server still holds. */
    val RETIRED = setOf("الأربعون النووية", "الأربعون القدسية")

    fun isRetired(collection: String): Boolean = collection.trim() in RETIRED

    fun isSahih(collection: String): Boolean = collection.trim().let { it == BUKHARI || it == MUSLIM }

    /** «حديث صحيح» for the two Sahihs, the grade its source gave for another book, and null when there is none. */
    fun gradeOf(h: HadithEntity): String? = when {
        isSahih(h.collectionAr) -> SAHIH
        else -> h.gradeAr?.takeIf { it.isNotBlank() }?.let { grade -> grade + (h.graderAr?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: "") }
    }

    /**
     * The hadiths to show: the ones the dashboard published, once it has published this library, else the bundled ones.
     * An older answer that holds only retired collections counts as none.
     */
    fun visible(bundled: List<HadithEntity>, published: List<HadithEntity>?): List<HadithEntity> =
        published.orEmpty().filterNot { isRetired(it.collectionAr) }.ifEmpty { bundled.filterNot { isRetired(it.collectionAr) } }

    fun ofTheDay(all: List<HadithEntity>, epochDay: Long): HadithEntity? =
        if (all.isEmpty()) null else all[Math.floorMod(epochDay * DAY_STEP, all.size.toLong()).toInt()]

    /** Prime to 80, so every hadith comes once before any returns, and two days in a row are rarely of the same part. */
    private const val DAY_STEP = 37L
}
