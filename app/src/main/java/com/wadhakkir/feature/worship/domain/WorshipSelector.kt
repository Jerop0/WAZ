package com.wadhakkir.feature.worship.domain

import com.wadhakkir.core.notifications.AlertText

/** One delivered use of a combo or an item, by local epoch day. Bounded by [WorshipSelector.HISTORY_LIMIT]. */
data class UseRecord(val id: String, val epochDay: Long)

/** What a post is about, for [WorshipSelector.companion]. */
enum class PostSubject { NAME, INTENTION, OTHER }

/** What a notification shows and what it opens. Sources never appear here, only in the full posts. */
data class RenderedWorship(
    val comboId: String,
    val title: String,
    val body: String,
    val expanded: String,
    val opens: List<String>,
) {
    /** In-app route with the full posts behind the text, main item first. */
    val route: String get() = if (opens.size == 1) "worship/item/${opens.single()}" else "worship/bundle/${opens.joinToString(",")}"
}

/**
 * Picks a coherent notification for an event. Pure and deterministic for the same inputs.
 *
 * Rules: only combos for the occasion (and prayer, when the combo names prayers); an editorial combo comes
 * first unless it, or one of its fixed items, was shown within [EDITORIAL_COOLDOWN_DAYS]; otherwise the
 * least recently used rotating combo, never the same one twice in a row. [prefer] keeps one name of Allah
 * through a prayer: the name in the reminder before it is the name shown when its time begins. Pool members rotate least-recently-used first, so nothing repeats until the eligible
 * pool is used up, and a member used within the pool's cooldown is skipped while others remain. A
 * linked slot takes the least recently used related item of the right kind (a name for name_* fields).
 * A text line whose slots are all empty is left out together with its label.
 * If no combo can fill its collapsed line, the result is null and the caller keeps its old behaviour.
 * The expanded text is cut at whole lines to what a notification can show ([AlertText]).
 */
object WorshipSelector {
    const val EDITORIAL_COOLDOWN_DAYS = 7
    /** Only the last use of each id is kept, so this is above the number of items and combos. */
    const val HISTORY_LIMIT = 1500

    fun select(
        library: WorshipLibrary,
        occasion: String,
        prayer: String?,
        epochDay: Long,
        history: List<UseRecord>,
        prayerLabel: String = "",
        minutesPhrase: String = "",
        prefer: String? = null,
    ): RenderedWorship? {
        val use = LastUse(history, epochDay)

        val candidates = library.combos.filter { c ->
            c.occasion == occasion && (c.prayers.isEmpty() || prayer == null || prayer in c.prayers)
        }
        if (candidates.isEmpty()) return null
        val editorial = candidates.filter { c ->
            c.editorial && use.rested(c.id, EDITORIAL_COOLDOWN_DAYS) &&
                c.slots.values.filterIsInstance<Slot.Fixed>().all { use.rested(it.id, EDITORIAL_COOLDOWN_DAYS) }
        }.sortedBy { it.id }
        val ids = candidates.mapTo(HashSet()) { it.id }
        val lastCombo = history.lastOrNull { it.id in ids }?.id
        val rotating = candidates.filter { !it.editorial }.let { list ->
            val others = list.filter { it.id != lastCombo }
            (others.ifEmpty { list }).sortedWith(
                compareBy<WorshipCombo>({ use.order(it.id) }, { -it.weight }, { stableHash(it.id, epochDay) }),
            )
        }
        for (combo in editorial + rotating + candidates.filter { it.editorial }.sortedBy { use.order(it.id) }) {
            render(combo, library, use, prayerLabel, minutesPhrase, prefer)?.let { return it }
        }
        return null
    }

    /**
     * The lines added under a post: an intention, then a name of Allah with a short ayah. [subject] is what
     * the post itself is about, so a post on a name is not followed by a second name. No scholar's quote is
     * added here: one belongs beside dhikr, and a post may be about anything.
     */
    fun companion(library: WorshipLibrary, epochDay: Long, history: List<UseRecord>, subject: PostSubject): RenderedWorship? {
        val lines = listOfNotNull(
            "النيّة: {intention}".takeIf { subject != PostSubject.INTENTION },
            "من أسماء الله: {name}".takeIf { subject != PostSubject.NAME },
            "آية للتدبر: {verse}".takeIf { subject != PostSubject.NAME },
        )
        val slots = linkedMapOf<String, Slot>(
            "intention" to Slot.FromPool("pool_daily_intentions", "short"),
            "name" to Slot.FromPool("pool_names", "name_line"),
            "verse" to Slot.Linked("name", viaSelf = true, field = "verse"),
        ).filterKeys { key -> lines.any { "{$key}" in it } }
        val combo = WorshipCombo("post_companion", "post", emptySet(), false, "", lines.first(), lines.joinToString("\n"), LinkedHashMap(slots), 1)
        return render(combo, library, LastUse(history, epochDay), "", "", null)
    }

    /** The history after showing [r], oldest first: the last use of the combo and of every opened item. */
    fun record(history: List<UseRecord>, r: RenderedWorship, epochDay: Long): List<UseRecord> {
        val shown = (listOf(r.comboId) + r.opens).distinct()
        return (history.filterNot { it.id in shown } + shown.map { UseRecord(it, epochDay) }).takeLast(HISTORY_LIMIT)
    }

