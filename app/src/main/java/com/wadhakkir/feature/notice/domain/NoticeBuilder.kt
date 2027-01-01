package com.wadhakkir.feature.notice.domain

import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.worship.domain.Line
import com.wadhakkir.feature.worship.domain.LineType
import com.wadhakkir.feature.worship.domain.Moment
import com.wadhakkir.feature.worship.domain.MomentLabel
import com.wadhakkir.feature.worship.domain.Quote
import com.wadhakkir.feature.worship.domain.WorshipItem
import com.wadhakkir.feature.worship.domain.WorshipLibrary
import java.time.DayOfWeek
import java.time.LocalDate

/** Where and when a notification comes. [prayer] is the lower-case prayer name, null at sunrise and at night. */
data class NoticeSlot(
    val moment: Moment,
    val prayer: String? = null,
    /** Set for a notification with its own turn of lines, such as the fasting reminders. */
    val tag: String = "",
    /** The night notification comes at «وقت القيام» and not before sleep. */
    val qiyam: Boolean = false,
) {
    val key: String get() = listOfNotNull(moment.key, prayer, tag.ifEmpty { null }).joinToString(":")
}

/** One part of the reading window: its short name, its text, and what stands behind it: an item of the library, or a post. */
data class NoticeSection(val label: String, val text: String, val itemId: String? = null, val lineNo: Int = 0, val post: PagePost? = null)

/** How the user wants the notification itself; the reading window is the same for both. The names in the code are those that are saved. */
enum class NoticeForm(val labelAr: String) { FULL("الطويل"), SHORT("القصير") }

/** One whole sentence of the notification. [mark] is the piece of it in colour; empty when nothing is coloured. An ayah belongs to the name before it. */
data class Sentence(val part: Part, val text: String, val mark: String = "")

/** What a sentence is about, and the group whose texts take turns there. */
enum class Part(val key: String, val labelAr: String) {
    PRAYER("niyyah", "النية"), PREPARE("prepare", "قبل الصلاة"), NAME("name", "الاسم والآية"), AYAH("ayah", "الآية"), OWN("own", "في يومك"),
    MEANING("meaning", "معنى تستحضره"), AFTER("niyyah", "النية"), DHIKR("dhikr", "الذكر"), WORK("niyyah", "نية العمل"), DAILY("daily", "نية اليوم"), EATING("eating", "نية الأكل"),
    QIYAM("qiyam", "القيام"), DEATH("death", "الموت والحساب"), SLEEP("sleep", "الذكر"), WAKING("waking", "الذكر"), BENEFIT("faidah", "الفائدة"),
    /** The own words of a reminder, such as the question on the eve of a fast. */
    TEXT("text", ""),
}

/** Whether people eat on this day. On a recommended day without an answer the person may be fasting, and eating is not spoken of. */
enum class EatingDay { ORDINARY, FASTING, MAYBE }

/** The kinds of notifications and the order of their sentences. */
enum class NoticeKind(val long: List<Part>, val short: List<Part>) {
    BEFORE(listOf(Part.PRAYER, Part.PREPARE, Part.NAME, Part.AYAH, Part.OWN), listOf(Part.PRAYER, Part.BENEFIT, Part.NAME, Part.AYAH)),
    AT(listOf(Part.PRAYER, Part.NAME, Part.AYAH, Part.OWN, Part.MEANING), listOf(Part.PRAYER, Part.BENEFIT, Part.NAME, Part.AYAH)),
    AFTER(listOf(Part.AFTER, Part.DHIKR, Part.NAME, Part.AYAH, Part.OWN), listOf(Part.AFTER, Part.DHIKR, Part.NAME, Part.AYAH)),
    SUNRISE(listOf(Part.WORK, Part.EATING, Part.NAME, Part.AYAH, Part.OWN), listOf(Part.WORK, Part.EATING, Part.NAME, Part.AYAH)),
    IFTAR(listOf(Part.PRAYER, Part.EATING, Part.NAME, Part.AYAH, Part.OWN), listOf(Part.PRAYER, Part.EATING, Part.NAME, Part.AYAH)),
    NIGHT(listOf(Part.QIYAM, Part.DEATH, Part.SLEEP, Part.NAME, Part.AYAH), listOf(Part.QIYAM, Part.DEATH, Part.NAME, Part.AYAH)),
    QIYAM(listOf(Part.QIYAM, Part.DEATH, Part.WAKING, Part.NAME, Part.AYAH), listOf(Part.QIYAM, Part.DEATH, Part.NAME, Part.AYAH));

