package com.wadhakkir.feature.share.domain

import com.wadhakkir.feature.content.data.DayAyah
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.azkar.data.AzkarItem
import com.wadhakkir.feature.azkar.data.AzkarProvenance
import com.wadhakkir.feature.azkar.domain.AdhkarBenefit
import com.wadhakkir.feature.azkar.domain.LABEL_VERIFIED_BENEFIT
import com.wadhakkir.feature.content.data.ContentItemEntity
import com.wadhakkir.feature.content.data.LibraryPosts
import com.wadhakkir.feature.fasting.data.FastingLesson
import com.wadhakkir.feature.fasting.data.FastingSource
import com.wadhakkir.feature.hadith.data.HadithEntity
import com.wadhakkir.feature.hadith.domain.HadithDetail
import com.wadhakkir.feature.hadith.domain.HadithLibrary
import com.wadhakkir.feature.notice.domain.NoticePage
import com.wadhakkir.feature.notice.domain.PagePost
import com.wadhakkir.feature.notice.domain.PageSection
import com.wadhakkir.feature.worship.domain.WorshipItem
import com.wadhakkir.feature.worship.domain.WorshipLibrary

/**
 * The text that «نسخ» and «مشاركة» give, for every kind of content. Pure, and the only place that writes it:
 * the title, the whole text as it is, its source, and the name of the app. Nothing is ever shortened, and no
 * website, link or line number is in it. The user's own things (goals, tasks, reflections, the Ramadan plan) have
 * no function here on purpose.
 */
object ShareText {
    const val SIGNATURE = "من تطبيق وَذَكِّر"

    /** A web address the dashboard's editor may have pasted: the only thing ever left out of a text. */
    private val LINK = Regex(
        "(?i)(?:https?://|www\\.)[^\\s\\u0600-\\u06FF]+|" +
            "\\b[a-z0-9-]+(?:\\.[a-z0-9-]+)*\\.(?:com|net|org|info|sa|eg|me)\\b(?:/[^\\s\\u0600-\\u06FF]*)?",
    )

    fun of(title: String?, text: String, sources: List<String> = emptyList()): String =
        finish(listOf(part(title, text, sources)))

    fun post(post: PagePost): String = of(post.title, post.text, post.sources)

    fun worship(item: WorshipItem): String = post(NoticePage.post(item))

    /**
     * A post of المنشورات. The posts made from the worship library are stored without their sources, so these come
     * from the [library] itself, and so does the ayah of a name.
     */
    fun post(row: ContentItemEntity, library: WorshipLibrary?): String {
        val item = if (LibraryPosts.isLibraryPost(row.id)) library?.items?.values?.firstOrNull { LibraryPosts.idOf(it.id) == row.id } else null
        val source = listOfNotNull(
            row.authorAr, row.sourceAr, row.referenceAr, row.gradeAr?.takeIf { it.isNotBlank() }?.let { "الدرجة: $it" },
        ).map { withoutLinks(it) }.filter { it.isNotBlank() }.distinct().joinToString(" — ")
        val text = listOfNotNull(row.bodyAr.orEmpty(), item?.let { NoticePage.ayahBeside(it) }).filter { it.isNotBlank() }.joinToString("\n\n")
        return of(row.titleAr, text, listOf(source) + item?.let { NoticePage.post(it).sources }.orEmpty())
    }

    /** The words, then who narrated them, the book with its number, and the grade: the three always go together. */
    fun hadith(h: HadithEntity): String {
        val narrator = h.narratorAr?.takeIf { it.isNotBlank() }?.let { "عن $it" }
        val explanation = h.explanationAr?.takeIf { it.isNotBlank() }?.let { "الشرح:\n$it" }
        return of(null, listOfNotNull(h.textAr, narrator, explanation).joinToString("\n\n"), listOf(referenceOf(h) + " — " + (HadithLibrary.gradeOf(h) ?: NO_GRADE)))
    }