    /** When each id was last shown; later entries of the history are more recent. */
    private class LastUse(history: List<UseRecord>, private val today: Long) {
        private val day = HashMap<String, Long>()
        private val index = HashMap<String, Int>()
        init { history.forEachIndexed { i, r -> day[r.id] = r.epochDay; index[r.id] = i } }
        fun order(id: String): Int = index[id] ?: -1
        fun rested(id: String, days: Int): Boolean = day[id]?.let { today - it >= days } ?: true
    }

    private fun render(
        combo: WorshipCombo,
        library: WorshipLibrary,
        use: LastUse,
        prayerLabel: String,
        minutesPhrase: String,
        prefer: String?,
    ): RenderedWorship? {
        val chosen = LinkedHashMap<String, WorshipItem>()
        val values = HashMap<String, String>()
        val taken = HashSet<String>()
        for ((name, slot) in resolutionOrder(combo.slots)) {
            val item: WorshipItem? = when (slot) {
                is Slot.Fixed -> library.items[slot.id]
                is Slot.FromPool -> library.pools[slot.pool]?.let { pool ->
                    val members = pool.members.mapNotNull(library.items::get).filter { it.id !in taken }
                    members.firstOrNull { it.id == prefer } ?: leastRecent(members, use, pool.cooldownDays, pool.id)
                }
                is Slot.Linked -> chosen[slot.slot]?.let { base ->
                    if (slot.viaSelf) base else {
                        val wantName = slot.field.startsWith("name_")
                        leastRecent(base.related.mapNotNull(library.items::get).filter { (!wantName || it.isName) && it.id !in taken },
                            use, 3, base.id)
                    }
                }
            }
            if (item == null) {
                values[name] = ""
                continue
            }
            chosen[name] = item
            taken += item.id
            values[name] = text(item, slot.field)
        }
        values["prayer"] = prayerLabel
        values["minutes_phrase"] = minutesPhrase
        val body = fill(combo.body, values)
        if (body.isBlank() || SLOT.containsMatchIn(combo.body) && SLOT.findAll(combo.body).any { values[it.groupValues[1]].isNullOrBlank() }) {
            return null // the collapsed line must be complete
        }
        // The main item first: slots in the order they appear in the text.
        val text = combo.body + "\n" + combo.expanded + "\n" + combo.title
        val opens = chosen.keys.sortedBy { name -> text.indexOf("{$name}").let { if (it < 0) Int.MAX_VALUE else it } }
            .map { chosen.getValue(it).id }.distinct()
        return RenderedWorship(
            comboId = combo.id,
            title = fill(combo.title, values),
            body = body,
            expanded = AlertText.fit(fill(combo.expanded, values).ifBlank { body }),
            opens = opens,
        )
    }

    /** Fixed and pool slots first, then linked slots once their base is resolved (JSON key order is not guaranteed). */
    private fun resolutionOrder(slots: Map<String, Slot>): List<Pair<String, Slot>> {
        val out = slots.filterValues { it !is Slot.Linked }.toList().toMutableList()
        var pending = slots.filterValues { it is Slot.Linked }.toList()
        while (pending.isNotEmpty()) {
            val ready = pending.filter { (_, s) -> out.any { it.first == (s as Slot.Linked).slot } }
            if (ready.isEmpty()) break // a link to a missing slot renders empty
            out += ready
            pending = pending - ready.toSet()
        }
        return out + pending
    }

    private fun text(item: WorshipItem, field: String): String = when (field) {
        "action" -> item.action
        "name_prayer" -> item.variations.getOrNull(1) ?: item.short
        "name_life" -> item.variations.getOrNull(2) ?: item.short
        "name_line" -> item.nameLine.ifBlank { "${item.title} — ${item.short}" }
        "verse" -> item.verse
        "quote_line" -> item.quoteLine
        else -> item.short
    }

    /** Never-used first, then oldest use; members inside the cooldown only when nothing else is left. */
    private fun leastRecent(items: List<WorshipItem>, use: LastUse, cooldown: Int, seed: String): WorshipItem? {
        val rested = items.filter { use.rested(it.id, cooldown) }
        return rested.ifEmpty { items }.minWithOrNull(compareBy<WorshipItem>({ use.order(it.id) }, { stableHash(it.id + seed, 0) }))
    }

    private val SLOT = Regex("\\{([a-z_]+)\\}")

    private fun fill(template: String, values: Map<String, String>): String =
        template.lines().mapNotNull { line ->
            val slots = SLOT.findAll(line).map { it.groupValues[1] }.toList()
            if (slots.isNotEmpty() && slots.all { values[it].isNullOrBlank() }) return@mapNotNull null
            line.replace(SLOT) { values[it.groupValues[1]].orEmpty() }.trim().ifEmpty { null }
        }.joinToString("\n")

    private fun stableHash(s: String, salt: Long): Int {
        var h = 1125899906842597L xor salt
        for (c in s) h = 31 * h + c.code
        return (h xor (h ushr 32)).toInt()
    }
}