    companion object {
        fun of(slot: NoticeSlot, eating: EatingDay): NoticeKind = when (slot.moment) {
            Moment.BEFORE -> BEFORE
            Moment.AT -> if (slot.prayer == "maghrib" && eating == EatingDay.FASTING) IFTAR else AT
            Moment.AFTER -> AFTER
            Moment.MORNING -> SUNRISE
            Moment.EVENING -> if (slot.qiyam) QIYAM else NIGHT
        }
    }
}

/** A hadith of the section «الموت», exactly as in hadith_80.json. */
data class DeathHadith(val book: String, val number: Int, val text: String) {
    val id: String get() = "hadith:$number"
    val quoted: String get() = "«$text» [$book: ${WaDates.digits(number.toString())}]"

    /** Those that fit whole in a notification; the others are read in the window. */
    val isShort: Boolean get() = number in SHORT

    companion object {
        const val SECTION = "الموت"
        private val SHORT = setOf(2877, 6507, 1631, 6514)
    }
}

/**
 * What all notifications together have used: [order], the latest one last, [days], the day of the last use, and [last], the texts of
 * the notification before this one.
 */
data class NoticeHistory(val order: List<String> = emptyList(), val days: Map<String, Long> = emptyMap(), val last: Set<String> = emptySet()) {

    companion object {
        val EMPTY = NoticeHistory()

        /** Until 1.2.0 each notification had its own list, [used], with its days as «id@list». One list is made of them, by the day of the last use. */
        fun ofLists(used: Map<String, List<String>>, daysIn: Map<String, Long>): NoticeHistory {
            val days = HashMap<String, Long>()
            for ((key, day) in daysIn) key.substringBefore('@').let { days[it] = maxOf(day, days[it] ?: day) }
            return NoticeHistory(used.values.flatten().distinct().sortedBy { days[it] ?: Long.MIN_VALUE }, days)
        }
    }
}

/**
 * The sentences of one notification, in both forms, and what the reading window shows. [forms] go from the wanted one to
 * smaller ones, for very large letters: whole sentences are left out, and a name always keeps its ayah.
 */
data class Notice(val long: List<Sentence>, val short: List<Sentence>, val window: List<NoticeSection>) {
    fun forms(form: NoticeForm): List<List<Sentence>> {
        val name = short.filter { it.part == Part.NAME || it.part == Part.AYAH }
        val first = short.first { it !in name }
        return (listOf(long).takeIf { form == NoticeForm.FULL }.orEmpty() + listOf(short, listOf(first) + name) +
            // The question of a reminder is never left out for a name.
            listOf(name).filter { first.part != Part.TEXT } + listOf(listOf(first))).distinct()
    }
}

/**
 * Builds a notification from single lines. Pure and the same for the same inputs.
 *
 * All notifications share one history. A name comes back only after every other name was used, which is days later. Any other sentence rests for a
 * whole day at least ([LEAST_DAYS]); when all texts of a place rest, another text of the same moment stands there. Among those that may
 * come: first a new one, then one linked to the name, then the one used longest ago.
 *
 * Food, work and provision are spoken of once a day, at sunrise (food at Maghrib on a day of fasting). The names that speak of them wait for the sunrise.
 */
object NoticeBuilder {
    /** A link may bring a text back after this many days. */
    const val REST_DAYS = 7L
    /** And nothing may before the day after tomorrow: the owner, 1 January 2027. Only the one text about eating comes each morning. */
    const val LEAST_DAYS = 2L
    /** The one text about eating, until the dashboard has more. */
    private val EATING = setOf("int_daily_eating")
    /** For waking at night: the third sentence at «وقت القيام». */
    private val WAKING = setOf("np_008_knots", "np_009_wake_dhikr")
    private val DEATH = setOf("pm_015_malik")
    private val LIVING = Regex("رزق|كسب|طعام|عملك|الأكل")
    /** In Egypt the working week is Sunday to Thursday. */
    private val DAYS_OFF = setOf(DayOfWeek.FRIDAY, DayOfWeek.SATURDAY)

