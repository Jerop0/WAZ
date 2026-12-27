package com.wadhakkir.feature.notice.domain

import com.wadhakkir.feature.worship.domain.SectionKind
import com.wadhakkir.feature.worship.domain.WorshipLibrary

/** One prayer and the same three lines in both forms, for the pictures of the setting «شكل الإشعارات». */
object NoticeSample {
    const val TITLE = "حان وقت صلاة العصر"
    private const val INTENTION = "int_prayer_asr"
    private const val BENEFIT = "pm_007_qibla"
    private const val NAME = "name_razzaq"

    /** Null when one of the lines is gone or has lost its short text. */
    fun of(library: WorshipLibrary): Notice? {
        val lines = listOf(INTENTION, BENEFIT, NAME).map { library.items[it]?.line ?: return null }
        if (lines.any { it.short.isBlank() }) return null
        val kinds = listOf(SectionKind.INTENTION, SectionKind.BENEFIT, SectionKind.NAME)
        val sections = kinds.zip(lines).map { (kind, line) -> NoticeSection(kind, NoticeComposer.labelOf(line), NoticeComposer.textOf(line)) }
        val (intention, benefit, name) = lines
        return Notice(
            sections, sections,
            listOf(ShortRow(NoticeComposer.INTENTION_ROW, intention.short), ShortRow(NoticeComposer.NAME_ROW, name.short), ShortRow("الصلاة", benefit.short)),
        )
    }
}
