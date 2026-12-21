package com.wadhakkir.feature.worship.domain

/** One delivered use of a combo or an item, by local epoch day. Bounded by [WorshipSelector.HISTORY_LIMIT]. */
data class UseRecord(val id: String, val epochDay: Long)

/** What a notification shows and what it opens. Sources never appear here, only in the full posts. */
data class RenderedWorship(
    val comboId: String,
    val title: String,
    val body: String,
    val expanded: String,
    val opens: List<String>,
)

/**
 * Picks a coherent notification for an event. Pure and deterministic for the same inputs.
 *
 * Rules: only combos for the occasion (and prayer, when the combo names prayers); only usable items
 * (approved ones, unless [allowPreview] — debug preview only); an editorial combo comes first unless it
 * was shown within [EDITORIAL_COOLDOWN_DAYS]; otherwise rotating combos by weight, never the same one
 * twice in a row. Pool members rotate least-recently-used first, so nothing repeats until the eligible
 * pool is used up, and a member used within the pool's cooldown is skipped while others remain. A
 * linked slot takes the least recently used related item of the right kind (a name for name_* fields).
 * If no combo can fill its collapsed line, the result is null and the caller keeps its old behaviour.
 */
object WorshipSelector {
    const val EDITORIAL_COOLDOWN_DAYS = 7
    const val HISTORY_LIMIT = 300

    fun select(
        library: WorshipLibrary,
        occasion: String,
        prayer: String?,
        epochDay: Long,
        history: List<UseRecord>,
        prayerLabel: String = "",
        minutesPhrase: String = "",
        allowPreview: Boolean = false,
    ): RenderedWorship? {
        val lastUse = HashMap<String, Long>()
        history.forEach { lastUse[it.id] = maxOf(lastUse[it.id] ?: Long.MIN_VALUE, it.epochDay) }
        fun usable(id: String): WorshipItem? = library.items[id]?.takeIf { it.approved || allowPreview }

        val candidates = library.combos.filter { c ->
            c.occasion == occasion && (c.prayers.isEmpty() || prayer == null || prayer in c.prayers)
        }
        if (candidates.isEmpty()) return null
        val editorial = candidates.filter { it.editorial && (lastUse[it.id]?.let { epochDay - it >= EDITORIAL_COOLDOWN_DAYS } ?: true) }
            .sortedBy { it.id }
        val lastCombo = history.filter { h -> candidates.any { it.id == h.id } }.maxByOrNull { it.epochDay }?.id
        val rotating = candidates.filter { !it.editorial }.let { list ->
            val others = list.filter { it.id != lastCombo }
            (others.ifEmpty { list }).sortedWith(
                compareBy<WorshipCombo>({ lastUse[it.id] ?: Long.MIN_VALUE }, { -it.weight }, { stableHash(it.id, epochDay) }),
            )
        }
        for (combo in editorial + rotating + candidates.filter { it.editorial }.sortedBy { lastUse[it.id] ?: Long.MIN_VALUE }) {
            render(combo, library, ::usable, lastUse, epochDay, prayerLabel, minutesPhrase)?.let { return it }
        }
        return null
    }

    /** The history after showing [r]: the combo and every opened item, oldest dropped beyond the limit. */
    fun record(history: List<UseRecord>, r: RenderedWorship, epochDay: Long): List<UseRecord> =
        (history + UseRecord(r.comboId, epochDay) + r.opens.map { UseRecord(it, epochDay) }).takeLast(HISTORY_LIMIT)

    private fun render(
        combo: WorshipCombo,
        library: WorshipLibrary,
        usable: (String) -> WorshipItem?,
        lastUse: Map<String, Long>,
        epochDay: Long,
        prayerLabel: String,
        minutesPhrase: String,
    ): RenderedWorship? {
        val chosen = LinkedHashMap<String, WorshipItem>()
        val values = HashMap<String, String>()
        val taken = HashSet<String>()
        for ((name, slot) in resolutionOrder(combo.slots)) {
            val item: WorshipItem? = when (slot) {
                is Slot.Fixed -> usable(slot.id)
                is Slot.FromPool -> library.pools[slot.pool]?.let { pool ->
                    leastRecent(pool.members.mapNotNull(usable).filter { it.id !in taken }, lastUse, epochDay, pool.cooldownDays, pool.id)
                }
                is Slot.Linked -> chosen[slot.slot]?.let { base ->
                    if (slot.viaSelf) base else {
                        val wantName = slot.field.startsWith("name_")
                        leastRecent(base.related.mapNotNull(usable).filter { (!wantName || it.isName) && it.id !in taken },
                            lastUse, epochDay, 3, base.id)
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
            expanded = fill(combo.expanded, values).ifBlank { body },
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
        else -> item.short
    }

    /** Never-used first, then oldest use; members inside the cooldown only when nothing else is left. */
    private fun leastRecent(items: List<WorshipItem>, lastUse: Map<String, Long>, epochDay: Long, cooldown: Int, seed: String): WorshipItem? {
        if (items.isEmpty()) return null
        val rested = items.filter { lastUse[it.id]?.let { d -> epochDay - d >= cooldown } ?: true }
        return (rested.ifEmpty { items }).minWithOrNull(
            compareBy<WorshipItem>({ lastUse[it.id] ?: Long.MIN_VALUE }, { stableHash(it.id + seed, 0) }),
        )
    }

    private val SLOT = Regex("\\{([a-z_]+)\\}")

    private fun fill(template: String, values: Map<String, String>): String =
        template.replace(SLOT) { values[it.groupValues[1]].orEmpty() }
            .lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n")

    private fun stableHash(s: String, salt: Long): Int {
        var h = 1125899906842597L xor salt
        for (c in s) h = 31 * h + c.code
        return (h xor (h ushr 32)).toInt()
    }
}
