package com.wadhakkir.feature.adhkar.domain

import org.json.JSONException
import org.json.JSONObject

/**
 * The counter: the dhikr that is counted now, how many make a round (0 for no rounds), and how often each dhikr was counted. The numbers stay
 * until the user puts one back to zero; neither a new day nor another dhikr does. Pure.
 */
data class Tasbih(val name: String = NAMES.first(), val target: Int = TARGETS.first(), val counts: Map<String, Int> = emptyMap()) {
    val count: Int get() = counts[name] ?: 0
    /** The place in the round: 33 of 33 is full, and the next one is 1. */
    val inRound: Int get() = if (target <= 0 || count == 0) 0 else (count - 1) % target + 1
    val round: Int get() = if (target <= 0 || count == 0) 1 else (count - 1) / target + 1
    val isRoundFull: Boolean get() = target > 0 && inRound == target

    fun counted(): Tasbih = with(count + 1)
    fun takenBack(): Tasbih = with(count - 1)
    fun cleared(): Tasbih = with(0)

    private fun with(next: Int): Tasbih = copy(counts = if (next <= 0) counts - name else counts + (name to next.coerceAtMost(MOST)))

    fun toJson(): String = JSONObject().put("name", name).put("target", target).put("counts", JSONObject(counts)).toString()

    companion object {
        val NAMES = listOf("سبحان الله", "الحمد لله", "الله أكبر", "لا إله إلا الله", "أستغفر الله", "لا حول ولا قوة إلا بالله", "اللهم صل وسلم على نبينا محمد")
        val TARGETS = listOf(33, 100, 500, 0)
        private const val MOST = 999_999

        /** What was kept; a text that cannot be read begins again. */
        fun parse(raw: String?): Tasbih {
            if (raw == null) return Tasbih()
            return try {
                val o = JSONObject(raw)
                val counts = o.optJSONObject("counts") ?: JSONObject()
                Tasbih(
                    o.optString("name").ifBlank { NAMES.first() }, o.optInt("target", TARGETS.first()).takeIf { it in TARGETS } ?: TARGETS.first(),
                    counts.keys().asSequence().associateWith { counts.optInt(it) }.filterValues { it > 0 },
                )
            } catch (_: JSONException) {
                Tasbih()
            }
        }

        /** The same dhikr, with or without its marks and hamza. */
        fun isSame(a: String, b: String): Boolean = bare(a) == bare(b)

        private fun bare(text: String): String = text.filter { it.isLetter() }.map { if (it in "أإآٱ") 'ا' else it }.joinToString("")

        /** What can be chosen: the known adhkar, then those of the user. A dhikr of both stands once, as the user wrote it; [now] is always there. */
        fun names(own: List<String>, now: String): List<String> {
            val known = NAMES.map { n -> own.firstOrNull { isSame(it, n) } ?: n }
            val all = (known + own).distinctBy(::bare)
            return if (all.any { it == now }) all else listOf(now) + all.filterNot { isSame(it, now) }
        }
    }
}
