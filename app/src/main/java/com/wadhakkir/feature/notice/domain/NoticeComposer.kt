package com.wadhakkir.feature.notice.domain

import com.wadhakkir.core.notifications.AlertRoom
import com.wadhakkir.core.notifications.AlertText
import com.wadhakkir.feature.worship.domain.Line
import com.wadhakkir.feature.worship.domain.LineType
import com.wadhakkir.feature.worship.domain.Moment
import com.wadhakkir.feature.worship.domain.MomentLabel
import com.wadhakkir.feature.worship.domain.NameAdvice
import com.wadhakkir.feature.worship.domain.NoticeLayout
import com.wadhakkir.feature.worship.domain.Quote
import com.wadhakkir.feature.worship.domain.SectionKind
import com.wadhakkir.feature.worship.domain.WorshipItem
import com.wadhakkir.feature.worship.domain.WorshipLibrary
import java.time.DayOfWeek
import java.time.LocalDate

/** Where and when a notification comes. [prayer] is the lower-case prayer name, null in the morning and evening. */
data class NoticeSlot(
    val moment: Moment,
    val prayer: String? = null,
    /** Set for a notification with its own turn of lines, such as the fasting reminders. */
    val tag: String = "",
) {
    val key: String get() = listOfNotNull(moment.key, prayer, tag.ifEmpty { null }).joinToString(":")
}

/** One section: its short name, its text, and the library item behind it (null for a post or a fixed text). */
data class NoticeSection(val kind: SectionKind, val label: String, val text: String, val itemId: String? = null, val lineNo: Int = 0)

/** How the user wants the notification itself; the reading window is the same for both. */
enum class NoticeForm(val labelAr: String, val aboutAr: String) {
    SHORT("مختصر", "٣ أسطر: النية والاسم والصلاة، تقرؤها في لحظة"),
    FULL("كامل", "من ٣ إلى ٥ أقسام: مع الفائدة والآية"),
}

/** One row of the short form: a name and a text beside it. */
data class ShortRow(val label: String, val text: String)

/**
 * Three to five sections. [shown] of them fit in the notification itself; the reading window shows all of them.
 * [short] are the three rows of the form «مختصر», made from these same sections; empty when one of them has no short text.
 */
data class Notice(val sections: List<NoticeSection>, val shown: List<NoticeSection>, val short: List<ShortRow> = emptyList()) {
    init {
        require(sections.size in MIN..MAX && shown.size in MIN..MAX) { "a notification has $MIN to $MAX sections" }
    }

    /** The one line of the collapsed notification. */
    val body: String get() = shown.first().text

    companion object {
        const val MIN = 3
        const val MAX = 5
        const val SHORT_ROWS = 3
    }
}

/**
 * Which lines each slot has already used, the latest one last. A line does not come back at the same slot until its
 * whole group was used, and then the oldest comes first; [days] keeps the optional lines, whose groups are small, from coming back every day.
 */
data class NoticeHistory(val used: Map<String, List<String>> = emptyMap(), val days: Map<String, Long> = emptyMap(), val today: Pair<Long, Set<String>> = 0L to emptySet()) {
    fun usedIn(group: String): List<String> = used[group].orEmpty()

    /** [ids] in the order they should come: never used first (as [first] orders them), then the oldest use. */
    fun <T> inTurn(group: String, list: List<T>, id: (T) -> String, first: Comparator<T>): List<T> {
        val used = usedIn(group)
        val (old, fresh) = list.partition { id(it) in used }
        return if (fresh.isNotEmpty()) fresh.sortedWith(first) else old.sortedBy { used.indexOf(id(it)) }
    }

    fun shownOn(day: Long): Set<String> = if (today.first == day) today.second else emptySet()

    companion object {
        val EMPTY = NoticeHistory()
    }
}

/**
 * Builds a notification from single lines. Pure and deterministic for the same inputs.
 *
 * The order is always: the intention; the benefit (the dhikr and its benefit after a prayer, in the morning and in
 * the evening); the name of Allah with its own ayah; a scholar's words, only when linked to one of these; and one
 * optional line for the moment. The first three are always there. A line is offered only at its own moments and
 * prayers ([Line.fits]), and nothing is written to fill an empty place.
 *
 * Both forms share this choice and its history, so changing the form neither repeats a line nor changes what comes
 * next. Only when a chosen line has no short text does the short form take the next line that has one.
 */
