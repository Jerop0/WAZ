package com.wadhakkir.feature.widget

import com.wadhakkir.feature.azkar.data.AzkarItem
import com.wadhakkir.feature.worship.domain.LineType
import com.wadhakkir.feature.worship.domain.WorshipLibrary

/** The short texts outside the app: whole texts of ours that fit, never a piece of one. Pure. */
object PhoneLines {
    /** The adhkar of حصن المسلم that belong to no hour and no occasion, by their number in the book. */
    val GENERAL = listOf(91, 96, 92, 98, 128, 124, 59, 61, 83, 87, 121, 122, 123, 136, 139, 259, 264)

    /** Letters, without vowel marks, that one line of the narrowest widget and of the lock screen holds. */
    const val ONE_LINE = 41
    private const val SHORT_DHIKR = 36
    private val MARKS = Regex("[\u064B-\u065F\u0670\u06D6-\u06ED\u0640]")
    private val SAID = Regex("\\(\\((.+?)\\)\\)", RegexOption.DOT_MATCHES_ALL)

    fun letters(text: String): Int = MARKS.replace(text, "").length

    /** What is said, without the book's own brackets and its note on how often. Null when the text has another form. */
    fun said(text: String): String? = SAID.find(text)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() && '(' !in it && '\n' !in it }

    fun adhkar(book: List<AzkarItem>): List<String> = book.filter { it.ref in GENERAL }.sortedBy { GENERAL.indexOf(it.ref) }.mapNotNull { said(it.text) }.distinct()

    /** A dhikr, a name of Allah, a short intention, in turns. */
    fun lines(library: WorshipLibrary, adhkar: List<String>): List<String> {
        val on = library.items.values.filter { it.line?.on == true }
        val names = on.filter { it.isName }.map { it.title }
        val intentions = on.mapNotNull { it.line }.filter { it.type == LineType.INTENTION }.map { it.text }.filter { letters(it) <= ONE_LINE }
        val short = adhkar.filter { letters(it) <= SHORT_DHIKR }
        val groups = listOf(short, names, intentions).filter { it.isNotEmpty() }
        if (groups.isEmpty()) return emptyList()
        // Each group goes round by itself, so that the large one does not push the others out.
        return List(groups.maxOf { it.size } * groups.size) { i -> groups[i % groups.size].let { g -> g[i / groups.size % g.size] } }
    }

    /** The text of this stretch of [minutes]; [moved] counts the touches that asked for the next. */
    fun at(all: List<String>, nowMs: Long, minutes: Long, moved: Int = 0): String =
        if (all.isEmpty()) "" else all[Math.floorMod(nowMs / (minutes * 60_000L) + moved, all.size.toLong()).toInt()]
}
