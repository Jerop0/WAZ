package com.wadhakkir.feature.reminder.domain

/**
 * A single reflection prompt shown by the Reminder feature.
 *
 * These are editorial reflections — not Quran, not hadith, and not transmitted
 * adhkar. They are deliberately authored reminders to help the user check their
 * intention and remember the Hereafter. The UI labels them as such.
 */
enum class SentenceCategory {
    INTENTION,
    HEREAFTER,
}

enum class SentenceSource {
    /** Built-in, stable catalog (50 intention + 50 hereafter prompts). */
    CATALOG,

    /** Created by the user or imported; persisted in Room. */
    USER,
}

data class Sentence(
    val id: Long,
    val category: SentenceCategory,
    val text: String,
    val source: SentenceSource = SentenceSource.CATALOG,
) {
    /** Stable composite key used for favorites and rotation state. */
    val ref: String get() = "${source.name}:$id"
}