    /** One text that can stand in a place. */
    private class Option(val id: String, val item: WorshipItem?, val hadith: DeathHadith? = null) {
        val text: String get() = item?.line?.text ?: hadith?.quoted.orEmpty()
    }

    data class Result(val notice: Notice, val history: NoticeHistory, val nameId: String?)

    /** How many lines a text takes when nothing can be measured: only for choosing among texts whose turn is equal. */
    fun roughLines(text: String): Int = text.lines().sumOf { (it.count { c -> c.isLetter() || c == ' ' } + LETTERS - 1) / LETTERS }.coerceAtLeast(1)
    private const val LETTERS = 46

    /** Null only when the library has no name or no text at all for this moment. */
    fun compose(
        library: WorshipLibrary, slot: NoticeSlot, epochDay: Long, history: NoticeHistory, hadiths: List<DeathHadith> = emptyList(),
        eating: EatingDay = EatingDay.ORDINARY,
        /** For the sample on the settings page. */
        preferName: String? = null,
        linesOf: (String) -> Int = ::roughLines,
        /** A post that the dashboard chose for this time: it stands first in the window. */
        post: PagePost? = null,
    ): Result? {
        val kind = NoticeKind.of(slot, eating)
        val turn = Turn(library, slot, epochDay, history, linesOf)
        val groups = groups(library, slot, kind, epochDay, eating, hadiths)
        val names = groups.getValue(Part.NAME)
        val parts = (kind.long + kind.short).distinct() - setOf(Part.NAME, Part.AYAH, Part.OWN)
        val name = names.firstOrNull { it.id == preferName }?.also(turn::take) ?: turn.pickName(names) ?: return null
        val picked = LinkedHashMap<Part, Option>()
        val others = others(library, slot, kind)
        for (part in parts) picked[part] = turn.pick(groups.getValue(part), name.item, if (part == Part.EATING) emptyList() else others) ?: return null
        val item = name.item!!
        val line = item.line!!
        val own = own(line, slot.moment)
        fun sentence(part: Part): Sentence? = when (part) {
            Part.NAME -> Sentence(part, line.text, library.mark(item, LineMark.TEXT))
            Part.AYAH -> Sentence(part, line.ayah, library.mark(item, LineMark.AYAH))
            Part.OWN -> own?.let { (mark, advice) -> Sentence(part, advice.text, library.mark(item, mark)) }
            else -> picked.getValue(part).let { Sentence(part, it.text, it.item?.let { i -> library.mark(i, LineMark.TEXT) } ?: LineMarks.rule(it.hadith?.text.orEmpty())) }
        }
        fun section(part: Part): NoticeSection? = when (part) {
            Part.NAME -> NoticeSection(part.labelAr, line.text + "\n" + line.ayah, item.id, line.no)
            Part.AYAH -> null
            Part.OWN -> own?.let { (mark, advice) -> NoticeSection(if (mark == LineMark.LIFE) part.labelAr else advice.label.labelAr, advice.text, item.id, line.no) }
            else -> picked.getValue(part).let { NoticeSection(labelOf(part, it), it.text, it.item?.id, it.item?.line?.no ?: 0, it.hadith?.let(::postOf)) }
        }
        val window = listOfNotNull(post?.let { NoticeSection(it.title, it.text, post = it) }) +
            (kind.long + kind.short).distinct().mapNotNull(::section) + extras(library, slot, kind, turn, groups, picked, item, hadiths)
        return Result(Notice(kind.long.mapNotNull(::sentence), kind.short.mapNotNull(::sentence), window), turn.after(), item.id)
    }

