package com.wadhakkir.feature.prayer.domain

/** One sourced line from the bundled prayer lessons, with its school and reference. */
data class PrayerContextLine(
    val lessonTitle: String,
    val item: String,
    val school: String,
    val source: String,
)

/**
 * Prayer-related teaching appears ONLY attached to the pre-prayer alert of an actual upcoming
 * prayer (computed from the saved city), never in the all-day general stream.
 *
 * Selection is deterministic: each of the five daily alerts gets a different line, and the sequence
 * advances day by day through every lesson item before repeating, so the same line is not resent
 * on consecutive alerts.
 */
object PrayerContextContent {

    fun lineFor(lines: List<PrayerContextLine>, prayer: PrayerName, epochDay: Long): PrayerContextLine? {
        if (lines.isEmpty()) return null
        val slot = epochDay * PrayerName.entries.size + prayer.ordinal
        return lines[Math.floorMod(slot, lines.size.toLong()).toInt()]
    }

    fun title(prayer: PrayerName): String = "اقترب وقت ${prayer.labelAr}"

    fun lead(prayer: PrayerName, minutesBeforeLabel: String): String =
        "بعد $minutesBeforeLabel دقيقة يدخل وقت ${prayer.labelAr}. تهيّأ للوقوف بين يدي الله."

    fun lessonText(line: PrayerContextLine): String =
        "من ${line.lessonTitle}: ${line.item}\n(${line.school} — ${line.source})"
}