    /** «صحيح البخاري، رقم ٦٤١٢». */
    fun referenceOf(h: HadithEntity): String =
        h.collectionAr + (h.numberAr?.takeIf { it.isNotBlank() }?.let { "، رقم " + WaDates.digits(it) } ?: "")

    /** A hadith found in the encyclopedia. */
    fun hadith(h: HadithDetail): String = of(null, h.text, listOf(h.reference + "\n" + h.gradeAr))

    private const val NO_GRADE = "لم تُذكر درجته"

    /** [title] is the chapter; null among the favorites, which are from many chapters. */
    fun dhikr(item: AzkarItem, title: String?, benefit: AdhkarBenefit?, ayat: List<String>): String {
        val count = item.count.takeIf { it > 1 }?.let { "التكرار: " + WaDates.formatNumber(it.toLong()) }
        val virtue = benefit?.let { "$LABEL_VERIFIED_BENEFIT:\n«${it.benefitAr}»\n${it.citationAr}" }
        val book = "حصن المسلم" + (item.ref?.let { "، الذكر رقم " + WaDates.formatNumber(it.toLong()) } ?: "") +
            if (benefit == null) " — " + AzkarProvenance.pendingLabel(item.text, ayat) else ""
        return of(title, listOfNotNull(item.text, count, item.countNote, virtue).joinToString("\n\n"), listOf(book))
    }

    fun ayah(text: String, surahName: String, ayah: Int): String =
        ayah(text, "سورة ${surahName.removePrefix("سورة ")}، الآية ${WaDates.formatNumber(ayah.toLong())}")

    fun ayah(a: DayAyah): String = ayah(a.text, "سورة " + a.place.referenceAr)

    private fun ayah(text: String, reference: String): String = of(null, if ('﴿' in text) text else "﴿$text﴾", listOf(reference))

    fun lesson(lesson: FastingLesson): String {
        val evidence = if (lesson.quran) "﴿${lesson.evidenceAr}﴾" else "«${lesson.evidenceAr}»"
        return of(lesson.titleAr, lesson.textAr + "\n\n" + evidence, listOf(lesson.citationAr))
    }

    fun narration(source: FastingSource): String = of(null, "«${source.quoteAr}»", listOf(source.citationAr))

    /** The whole notification: its sections in their order, each under its name. */
    fun notice(page: NoticePage): String {
        val cited = HashSet<String>()
        // A name and its advice come from one post: its source is written once, under the first of them.
        val parts = page.sections.map { s -> part(s.label, textOf(s), s.post?.takeIf { cited.add(it.id) }?.sources.orEmpty()) }
        return finish(listOf(withoutLinks(page.title)) + parts)
    }

    fun section(section: PageSection): String = of(section.label, textOf(section), section.post?.sources.orEmpty())

    /** A section without a line number is a post, and the notification had room for its opening only. */
    private fun textOf(s: PageSection): String = s.post?.text?.takeIf { s.lineNo == 0 && it.isNotBlank() } ?: s.text

    private fun part(title: String?, text: String, sources: List<String>): String {
        val cited = sources.map { withoutLinks(it).trim() }.filter { it.isNotBlank() }.distinct()
        val source = when (cited.size) {
            0 -> null
            1 -> "المصدر: " + cited.single()
            else -> "المصادر:\n" + cited.joinToString("\n") { "• $it" }
        }
        val body = withoutLinks(text)
        val heading = title?.let { withoutLinks(it) }?.takeIf { it.isNotBlank() && it.trim() != body.trim() }
        return listOfNotNull(heading, body.takeIf { it.isNotBlank() }, source).joinToString("\n")
    }

    private fun finish(parts: List<String>): String = WaDates.textDigits((parts.filter { it.isNotBlank() } + SIGNATURE).joinToString("\n\n"))

    /** The same string when there is no address in it. */
    private fun withoutLinks(text: String): String =
        if (LINK.containsMatchIn(text)) text.replace(LINK, "").replace(Regex("[ \\t]+(?=\\n|$)"), "").replace(Regex("\\n{3,}"), "\n\n").trim() else text
}