    /** A reminder with its own words, such as those of a fasting day: an intention, a narration when there is one, a name with its ayah, and [text], which always stays. */
    fun remind(
        library: WorshipLibrary, slot: NoticeSlot, epochDay: Long, history: NoticeHistory, intention: String, quote: NoticeSection?, label: String, text: String,
        linesOf: (String) -> Int = ::roughLines,
    ): Result? {
        val turn = Turn(library, slot, epochDay, history, linesOf)
        val item = turn.pickName(names(library, slot))?.item ?: return null
        val line = item.line!!
        val name = listOf(Sentence(Part.NAME, line.text, library.mark(item, LineMark.TEXT)), Sentence(Part.AYAH, line.ayah, library.mark(item, LineMark.AYAH)))
        val first = Sentence(Part.PRAYER, intention, LineMarks.rule(intention))
        val own = Sentence(Part.TEXT, text, LineMarks.rule(text))
        val said = quote?.let { Sentence(Part.BENEFIT, it.text, LineMarks.rule(it.text)) }
        val window = listOfNotNull(NoticeSection(Part.PRAYER.labelAr, intention), quote, NoticeSection(Part.NAME.labelAr, line.text + "\n" + line.ayah, item.id, line.no), NoticeSection(label, text))
        // The own words stand in the place that is never left out.
        return Result(Notice(listOfNotNull(first, said) + name + own, listOf(own, first) + name, window), turn.after(), item.id)
    }

    fun linked(a: WorshipItem?, b: WorshipItem?): Boolean = a != null && b != null && (a.id in b.related || b.id in a.related)

    /** Whether a text speaks of food, work or provision. A name does when one of its lines does. */
    fun isOfLiving(item: WorshipItem?): Boolean = item?.line?.let { l -> listOfNotNull(l.text, l.prayerAdvice?.text, l.lifeAdvice?.text).any { LIVING.containsMatchIn(it) } } == true

    /** The choices of one notification: what was taken, and the history after it. */
    private class Turn(private val library: WorshipLibrary, private val slot: NoticeSlot, private val day: Long, private val before: NoticeHistory, private val linesOf: (String) -> Int) {
        private val taken = LinkedHashSet<String>()
        /** What only the window shows: it has its turns too, and does not count as seen in a notification. */
        private val beside = LinkedHashSet<String>()
        /** Two items may say the same, such as a dhikr of the morning and of the evening: they rest together, under the id of the first. */
        private val firstOf = HashMap<String, String>().apply { library.items.values.forEach { i -> i.line?.text?.let { putIfAbsent(it, i.id) } } }
        private fun idOf(o: Option): String = firstOf[o.text] ?: o.id
        private val turns = before.order.withIndex().associate { (i, id) -> id to i }

        fun take(option: Option) { taken += idOf(option) }

        /** -1: never used. */
        private fun turnOf(o: Option) = turns[idOf(o)] ?: -1
        private fun lines(o: Option) = linesOf(o.item?.line?.takeIf { it.type == LineType.NAME }?.let { it.text + "\n" + it.ayah } ?: o.text)
        /** The number of lines only decides between equal turns. */
        private val longestAgo = compareBy<Option>(::turnOf, ::lines, { stableHash(it.id + slot.key) })

        fun pickName(all: List<Option>): Option? {
            val (living, others) = all.partition { isOfLiving(it.item) }
            val next = others.minWithOrNull(longestAgo)
            if (slot.moment != Moment.MORNING) return (next ?: living.minWithOrNull(longestAgo))?.also(::take)
            // One of those that wait for the sunrise, when its turn has come.
            val due = living.filter { next == null || turnOf(it) <= turnOf(next) }
            return (due.minWithOrNull(longestAgo) ?: next)?.also(::take)
        }

        /** [others]: what may stand in this place while all of its own texts rest. */
        fun pick(all: List<Option>, name: WorshipItem?, others: List<Option> = emptyList()): Option? {
            // A text stands once in a notification, unless its group has nothing else.
            val free = all.filter { idOf(it) !in taken }.ifEmpty { all }
            fun List<Option>.rested(days: Long) = filter { o -> idOf(o) !in taken && before.days[idOf(o)]?.let { day - it >= days } ?: true }
            val wished = compareBy<Option>({ turnOf(it) >= 0 }, { !linked(it.item, name) }).then(longestAgo)
            return (free.rested(REST_DAYS).minWithOrNull(wished) ?: free.rested(LEAST_DAYS).minWithOrNull(longestAgo)
                ?: others.rested(LEAST_DAYS).minWithOrNull(longestAgo) ?: free.minWithOrNull(longestAgo))?.also(::take)
        }

