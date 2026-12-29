package com.wadhakkir.feature.worship.domain

import org.json.JSONArray
import org.json.JSONObject

/** One source shown under the full post: the book and its number, with the grade. Never a website. */
data class WorshipSource(val citation: String, val grade: String?)

/** What a line is. The order of the sections of a notification follows [SectionKind], not this. */
enum class LineType(val key: String, val labelAr: String) {
    INTENTION("niyyah", "النية"),
    BENEFIT("faidah", "الفائدة"),
    DHIKR("dhikr", "الذكر وفائدته"),
    NAME("name", "الاسم والآية"),
    QUOTE("qawl", "قول"),
    MOMENT("moment", "لهذا الوقت"),
}

/** When a notification comes. The dashboard uses the same keys. */
enum class Moment(val key: String) { BEFORE("before"), AT("at"), AFTER("after"), MORNING("morning"), EVENING("evening") }

/** The short title above a line of type [LineType.MOMENT]. */
enum class MomentLabel(val key: String, val labelAr: String) {
    PREPARE("prepare", "قبل الصلاة"),
    PRAYING("praying", "وأنت تصلي"),
    AFTER("after", "بعد الصلاة"),
    SUNNAH("sunnah", "السنة الراتبة"),
    TODAY("today", "عمل اليوم"),
    TONIGHT("tonight", "هذه الليلة");

    companion object {
        fun of(key: String?): MomentLabel = entries.firstOrNull { it.key == key } ?: TODAY
    }
}

/** A line of a name that belongs to the prayer or to the day, with the moments it may appear at. [short] as in [Line.short]. */
data class NameAdvice(val text: String, val moments: Set<Moment>, val label: MomentLabel, val short: String = "")

/**
 * Who said a quote, where, and what it speaks of. [links] are the ids it may stand beside; [DHIKR] means any
 * line of dhikr. A quote without a link to the notification at hand is never shown.
 */
data class Quote(val by: String, val book: String, val page: String, val about: String, val links: Set<String>) {
    companion object {
        const val DHIKR = "dhikr"
    }
}

/**
 * The place of an item in the notifications. [no] is its fixed number, shown in the dashboard and in small
 * print in the reading window. For a name, [text] is the name with its meaning and [ayah] always goes with it.
 */
data class Line(
    val no: Int,
    val type: LineType,
    val text: String,
    val on: Boolean,
    val moments: Set<Moment>,
    /** Empty: it fits every prayer. */
    val prayers: Set<String>,
    val label: MomentLabel = MomentLabel.TODAY,
    val ayah: String = "",
    val prayerAdvice: NameAdvice? = null,
    val lifeAdvice: NameAdvice? = null,
    val quote: Quote? = null,
    /** Posts from the dashboard that the editor linked to this line (server ids). */
    val posts: List<String> = emptyList(),
    /** The shortened text of the versions before 1.2.1. It stays in the data for them and is shown nowhere here. */
    val short: String = "",
    /** The words in colour, by the field of the server («mark», «ayahMark»…); the bundled ones are in [WorshipLibrary.marks]. */
    val marks: Map<String, String> = emptyMap(),
) {
    /** The one check that keeps a line of one prayer away from another. [prayer] is null in the morning and evening. */
    fun fits(moment: Moment, prayer: String?): Boolean =
        on && moment in moments && (prayer == null || prayers.isEmpty() || prayer in prayers)
}

/** One item of the worship library: a full post, and its [line] when it has a place in the notifications. */
data class WorshipItem(
    val id: String,
    val category: String,
    val contentType: String,
    val title: String,
    val short: String,
    val fullPost: String,
    val action: String,
    val arabicText: String,
    val count: Int,
    val countNote: String,
    val related: List<String>,
    val sources: List<WorshipSource>,
    val line: Line? = null,
) {
    val isName: Boolean get() = category == "allah_names"
}

/** The five places of a notification, in the order the owner fixed. The dashboard may move them or close one. */
enum class SectionKind(val key: String) { INTENTION("niyyah"), BENEFIT("faidah"), NAME("name"), QUOTE("qawl"), MOMENT("moment") }

/** The order of the sections by "moment" or "moment:prayer"; a section that is not listed is closed. */
data class NoticeLayout(private val rules: Map<String, List<SectionKind>> = emptyMap()) {
    fun order(moment: Moment, prayer: String?): List<SectionKind> =
        rules["${moment.key}:$prayer"] ?: rules[moment.key] ?: rules["all"] ?: SectionKind.entries

    companion object {
        fun parse(json: JSONObject?): NoticeLayout {
            if (json == null) return NoticeLayout()
            return NoticeLayout(
                json.keys().asSequence().associateWith { key ->
                    json.getJSONArray(key).let { a -> List(a.length()) { a.getString(it) } }
                        .mapNotNull { k -> SectionKind.entries.firstOrNull { it.key == k } }.distinct()
                },
            )
        }
    }
}