object NoticeComposer {
    private const val OPTIONAL_REST_DAYS = 3L
    private val DAY_ONLY = setOf("fajr", "dhuhr", "asr")
    /** In Egypt the working week is Sunday to Thursday. */
    private val DAYS_OFF = setOf(DayOfWeek.FRIDAY, DayOfWeek.SATURDAY)

    /** A text that is not in the library takes the place of a section, for example the post of the morning. */
    data class Fixed(val label: String, val text: String)

    data class Result(val notice: Notice, val history: NoticeHistory, val nameId: String?)

    fun compose(
        library: WorshipLibrary,
        slot: NoticeSlot,
        epochDay: Long,
        history: NoticeHistory,
        room: AlertRoom,
        /** The name of the reminder before the prayer goes with the user into that prayer. */
        preferName: String? = null,
        fixed: Map<SectionKind, Fixed> = emptyMap(),
        form: NoticeForm = NoticeForm.FULL,
    ): Result? {
        val chosen = order(library.layout, slot)
        fun of(order: List<SectionKind>, shortOnly: Boolean) = build(library, slot, epochDay, history, room, preferName, fixed, order, shortOnly)
        // Closed sections left too little to say: the order of the app itself, never fewer than three sections.
        val full = of(chosen, false) ?: of(SectionKind.entries, false)
        if (form == NoticeForm.FULL || full == null || full.notice.short.isNotEmpty()) return full
        return listOf(chosen, SectionKind.entries).firstNotNullOfOrNull { order -> of(order, true)?.takeIf { it.notice.short.isNotEmpty() } }
            ?: full // nothing short enough was left: the full form says more, and nothing is ever cut
    }

    /** The dashboard orders the prayers, the morning and the evening; a notification with its own [NoticeSlot.tag] keeps the usual order. */
    private fun order(layout: NoticeLayout, slot: NoticeSlot): List<SectionKind> =
        if (slot.tag.isEmpty()) layout.order(slot.moment, slot.prayer) else SectionKind.entries

    /** [short] is its text for the short form, [about] what a line for the moment speaks of. */
    private class Option(val item: WorshipItem?, val section: NoticeSection, val lines: Int, val short: String = "", val about: MomentLabel? = null)

    /** A line for the moment, or the advice of the name shown. */
    private class Pick(val item: WorshipItem, val label: MomentLabel, val text: String, val short: String)

    /** The third row speaks of the prayer itself: advice for the day is not about it. */
    private val ABOUT_PRAYER = setOf(MomentLabel.PREPARE, MomentLabel.PRAYING, MomentLabel.AFTER, MomentLabel.SUNNAH)
    const val INTENTION_ROW = "النية"
    const val NAME_ROW = "الاسم"

    private fun thirdLabel(slot: NoticeSlot): String = when {
        slot.prayer != null -> "الصلاة"
        slot.moment == Moment.MORNING -> "اليوم"
        else -> "الليلة"
    }

    /** The short text of [line] for its row; empty when it has none, or when the dashboard sent one that is too long. */
    private fun shortOf(line: Line, slot: NoticeSlot): String = when (line.type) {
        LineType.INTENTION -> rowText(INTENTION_ROW, line.short)
        LineType.NAME -> rowText(NAME_ROW, line.short)
        LineType.QUOTE -> "" // a scholar's words are shown whole or not at all
        else -> rowText(thirdLabel(slot), line.short)
    }

    private fun rowText(label: String, short: String): String = short.takeIf { it.isNotBlank() && AlertText.fitsRow(label, it) }.orEmpty()