        fun pickBeside(all: List<Option>, name: WorshipItem?): Option? {
            val free = all.filter { idOf(it) !in taken && idOf(it) !in beside }.ifEmpty { all }
            return free.minWithOrNull(compareBy<Option>({ turnOf(it) >= 0 }, { !linked(it.item, name) }).then(longestAgo))?.also { beside += idOf(it) }
        }

        fun after(): NoticeHistory =
            NoticeHistory((beside - taken).let { b -> before.order.filter { it !in taken && it !in b } + b + taken }, before.days.filterValues { day - it in 0..30 } + taken.associateWith { day }, taken.toSet())
    }

    private fun names(library: WorshipLibrary, slot: NoticeSlot): List<Option> =
        library.items.values.filter { i -> i.line?.let { it.type == LineType.NAME && it.ayah.isNotBlank() && it.fits(slot.moment, slot.prayer) } == true }.map { Option(it.id, it) }

    /** Every text that can stand in each place of this notification. */
    private fun groups(library: WorshipLibrary, slot: NoticeSlot, kind: NoticeKind, epochDay: Long, eating: EatingDay, hadiths: List<DeathHadith>): Map<Part, List<Option>> {
        val on = library.items.values.filter { it.line?.on == true }
        val here = on.filter { it.line!!.fits(slot.moment, slot.prayer) }
        val intentions = here.filter { it.line!!.type == LineType.INTENTION }
        val texts = here.filter { it.line!!.type in setOf(LineType.BENEFIT, LineType.DHIKR, LineType.MOMENT) }
        val daily = intentions.filter { it.category == "daily_intentions" && it.id !in EATING }
        val rests = LocalDate.ofEpochDay(epochDay).dayOfWeek in DAYS_OFF
        fun of(part: Part): List<WorshipItem> = when (part) {
            Part.PRAYER, Part.AFTER -> intentions
            Part.PREPARE -> here.filter { it.category == "prayer_preparation" }
            Part.MEANING -> here.filter { it.category == "prayer_meanings" }
            Part.BENEFIT -> here.filter { it.line!!.type == LineType.BENEFIT }
            Part.DHIKR -> here.filter { it.line!!.type == LineType.DHIKR }
            Part.WORK -> if (rests) daily else intentions.filter { it.category == "work_intentions" }
            Part.DAILY -> daily
            // At sunrise only on a day on which people eat; at Maghrib of a fasting day always.
            Part.EATING -> if (kind == NoticeKind.IFTAR || eating == EatingDay.ORDINARY) on.filter { it.id in EATING } else daily
            Part.QIYAM -> here.filter { (it.category == "night_prayer" || it.category == "witr") && !(kind == NoticeKind.QIYAM && it.id in WAKING) }
            Part.DEATH -> on.filter { it.id in DEATH }
            Part.SLEEP -> here.filter { it.category == "sleep_adhkar" }
            Part.WAKING -> on.filter { it.id in WAKING }
            Part.NAME, Part.AYAH, Part.OWN, Part.TEXT -> emptyList()
        }
        return Part.entries.associateWith { part ->
            when (part) {
                Part.NAME -> names(library, slot)
                Part.DEATH -> of(part).map { Option(it.id, it) } + hadiths.filter { it.isShort }.map { Option(it.id, null, it) }
                // What the dashboard switched off leaves no empty place.
                else -> of(part).ifEmpty { if (part in INTENTIONS) intentions.filter { it.id !in EATING } else texts }
                    .let { all -> if (kind == NoticeKind.SUNRISE || part == Part.EATING) all else all.filterNot(::isOfLiving).ifEmpty { all } }.map { Option(it.id, it) }
            }
        }
    }

