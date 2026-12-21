package com.wadhakkir.feature.worship.domain

import org.json.JSONArray
import org.json.JSONObject

/** One source line shown in the full post only (never in a notification). */
data class WorshipSource(
    val citation: String,
    val text: String,
    val grade: String?,
    val url: String?,
)

/**
 * One item of the Phase 1 worship library (content/ar): a prayer meaning, intention, name of Allah,
 * dhikr, Duha/night/Witr post... [approved] is true only for items served by the reviewed catalog;
 * preview items (debug builds) are never approved.
 */
data class WorshipItem(
    val id: String,
    val category: String,
    val contentType: String,
    val title: String,
    val notificationTitle: String,
    val short: String,
    val expanded: String,
    val fullPost: String,
    val action: String,
    val arabicText: String,
    val count: Int,
    val countNote: String,
    val events: Set<String>,
    val prayers: Set<String>,
    val related: List<String>,
    val sources: List<WorshipSource>,
    val variations: List<String>,
    val approved: Boolean,
) {
    val isName: Boolean get() = category == "allah_names"
}

/** A combo slot: a fixed item, a rotating pool member, or an item linked to an earlier slot. */
sealed class Slot {
    abstract val field: String
    data class Fixed(val id: String, override val field: String) : Slot()
    data class FromPool(val pool: String, override val field: String) : Slot()
    data class Linked(val slot: String, val viaSelf: Boolean, override val field: String) : Slot()
}

data class WorshipPool(val id: String, val members: List<String>, val cooldownDays: Int)

data class WorshipCombo(
    val id: String,
    val occasion: String,
    val prayers: Set<String>,
    val editorial: Boolean,
    val title: String,
    val body: String,
    val expanded: String,
    val slots: LinkedHashMap<String, Slot>,
    val weight: Int,
)

data class WorshipLibrary(
    val items: Map<String, WorshipItem>,
    val pools: Map<String, WorshipPool>,
    val combos: List<WorshipCombo>,
    /** True for the bundled, unreviewed preview package (debug builds only). */
    val preview: Boolean,
) {
    fun byCategory(category: String): List<WorshipItem> = items.values.filter { it.category == category }

    companion object {
        val EMPTY = WorshipLibrary(emptyMap(), emptyMap(), emptyList(), preview = false)

        /**
         * Parses either the reviewed public catalog (GET /api/v1/catalog/worship, camelCase, schemaVersion 1)
         * or the preview package content/ar/import_package.json (snake_case, schema wadhakkir.worship_content).
         * Anything else fails: a corrupt or unknown payload can never replace a good cache.
         */
        fun parse(raw: String): WorshipLibrary {
            val json = JSONObject(raw)
            return when {
                json.optString("schema") == "wadhakkir.worship_content" && json.optInt("schema_version") == 1 -> parsePackage(json)
                json.optInt("schemaVersion") == 1 && json.has("items") -> parseCatalog(json)
                else -> throw IllegalArgumentException("unknown worship payload")
            }
        }

        private fun JSONArray.objects() = List(length()) { getJSONObject(it) }
        private fun JSONArray?.strings() = if (this == null) emptyList() else List(length()) { getString(it) }

        private fun sources(arr: JSONArray?): List<WorshipSource> = arr?.objects()?.map {
            WorshipSource(
                citation = it.optString("citation"),
                text = it.optString("text", it.optString("summary")),
                grade = it.optString("grade").ifBlank { null },
                url = it.optString("url").ifBlank { null },
            )
        } ?: emptyList()

        private fun slots(obj: JSONObject): LinkedHashMap<String, Slot> {
            val out = LinkedHashMap<String, Slot>()
            for (name in obj.keys()) {
                val s = obj.getJSONObject(name)
                val field = s.getString("field")
                out[name] = when {
                    s.has("fixed") -> Slot.Fixed(s.getString("fixed"), field)
                    s.has("pool") -> Slot.FromPool(s.getString("pool"), field)
                    else -> Slot.Linked(s.getString("linked"), s.optString("via") == "self", field)
                }
            }
            return out
        }

        private fun parseCatalog(json: JSONObject): WorshipLibrary {
            val items = json.getJSONArray("items").objects().map { o ->
                val extra = o.optJSONObject("extra") ?: JSONObject()
                WorshipItem(
                    id = o.getString("id"), category = o.getString("category"), contentType = o.getString("contentType"),
                    title = o.getString("title"), notificationTitle = o.optString("notificationTitle"),
                    short = o.getString("notificationShort").also { require(it.isNotBlank()) },
                    expanded = o.optString("notificationExpanded"), fullPost = o.getString("fullPost"),
                    action = o.optString("practicalAction"), arabicText = o.optString("arabicText"),
                    count = o.optInt("count"), countNote = o.optString("countNote"),
                    events = o.optJSONArray("events").strings().toSet(), prayers = o.optJSONArray("prayers").strings().toSet(),
                    related = o.optJSONArray("relatedItems").strings(), sources = sources(o.optJSONArray("sources")),
                    variations = extra.optJSONArray("variations").strings(), approved = true,
                )
            }.associateBy { it.id }
            val pools = json.getJSONArray("pools").objects().map {
                WorshipPool(it.getString("id"), it.getJSONArray("members").strings(), it.optInt("cooldownDays", 3))
            }.associateBy { it.id }
            val combos = json.getJSONArray("combos").objects().map {
                WorshipCombo(
                    id = it.getString("id"), occasion = it.getString("occasion"), prayers = it.optJSONArray("prayers").strings().toSet(),
                    editorial = it.optString("mode") == "editorial", title = it.getString("title"), body = it.getString("body"),
                    expanded = it.optString("expanded"), slots = slots(it.getJSONObject("slots")), weight = it.optInt("weight", 1),
                )
            }
            return WorshipLibrary(items, pools, combos, preview = false)
        }

        private fun parsePackage(json: JSONObject): WorshipLibrary {
            val items = json.getJSONArray("records").objects().map { o ->
                WorshipItem(
                    id = o.getString("id"), category = o.getString("category"), contentType = o.getString("content_type"),
                    title = o.getString("title"), notificationTitle = o.optString("notification_title"),
                    short = o.getString("notification_short"), expanded = o.optString("notification_expanded"),
                    fullPost = o.getString("full_post"), action = o.optString("practical_action"),
                    arabicText = o.optString("arabic_text"), count = o.optInt("count"), countNote = o.optString("count_note"),
                    events = o.optJSONArray("eligible_notification_events").strings().toSet(),
                    prayers = o.optJSONArray("prayers").strings().toSet(),
                    related = o.optJSONArray("related_intentions").strings() + o.optJSONArray("related_allah_names").strings() +
                        o.optJSONArray("related_posts").strings(),
                    sources = sources(o.optJSONArray("sources")), variations = o.optJSONArray("variations").strings(),
                    approved = false,
                )
            }.associateBy { it.id }
            val pools = json.getJSONArray("pools").objects().map {
                WorshipPool(it.getString("id"), it.getJSONArray("members").strings(), it.optInt("cooldown_days", 3))
            }.associateBy { it.id }
            val combos = json.getJSONArray("templates").objects().map {
                WorshipCombo(
                    id = it.getString("id"), occasion = it.getString("occasion"), prayers = it.optJSONArray("prayers").strings().toSet(),
                    editorial = it.optString("kind") == "editorial", title = it.getString("title"), body = it.getString("body"),
                    expanded = it.optString("expanded"), slots = slots(it.getJSONObject("slots")), weight = it.optInt("weight", 1),
                )
            }
            return WorshipLibrary(items, pools, combos, preview = true)
        }
    }
}