    /** Exactly three rows, or none. */
    private fun shortRows(picked: Map<SectionKind, Option>, slot: NoticeSlot, fixed: Map<SectionKind, Fixed>): List<ShortRow> {
        fun row(kind: SectionKind, label: String): ShortRow? =
            (fixed[kind]?.takeIf { kind in picked }?.text ?: picked[kind]?.short)?.takeIf { it.isNotBlank() }?.let { ShortRow(label, it) }
        val moment = picked[SectionKind.MOMENT]?.takeIf { slot.prayer == null || it.about in ABOUT_PRAYER }
            ?.short?.takeIf { it.isNotBlank() }?.let { ShortRow(thirdLabel(slot), it) }
        // A post or a narration in this place has its own title above, and is read in the window.
        val benefit = if (SectionKind.BENEFIT in fixed) null else row(SectionKind.BENEFIT, thirdLabel(slot))
        val third = fixed[SectionKind.MOMENT]?.let { ShortRow(it.label, it.text) } ?: if (slot.prayer != null) benefit ?: moment else moment ?: benefit
        val rows = listOfNotNull(row(SectionKind.INTENTION, INTENTION_ROW), row(SectionKind.NAME, NAME_ROW), third)
        return if (rows.size == Notice.SHORT_ROWS) rows else emptyList()
    }

    private fun build(
        library: WorshipLibrary, slot: NoticeSlot, epochDay: Long, history: NoticeHistory, room: AlertRoom,
        preferName: String?, fixed: Map<SectionKind, Fixed>, order: List<SectionKind>,
        /** Only lines with a short text, where there are any. */
        shortOnly: Boolean,
    ): Result? {
        fun option(kind: SectionKind, label: String, text: String, item: WorshipItem?, short: String = "", about: MomentLabel? = null) =
            Option(item, NoticeSection(kind, label, text, item?.id, item?.line?.no ?: 0), AlertText.linesOf(text, room.letters), short, about)

        val mainKinds = listOf(SectionKind.NAME, SectionKind.INTENTION, SectionKind.BENEFIT).filter { it in order }
        val groups = mainKinds.associateWith { kind ->
            fixed[kind]?.let { listOf(option(kind, it.label, it.text, null)) }
                ?: candidates(library, slot, kind, epochDay).mapNotNull { item -> item.line?.let { option(kind, labelOf(it), textOf(it), item, shortOf(it, slot)) } }
                    .let { all -> if (shortOnly) all.filter { it.short.isNotEmpty() }.ifEmpty { all } else all }
        }.filterValues { it.isNotEmpty() }

        // A reminder's own text always stays, so the other sections are chosen for the room beside it.
        val reminder = fixed[SectionKind.MOMENT]?.takeIf { SectionKind.MOMENT in order }?.let { option(SectionKind.MOMENT, it.label, it.text, null) }
        val left = room.copy(lines = room.lines - (reminder?.let { it.lines + AlertRoom.HEADING } ?: 0f))
        val main = pickMain(groups, slot, epochDay, history, left, preferName, shortOnly) ?: return null
        val picked = LinkedHashMap<SectionKind, Option>(main)
        val nameItem = picked[SectionKind.NAME]?.item
        if (SectionKind.QUOTE in order) {
            quote(library, slot, picked.values.mapNotNull { it.item }, epochDay, history)
                ?.let { picked[SectionKind.QUOTE] = option(SectionKind.QUOTE, LineType.QUOTE.labelAr, it.line?.text.orEmpty(), it) }
        }
        if (SectionKind.MOMENT in order) {
            val line = reminder ?: momentLine(library, slot, nameItem, epochDay, history, shortOnly)
                ?.let { option(SectionKind.MOMENT, it.label.labelAr, it.text, it.item, rowText(thirdLabel(slot), it.short), it.label) }
            if (line != null) picked[SectionKind.MOMENT] = line
        }
        if (picked.size < Notice.MIN) return null

        val sections = order.mapNotNull { picked[it] }
        val shown = fitting(sections, room, keep = main.keys + fixed.keys)
        val notice = Notice(sections.map { it.section }, shown.map { it.section }, shortRows(picked, slot, fixed))
        return Result(notice, record(history, picked, slot, epochDay), nameItem?.id)
    }

