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
 * dhikr, a scholar's words on dhikr, Duha/night/Witr post... [nameLine], [verse] and [quoteLine] are the
 * ready notification parts: the name with its meaning, a short ayah for it, and the attributed quote.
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
    val nameLine: String = "",
    val verse: String = "",
    val quoteLine: String = "",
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
) {
    fun byCategory(category: String): List<WorshipItem> = items.values.filter { it.category == category }

    /**
     * This bundled library with [server] on top: a published item, pool or combination replaces the bundled
     * one with the same id, and new ones are added. A server item saved before the short ayah and quote
     * fields existed keeps the bundled ones.
     */
    fun mergedWith(server: WorshipLibrary?): WorshipLibrary {
        if (server == null) return this
        val updated = server.items.mapValues { (id, item) ->
            val own = items[id] ?: return@mapValues item
            item.copy(
                nameLine = item.nameLine.ifBlank { own.nameLine },
                verse = item.verse.ifBlank { own.verse },
                quoteLine = item.quoteLine.ifBlank { own.quoteLine },
            )
        }
        val serverCombos = server.combos.associateBy { it.id }
        return WorshipLibrary(
            items = items + updated,
            pools = pools + server.pools.mapValues { (id, pool) ->
                // The server lists published members only; the bundled ones stay in rotation beside them.
                pool.copy(members = (pool.members + pools[id]?.members.orEmpty()).distinct())
            },
            combos = combos.filterNot { it.id in serverCombos } + server.combos,
        )
    }

    companion object {
        val EMPTY = WorshipLibrary(emptyMap(), emptyMap(), emptyList())

        /**
         * Parses the catalog shape shared by the bundled asset and GET /api/v1/catalog/worship
         * (camelCase, schemaVersion 1). Anything else fails: a corrupt or unknown payload can never
         * replace a good cache.
         */
        fun parse(raw: String): WorshipLibrary {
            val json = JSONObject(raw)
            require(json.optInt("schemaVersion") == 1 && json.has("items")) { "unknown worship payload" }
            return parseCatalog(json)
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
                    variations = extra.optJSONArray("variations").strings(),
                    nameLine = extra.optString("name_line"), verse = extra.optString("verse"), quoteLine = extra.optString("quote_line"),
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
            return WorshipLibrary(items, pools, combos)
        }
    }
}
