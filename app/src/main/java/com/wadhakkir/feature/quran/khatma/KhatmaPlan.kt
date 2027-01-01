package com.wadhakkir.feature.quran.khatma

import com.wadhakkir.feature.quran.domain.MadinahPageIndex

enum class KhatmaKind(val labelAr: String, val aboutAr: String) {
    FREE("قراءة حرة", "اقرأ متى شئت، وتُحسب لك الصفحات."),
    THIRTY("ثلاثون جزءًا", "جزء كل يوم."),
    SEVEN("ختمة السلف في سبعة أيام", "«فمي بشوق»: الفاتحة، المائدة، يونس، الإسراء، الشعراء، الصافات، ق."),
    DAYS("عدد أيام تختاره", "تُقسم الصفحات على الأيام بالتساوي."),
}

/**
 * Where the user is in their plan. [reached] is the last page of the plan that was read, 0 before the first. The part of a day
 * is fixed when the day begins ([partDay], [partFrom]..[partTo]); there is no calendar of days, so a missed day only moves the plan.
 */
data class KhatmaState(
    val kind: KhatmaKind = KhatmaKind.FREE,
    val days: Int = 30,
    val sittings: Int = 1,
    val reached: Int = 0,
    val partDay: Long = 0,
    val partFrom: Int = 0,
    val partTo: Int = 0,
    val finished: Int = 0,
    /** The pages of [readDay], so that one page is counted once a day. */
    val readDay: Long = 0,
    val readPages: Set<Int> = emptySet(),
    /** Minute of the day, null until the user chooses a reminder. */
    val reminderMinute: Int? = null,
) {
    val planned: Boolean get() = kind != KhatmaKind.FREE
    val partDone: Boolean get() = planned && reached >= partTo
    val partPages: Int get() = if (planned && partTo > 0) partTo - partFrom + 1 else 0
    /** The page to open for the plan. */
    val nextPage: Int get() = if (reached >= KhatmaPlan.PAGES) 1 else reached + 1
}

/** The rules of the plans. Pure. */
object KhatmaPlan {
    const val PAGES = MadinahPageIndex.PAGE_COUNT

    /** «فمي بشوق»: the suras that the seven days of the Salaf begin with. */
    val SEVEN_STARTS = listOf(1, 5, 10, 17, 26, 37, 50)
    val DAYS_ALLOWED = 2..365
    val SITTINGS_ALLOWED = 1..5

    /** The last page of every part of the plan. */
    fun ends(kind: KhatmaKind, days: Int, index: MadinahPageIndex): List<Int> = when (kind) {
        KhatmaKind.FREE -> listOf(PAGES)
        KhatmaKind.THIRTY -> (2..30).map { index.pageForJuz(it) - 1 } + PAGES
        KhatmaKind.SEVEN -> SEVEN_STARTS.drop(1).map { surah ->
            val page = index.pageForSura(surah)
            // A sura that begins in the middle of a page: this page is read on both days.
            if (index.firstAyahOf(page) == surah to 1) page - 1 else page
        } + PAGES
        KhatmaKind.DAYS -> days.coerceIn(DAYS_ALLOWED).let { n -> (1..n).map { (PAGES * it + n - 1) / n } }.distinct()
    }

    /** The state of [day]: its part is fixed at the first look of the day, also after days without reading. */
    fun onDay(s: KhatmaState, day: Long, index: MadinahPageIndex): KhatmaState {
        if (!s.planned || s.partDay == day) return s
        return withPart(s, day, index)
    }

    private fun withPart(s: KhatmaState, day: Long, index: MadinahPageIndex): KhatmaState {
        val reached = if (s.reached >= PAGES) 0 else s.reached
        return s.copy(reached = reached, partDay = day, partFrom = reached + 1, partTo = ends(s.kind, s.days, index).first { it > reached })
    }

    /** «أكمل» after the part of the day is done: the next part joins today. */
    fun goOn(s: KhatmaState, index: MadinahPageIndex): KhatmaState = if (!s.partDone) s else withPart(s, s.partDay, index).copy(partFrom = if (s.reached >= PAGES) 1 else s.partFrom)

    /** A new plan from [fromPage]; what was finished before stays counted. */
    fun choose(s: KhatmaState, kind: KhatmaKind, days: Int, sittings: Int, fromPage: Int, day: Long, index: MadinahPageIndex): KhatmaState {
        val next = s.copy(
            kind = kind, days = days.coerceIn(DAYS_ALLOWED), sittings = sittings.coerceIn(SITTINGS_ALLOWED),
            reached = (fromPage - 1).coerceIn(0, PAGES - 1), partDay = 0, partFrom = 0, partTo = 0,
        )
        return onDay(next, day, index)
    }

    class Read(val state: KhatmaState, /** False when this page was counted today already. */ val counted: Boolean, val partJustDone: Boolean, val khatmaJustDone: Boolean)

    /**
     * The user stayed on [page]. It moves the khatma only when it is its next page: a look at another sura counts, and moves nothing. Without a
     * plan it must also have been opened from the khatma ([inKhatma]), so that free reading never walks it.
     */
    fun read(before: KhatmaState, page: Int, day: Long, index: MadinahPageIndex, inKhatma: Boolean = false): Read {
        val s = onDay(before, day, index).let { if (!it.planned && inKhatma && it.reached >= PAGES) it.copy(reached = 0) else it }
        val today = if (s.readDay == day) s.readPages else emptySet()
        val counted = page !in today
        val moved = (s.planned || inKhatma) && s.reached < PAGES && page == s.reached + 1
        val next = s.copy(
            readDay = day, readPages = today + page,
            reached = if (moved) page else s.reached,
            finished = s.finished + if (moved && page == PAGES) 1 else 0,
        )
        return Read(next, counted, partJustDone = moved && (if (s.planned) page == s.partTo else page == PAGES), khatmaJustDone = moved && page == PAGES)
    }

    private val TURNS = listOf("الأولى", "الثانية", "الثالثة", "الرابعة", "الخامسة", "السادسة", "السابعة", "الثامنة", "التاسعة", "العاشرة")

    /** «ختمتك الأولى», after [finished] others. */
    fun nameAr(finished: Int): String = TURNS.getOrNull(finished)?.let { "ختمتك $it" } ?: "ختمة جديدة"

    /** The part of the day in [KhatmaState.sittings] pieces, as equal as whole pages allow. */
    fun sittings(s: KhatmaState): List<IntRange> {
        val pages = s.partPages
        if (pages == 0) return emptyList()
        val n = minOf(s.sittings, pages)
        return (0 until n).map { i -> (s.partFrom + pages * i / n) until (s.partFrom + pages * (i + 1) / n) }
    }

    /** The next time of the one reminder of a day, or null when it is off or the part is done. [minute] is of the day. */
    fun remindsAt(s: KhatmaState, today: Long, nowMinute: Int): Pair<Long, Int>? {
        val minute = s.reminderMinute ?: return null
        val doneToday = if (s.planned) s.partDay == today && s.partDone else s.readDay == today && s.readPages.isNotEmpty()
        return (if (nowMinute < minute && !doneToday) today else today + 1) to minute
    }
}
