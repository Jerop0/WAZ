package com.wadhakkir.feature.widget

import com.wadhakkir.feature.azkar.data.AzkarItem
import com.wadhakkir.feature.worship.domain.Line
import com.wadhakkir.feature.worship.domain.LineType
import com.wadhakkir.feature.worship.domain.Moment
import com.wadhakkir.feature.worship.domain.WorshipItem
import com.wadhakkir.feature.worship.domain.WorshipLibrary
import kotlin.random.Random
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** The kinds of sentences outside the app. Each goes round by itself. */
enum class LineGroup { DHIKR, NAME, INTENTION, BENEFIT }

/** The places outside the app that show a sentence. */
enum class PhoneScreen { WIDGET, LOCK, DHIKR }

/** One text of ours. [forms]: the whole text first, then whole shorter ways to say it for a place with less room. Never a piece of one. */
data class PhoneLine(val id: String, val group: LineGroup, val forms: List<String>) {
    fun fitting(fits: (String) -> Boolean): String? = forms.firstOrNull(fits)
}

/** The texts outside the app. Pure. */
object PhoneLines {
    /** The adhkar of حصن المسلم that belong to no hour and no occasion, by their number in the book. */
    val GENERAL = listOf(91, 96, 92, 98, 128, 124, 59, 61, 83, 87, 121, 122, 123, 136, 139, 259, 264)
    private val MARKS = Regex("[\u064B-\u065F\u0670\u06D6-\u06ED\u0640]")
    private val SAID = Regex("\\(\\((.+?)\\)\\)", RegexOption.DOT_MATCHES_ALL)
    private const val DAY_STARTS = 4 * 60
    private const val EVENING_STARTS = 17 * 60

    /** Letters, without vowel marks. */
    fun letters(text: String): Int = MARKS.replace(text, "").length

    /** What is said, without the book's own brackets and its note on how often. Null when the text has another form. */
    fun said(text: String): String? = SAID.find(text)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() && '(' !in it && '\n' !in it }

    fun adhkar(book: List<AzkarItem>): List<PhoneLine> = book.filter { it.ref in GENERAL }.sortedBy { GENERAL.indexOf(it.ref) }.distinctBy { it.ref }
        .mapNotNull { item -> said(item.text)?.let { PhoneLine("dhikr_${item.ref}", LineGroup.DHIKR, listOf(it)) } }

    /** Everything that suits this minute of the day: adhkar, the names of Allah with their meaning, intentions and benefits. */
    fun of(library: WorshipLibrary, adhkar: List<PhoneLine>, minute: Int): List<PhoneLine> = adhkar + library.items.values.mapNotNull { item ->
        val line = item.line?.takeIf { it.on && it.prayers.isEmpty() && suits(it, minute) } ?: return@mapNotNull null
        when {
            item.isName -> PhoneLine(item.id, LineGroup.NAME, name(item, line))
            line.type == LineType.INTENTION -> PhoneLine(item.id, LineGroup.INTENTION, listOf(line.text, line.short).filter { it.isNotBlank() }.distinct())
            line.type == LineType.BENEFIT -> PhoneLine(item.id, LineGroup.BENEFIT, listOf(line.text, line.short).filter { it.isNotBlank() }.distinct())
            else -> null
        }
    }

    /** «نم بنية…» is not for noon. What belongs around the prayers fits every hour. */
    private fun suits(line: Line, minute: Int): Boolean =
        line.moments.any { it == Moment.BEFORE || it == Moment.AT || it == Moment.AFTER } || (if (minute in DAY_STARTS until EVENING_STARTS) Moment.MORNING else Moment.EVENING) in line.moments

    /** A name never stands alone: «المصور: يعطي كل مخلوق صورته…», a shorter meaning, or «من أسماء الله: المصور». */
    private fun name(item: WorshipItem, line: Line): List<String> {
        fun meaning(text: String, sign: String): String? = text.takeIf { it.startsWith(item.title + sign) }?.removePrefix(item.title + sign)?.trim()?.takeIf { it.isNotEmpty() }
        val whole = meaning(line.text, " —") ?: meaning(line.text, ":") ?: meaning(line.text, "،")
        return listOfNotNull(whole, meaning(line.short, "،")).map { "${item.title}: $it" }.distinct() + "من أسماء الله: ${item.title}"
    }
}

/**
 * Who showed what. On one screen no sentence comes back before the others of its group were used there, one that no screen has shown yet
 * comes first, and two screens never show the same one together. Kept between the updates; pure.
 */