/** What the dashboard published: changed or new items, lines switched on or off, and the order of the sections. */
data class LineUpdates(
    val items: Map<String, WorshipItem>,
    val off: Set<String>,
    val on: Set<String>,
    val layout: NoticeLayout,
) {
    companion object {
        /** GET /api/v1/lines. Anything unknown fails, so a bad payload can never replace a good copy. */
        fun parse(raw: String): LineUpdates {
            val json = JSONObject(raw)
            require(json.optInt("schemaVersion") == 1 && json.has("items") && json.has("off")) { "unknown lines payload" }
            return LineUpdates(
                items = WorshipLibrary.items(json.getJSONArray("items")),
                off = json.getJSONArray("off").strings().toSet(),
                on = json.optJSONArray("on").strings().toSet(),
                layout = NoticeLayout.parse(json.optJSONObject("layout")),
            )
        }
    }
}

data class WorshipLibrary(
    val items: Map<String, WorshipItem>, val layout: NoticeLayout = NoticeLayout(),
    /** worship/marks.json: the words of each text that stand in colour. */
    val marks: Map<String, Map<String, String>> = emptyMap(),
) {
    fun byCategory(category: String): List<WorshipItem> = items.values.filter { it.category == category }

    /** This bundled library with the dashboard's [updates] on top. Null: nothing was ever received. */
    fun mergedWith(updates: LineUpdates?): WorshipLibrary {
        if (updates == null) return this
        val merged = (items + updates.items).mapValues { (id, item) ->
            val line = item.line
            when {
                line == null -> item
                id in updates.off -> item.copy(line = line.copy(on = false))
                id in updates.on -> item.copy(line = line.copy(on = true))
                else -> item
            }
        }
        return WorshipLibrary(merged, updates.layout, marks)
    }

    companion object {
        val EMPTY = WorshipLibrary(emptyMap())

        /** The bundled asset (schemaVersion 1). */
        fun parse(raw: String, marks: Map<String, Map<String, String>> = emptyMap()): WorshipLibrary {
            val json = JSONObject(raw)
            require(json.optInt("schemaVersion") == 1 && json.has("items")) { "unknown worship payload" }
            return WorshipLibrary(items(json.getJSONArray("items")), marks = marks)
        }

        internal fun items(rows: JSONArray): Map<String, WorshipItem> = List(rows.length()) { item(rows.getJSONObject(it)) }.associateBy { it.id }

        private fun item(o: JSONObject): WorshipItem {
            val sources = o.optJSONArray("sources") ?: JSONArray()
            return WorshipItem(
                id = o.getString("id"), category = o.getString("category"), contentType = o.getString("contentType"),
                title = o.getString("title"), short = o.getString("notificationShort"), fullPost = o.getString("fullPost"),
                action = o.optString("practicalAction"), arabicText = o.optString("arabicText"),
                count = o.optInt("count"), countNote = o.optString("countNote"),
                related = o.optJSONArray("relatedItems").strings(),
                sources = List(sources.length()) {
                    sources.getJSONObject(it).let { s -> WorshipSource(s.optString("citation"), s.optString("grade").ifBlank { null }) }
                },
                line = o.optJSONObject("extra")?.optJSONObject("line")?.let(::line),
            )
        }

        /** Null for an item that is a post only. */
        private fun line(o: JSONObject): Line? {
            val type = LineType.entries.firstOrNull { it.key == o.optString("type") } ?: return null
            val name = o.optJSONObject("name")
            return Line(
                no = o.getInt("no"), type = type, text = o.getString("text").also { require(it.isNotBlank()) },
                on = o.optBoolean("on", true), moments = moments(o.optJSONArray("moments")),
                prayers = o.optJSONArray("prayers").strings().toSet(), label = MomentLabel.of(o.optString("label")),
                ayah = name?.optString("ayah").orEmpty(),
                prayerAdvice = advice(name, "prayer", "prayerMoments", MomentLabel.of(name?.optString("prayerLabel"))),
                lifeAdvice = advice(name, "life", "lifeMoments", MomentLabel.TODAY),
                quote = o.optJSONObject("quote")?.let {
                    Quote(it.optString("by"), it.optString("book"), it.optString("page"), it.optString("about"), it.optJSONArray("links").strings().toSet())
                },
                posts = o.optJSONArray("posts").strings(),
                short = o.optString("short").trim(),
                marks = listOf("mark", "ayahMark", "prayerMark", "lifeMark").mapNotNull { f -> o.optString(f).takeIf { it.isNotBlank() }?.let { f to it } }.toMap(),
            )
        }

        private fun advice(name: JSONObject?, text: String, moments: String, label: MomentLabel): NameAdvice? =
            name?.optString(text)?.takeIf { it.isNotBlank() }
                ?.let { NameAdvice(it, moments(name.optJSONArray(moments)), label, name.optString(text + "Short").trim()) }

        private fun moments(keys: JSONArray?): Set<Moment> =
            keys.strings().mapNotNull { k -> Moment.entries.firstOrNull { it.key == k } }.toSet()
    }
}

internal fun JSONArray?.strings(): List<String> = if (this == null) emptyList() else List(length()) { getString(it) }