    /** Every line of [kind] that belongs to this slot. */
    fun candidates(library: WorshipLibrary, slot: NoticeSlot, kind: SectionKind, epochDay: Long): List<WorshipItem> {
        val type = when (kind) {
            SectionKind.INTENTION -> LineType.INTENTION
            SectionKind.BENEFIT -> if (slot.moment == Moment.BEFORE || slot.moment == Moment.AT) LineType.BENEFIT else LineType.DHIKR
            SectionKind.NAME -> LineType.NAME
            SectionKind.QUOTE -> LineType.QUOTE
            SectionKind.MOMENT -> LineType.MOMENT
        }
        val dayOff = LocalDate.ofEpochDay(epochDay).dayOfWeek in DAYS_OFF
        return library.items.values.filter { item ->
            val line = item.line
            line != null && line.type == type && line.fits(slot.moment, slot.prayer) &&
                (type != LineType.NAME || line.ayah.isNotBlank()) &&
                !(dayOff && item.category == "work_intentions")
        }
    }

    /**
     * The name, the intention and the benefit together. For each group the lines not used yet at this slot come
     * first, and among them those not seen anywhere today. The first name that leaves room for an unused intention
     * and benefit wins, so long ayat are paired with short lines and nothing is cut.
     */
    private fun pickMain(
        groups: Map<SectionKind, List<Option>>, slot: NoticeSlot, epochDay: Long, history: NoticeHistory, room: AlertRoom, preferName: String?,
        shortOnly: Boolean,
    ): Map<SectionKind, Option>? {
        if (groups.isEmpty()) return null
        val limit = room.lines - groups.size * AlertRoom.HEADING
        val least = groups.mapValues { (_, list) -> list.minOf { it.lines } }
        val seen = history.shownOn(epochDay)
        fun order(kind: SectionKind) =
            compareBy<Option>({ it.section.itemId in seen }, { stableHash(it.section.itemId.orEmpty() + slot.key + kind.key) })

        // What can never fit beside the shortest others is left aside while anything else is there.
        val usable = groups.mapValues { (kind, list) ->
            list.filter { it.lines + least.filterKeys { k -> k != kind }.values.sum() <= limit }.ifEmpty { list }
        }
        val fresh = usable.mapValues { (kind, list) ->
            val turn = history.inTurn(groupKey(slot, kind), list, { it.section.itemId.orEmpty() }, order(kind))
            // The lines with a short text are fewer and soon all used: a long name must not bring back yesterday's
            // intention because it is the one that fits, so only the older half is offered beside it.
            if (shortOnly && turn.first().section.itemId in history.usedIn(groupKey(slot, kind))) turn.take((turn.size + 1) / 2) else turn
        }.toMutableMap()
        val everything = usable.mapValues { (kind, list) ->
            val used = history.usedIn(groupKey(slot, kind))
            list.sortedWith(compareBy<Option> { used.indexOf(it.section.itemId) }.then(order(kind)))
        }.toMutableMap()
        groups[SectionKind.NAME]?.firstOrNull { it.section.itemId != null && it.section.itemId == preferName }?.let {
            fresh[SectionKind.NAME] = listOf(it)
            everything[SectionKind.NAME] = listOf(it)
        }
        return firstFit(fresh, limit)
            ?: firstFit(fresh.mapValues { (kind, list) -> if (kind == SectionKind.NAME) everything.getValue(kind) else list }, limit)
            ?: firstFit(everything, limit)
            // Very large text on a small phone: the shortest of each, still whole.
            ?: groups.mapValues { (_, list) -> list.minBy { it.lines } }
    }

    private fun firstFit(groups: Map<SectionKind, List<Option>>, limit: Float): Map<SectionKind, Option>? {
        val kinds = groups.keys.toList()
        fun search(index: Int, left: Float): List<Option>? {
            if (index == kinds.size) return emptyList()
            val rest = kinds.drop(index + 1).sumOf { k -> groups.getValue(k).minOf { it.lines } }
            for (option in groups.getValue(kinds[index])) {
                if (option.lines + rest > left) continue
                search(index + 1, left - option.lines)?.let { return listOf(option) + it }
            }
            return null
        }
        return search(0, limit)?.let { found -> kinds.zip(found).toMap() }
    }

    /** A scholar's words about the intention, the name or the dhikr of this same notification, or none. */
    private fun quote(library: WorshipLibrary, slot: NoticeSlot, beside: List<WorshipItem>, epochDay: Long, history: NoticeHistory): WorshipItem? {
        val list = candidates(library, slot, SectionKind.QUOTE, epochDay).filter { it.line?.quote?.let { q -> isLinked(q, beside) } == true }
        val seen = history.shownOn(epochDay)
        return history.inTurn(groupKey(slot, SectionKind.QUOTE), list, { it.id }, compareBy<WorshipItem>({ it.id in seen }, { stableHash(it.id + slot.key) }))
            .firstOrNull()
    }