data class PhoneTurns(
    /** What each screen has used of each group in this round, as "WIDGET:NAME". */
    val used: Map<String, List<String>> = emptyMap(),
    val shown: Map<PhoneScreen, String> = emptyMap(),
    /** The group that each screen showed last. */
    val last: Map<PhoneScreen, LineGroup> = emptyMap(),
) {
    data class Turn(val turns: PhoneTurns, val line: PhoneLine, val text: String)

    /** What [screen] shows now, if it still exists and has room. */
    fun now(screen: PhoneScreen, lines: List<PhoneLine>, fits: (String) -> Boolean): Turn? {
        val line = lines.firstOrNull { it.id == shown[screen] } ?: return null
        return line.fitting(fits)?.let { Turn(this, line, it) }
    }

    /** The next sentence of [screen]: the groups take turns. Null when nothing has room. */
    fun next(screen: PhoneScreen, lines: List<PhoneLine>, random: Random, fits: (String) -> Boolean): Turn? {
        val groups = LineGroup.entries.filter { g -> if (screen == PhoneScreen.DHIKR) g == LineGroup.DHIKR else lines.any { it.group == g } }
        val from = last[screen]?.let { groups.indexOf(it) + 1 } ?: 0
        fun turn(mayWait: Boolean): Turn? = groups.indices.firstNotNullOfOrNull { i -> nextOf(groups[(from + i) % groups.size], screen, lines, random, fits, mayWait) }
        return turn(true) ?: turn(false)
    }

    private fun nextOf(group: LineGroup, screen: PhoneScreen, lines: List<PhoneLine>, random: Random, fits: (String) -> Boolean, mayWait: Boolean): Turn? {
        val beside = shown.filterKeys { it != screen }.values.toSet()
        val all = lines.filter { it.group == group && it.id !in beside }.shuffled(random)
        val mine = key(screen, group)
        val before = used[mine].orEmpty().toSet()
        val anywhere = PhoneScreen.entries.flatMap { used[key(it, group)].orEmpty() }.toSet()
        fun pick(from: List<PhoneLine>, isNewRound: Boolean): Turn? {
            for (line in from) {
                val text = line.fitting(fits) ?: continue
                return Turn(copy(used = used + (mine to (if (isNewRound) emptyList() else used[mine].orEmpty()) + line.id), shown = shown + (screen to line.id), last = last + (screen to group)), line, text)
            }
            return null
        }
        val left = all.filter { it.id !in before }
        val fresh = pick(left.filter { it.id !in anywhere }, false) ?: pick(left.filter { it.id in anywhere }, false)
        if (fresh != null) return fresh
        // The last one of the round stands on another screen now: this group waits for it, and another one has its turn.
        if (mayWait && lines.any { it.group == group && it.id in beside && it.id !in before && it.fitting(fits) != null }) return null
        // All of them were used: a new round, and not with the one that ended the last.
        return pick(all.filter { it.id != used[mine]?.lastOrNull() }, true) ?: pick(all, true)
    }

    /** A screen that is not there any more holds no sentence back. */
    fun without(screen: PhoneScreen): PhoneTurns = copy(shown = shown - screen)

    fun toJson(): String = JSONObject()
        .put("used", JSONObject().apply { used.forEach { (k, v) -> put(k, JSONArray(v)) } })
        .put("shown", JSONObject().apply { shown.forEach { (k, v) -> put(k.name, v) } })
        .put("last", JSONObject().apply { last.forEach { (k, v) -> put(k.name, v.name) } }).toString()

    companion object {
        private fun key(screen: PhoneScreen, group: LineGroup) = "${screen.name}:${group.name}"

        /** Anything unreadable begins again: nothing but the order is lost. */
        fun parse(json: String?): PhoneTurns {
            if (json == null) return PhoneTurns()
            return try {
                val o = JSONObject(json)
                val used = o.getJSONObject("used")
                val shown = o.getJSONObject("shown")
                val last = o.getJSONObject("last")
                PhoneTurns(
                    used.keys().asSequence().associateWith { k -> used.getJSONArray(k).let { a -> List(a.length()) { a.getString(it) } } },
                    PhoneScreen.entries.mapNotNull { s -> shown.optString(s.name).takeIf { it.isNotEmpty() }?.let { s to it } }.toMap(),
                    PhoneScreen.entries.mapNotNull { s -> LineGroup.entries.firstOrNull { it.name == last.optString(s.name) }?.let { s to it } }.toMap(),
                )
            } catch (_: JSONException) {
                PhoneTurns()
            }
        }
    }
}