    /** Every sentence of this moment that is not a name; the words of a scholar belong to the window, and the one text about eating to its own place. */
    private fun others(library: WorshipLibrary, slot: NoticeSlot, kind: NoticeKind): List<Option> = library.items.values.filter { i ->
        i.line?.let { it.type != LineType.NAME && it.type != LineType.QUOTE && it.fits(slot.moment, slot.prayer) } == true && i.id !in EATING && (kind == NoticeKind.SUNRISE || !isOfLiving(i))
    }.map { Option(it.id, it) }

    private val INTENTIONS = setOf(Part.PRAYER, Part.AFTER, Part.WORK, Part.DAILY, Part.EATING)

    /** The name's own line: about the prayer when it is meant for this moment, otherwise about the day. Every name has one of the two. */
    private fun own(line: Line, moment: Moment) = line.prayerAdvice?.takeIf { moment in it.moments && moment != Moment.MORNING }?.let { LineMark.PRAYER to it }
        ?: line.lifeAdvice?.let { LineMark.LIFE to it } ?: line.prayerAdvice?.let { LineMark.PRAYER to it }

    private fun labelOf(part: Part, option: Option): String = when {
        option.item?.category == "daily_intentions" && option.id !in EATING -> Part.DAILY.labelAr
        else -> part.labelAr
    }

    private fun postOf(h: DeathHadith) = PagePost(h.id, "${h.book}، رقم ${WaDates.digits(h.number.toString())}", "«${h.text}»", listOf("${h.book} (${h.number})"))

    /** What the notification no longer shows and the window still does: the benefit, a scholar's words about these texts, and the line of the hour. */
    private fun extras(
        library: WorshipLibrary, slot: NoticeSlot, kind: NoticeKind, turn: Turn, groups: Map<Part, List<Option>>, picked: Map<Part, Option>, name: WorshipItem, hadiths: List<DeathHadith>,
    ): List<NoticeSection> {
        val out = ArrayList<NoticeSection>()
        fun add(label: String, o: Option) { out += NoticeSection(label, o.text, o.item?.id, o.item?.line?.no ?: 0, o.hadith?.let(::postOf)) }
        val benefit = if (slot.moment == Moment.BEFORE || slot.moment == Moment.AT) Part.BENEFIT else Part.DHIKR
        if (benefit !in picked && picked.keys.none { it == Part.SLEEP || it == Part.WAKING }) groups.getValue(benefit).takeIf { it.isNotEmpty() }?.let { turn.pickBeside(it, name) }?.let { add(if (it.item?.line?.type == LineType.DHIKR) Part.DHIKR.labelAr else Part.BENEFIT.labelAr, it) }
        val beside = picked.values.mapNotNull { it.item } + name
        fun fitting(type: LineType) = library.items.values.filter { i -> i.line?.let { it.type == type && it.fits(slot.moment, slot.prayer) } == true }.map { Option(it.id, it) }
        fitting(LineType.QUOTE).filter { isLinked(it.item!!.line!!.quote ?: return@filter false, beside) }.takeIf { it.isNotEmpty() }?.let { turn.pickBeside(it, name) }?.let { add(LineType.QUOTE.labelAr, it) }
        fitting(LineType.MOMENT).filter { o -> picked.values.none { it.id == o.id } }.takeIf { it.isNotEmpty() }?.let { turn.pickBeside(it, name) }?.let { add(it.item!!.line!!.label.labelAr, it) }
        if (kind == NoticeKind.NIGHT || kind == NoticeKind.QIYAM) {
            hadiths.filter { !it.isShort }.map { Option(it.id, null, it) }.takeIf { it.isNotEmpty() }?.let { turn.pickBeside(it, null) }?.let { add(Part.DEATH.labelAr, it) }
        }
        return out
    }

    fun isLinked(quote: Quote, beside: List<WorshipItem>): Boolean =
        beside.any { it.id in quote.links || (Quote.DHIKR in quote.links && it.line?.type == LineType.DHIKR) }

    private fun stableHash(s: String): Int {
        var h = 1125899906842597L
        for (c in s) h = 31 * h + c.code
        return (h xor (h ushr 32)).toInt()
    }
}