    fun isLinked(quote: Quote, beside: List<WorshipItem>): Boolean =
        beside.any { it.id in quote.links || (Quote.DHIKR in quote.links && it.line?.type == LineType.DHIKR) }

    /** Preparing before the prayer, the name's own line in it, the Sunnah after it, or one thing to do today. */
    private fun momentLine(
        library: WorshipLibrary, slot: NoticeSlot, name: WorshipItem?, epochDay: Long, history: NoticeHistory, shortOnly: Boolean,
    ): Pick? {
        fun usable(short: String, label: MomentLabel) =
            !shortOnly || rowText(thirdLabel(slot), short).isNotEmpty() && (slot.prayer == null || label in ABOUT_PRAYER)
        fun rested(id: String) = history.days["$id@${slot.key}"]?.let { epochDay - it >= OPTIONAL_REST_DAYS } ?: true
        fun of(advice: NameAdvice?): Pick? =
            if (name != null && advice != null && slot.moment in advice.moments && usable(advice.short, advice.label)) Pick(name, advice.label, advice.text, advice.short) else null

        val own = of(name?.line?.prayerAdvice)
        val group = candidates(library, slot, SectionKind.MOMENT, epochDay).filter { rested(it.id) && it.line?.let { l -> usable(l.short, l.label) } == true }
        val line = history.inTurn(groupKey(slot, SectionKind.MOMENT), group, { it.id }, compareBy<WorshipItem> { stableHash(it.id + slot.key) })
            .firstOrNull()?.let { item -> item.line?.let { Pick(item, it.label, it.text, it.short) } }
        val today = of(name?.line?.lifeAdvice)?.takeIf { slot.prayer == null || slot.prayer in DAY_ONLY }
        return when (slot.moment) {
            Moment.AT -> own ?: line
            Moment.AFTER, Moment.EVENING -> line ?: own ?: today
            Moment.BEFORE -> line ?: own
            Moment.MORNING -> if (Math.floorMod(epochDay, 2L) == 0L) line ?: today else today ?: line
        }
    }

    /** Whole sections only: the optional ones that do not fit stay for the reading window, the last one first. */
    private fun fitting(sections: List<Option>, room: AlertRoom, keep: Set<SectionKind>): List<Option> {
        fun size(list: List<Option>) = list.sumOf { it.lines } + list.size * AlertRoom.HEADING
        var shown = sections
        while (shown.size > Notice.MIN && size(shown) > room.lines) {
            val drop = shown.lastOrNull { it.section.kind !in keep } ?: shown.lastOrNull { it.section.kind == SectionKind.BENEFIT } ?: break
            shown = shown - drop
        }
        return shown
    }

    fun labelOf(line: Line): String = if (line.type == LineType.MOMENT) line.label.labelAr else line.type.labelAr

    /** A name is never separated from its ayah. */
    fun textOf(line: Line): String = if (line.type == LineType.NAME) line.text + "\n" + line.ayah else line.text

    fun groupKey(slot: NoticeSlot, kind: SectionKind): String = "${slot.key}|${kind.key}"

    private fun record(
        history: NoticeHistory, picked: Map<SectionKind, Option>, slot: NoticeSlot, epochDay: Long,
    ): NoticeHistory {
        val used = history.used.toMutableMap()
        val days = history.days.filterValues { epochDay - it in 0..30 }.toMutableMap()
        for ((kind, option) in picked) {
            val id = option.section.itemId ?: continue
            val key = groupKey(slot, kind)
            used[key] = used[key].orEmpty() - id + id
            if (kind == SectionKind.MOMENT) days["$id@${slot.key}"] = epochDay
        }
        val ids = picked.values.mapNotNull { it.section.itemId }
        return NoticeHistory(used, days, epochDay to history.shownOn(epochDay) + ids)
    }

    private fun stableHash(s: String): Int {
        var h = 1125899906842597L
        for (c in s) h = 31 * h + c.code
        return (h xor (h ushr 32)).toInt()
    }
}
