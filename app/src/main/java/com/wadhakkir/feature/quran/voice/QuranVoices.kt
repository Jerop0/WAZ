package com.wadhakkir.feature.quran.voice

import com.wadhakkir.feature.quran.domain.MadinahPageIndex
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

/** One recitation. [wordByWord]: its words have times (quran-align); the others have the time of each ayah inside one file for each surah. */
data class Reciter(val id: String, val name: String, val style: String, val audio: String, val wordByWord: Boolean) {
    /** The address of an ayah, or of the surah when the recitation has one file for it. */
    fun address(surah: Int, ayah: Int): String =
        if (wordByWord) audio.replace("SSSAAA", String.format(Locale.ROOT, "%03d%03d", surah, ayah)) else audio + String.format(Locale.ROOT, "%03d.mp3", surah)

    /** «مرتل · كلمة بكلمة». */
    val aboutAr: String get() = listOf(style, if (wordByWord) "كلمة بكلمة" else "آية بآية").filter { it.isNotBlank() }.joinToString(" · ")
}

/** Reads the lists of recitations. Pure. */
object Reciters {
    const val FIRST = "Husary_64kbps"

    /** The slow one that «ببطء، للتعلّم» plays, whoever the chosen reciter is. */
    const val TEACHER = "Husary_Muallim_128kbps"
    private const val HAFS = "حفص عن عاصم"
    private const val MORE = "mp3quran-"

    /** The list of the app, or of our server. */
    fun parse(json: String): List<Reciter> = JSONObject(json).getJSONArray("voices").rows().map { Reciter(it.getString("id"), it.getString("name"), it.getString("style"), it.getString("audio"), true) }

    /** «كل القراء» of mp3quran.net: only Hafs, and only those with the whole Quran. */
    fun parseAll(json: String): List<Reciter> = JSONArray(json).rows()
        .filter { it.optString("rewaya") == HAFS && it.optInt("soar_count") == MadinahPageIndex.SURA_COUNT && it.optString("folder_url").startsWith("https://") }
        .map { Reciter(MORE + it.getInt("id"), it.getString("name").trim(), "", it.getString("folder_url").trimEnd('/') + "/", false) }

    fun readId(reciter: Reciter): Int = reciter.id.removePrefix(MORE).toInt()

    private fun JSONArray.rows() = List(length()) { getJSONObject(it) }
}

/** Where the words of one ayah are in its file, in milliseconds: start, end, start, end. */
class AyahTimes(private val at: IntArray) {
    val words: Int get() = at.size / 2
    val end: Int get() = at.last()
    fun start(word: Int): Int = at[2 * word - 2]
    fun end(word: Int): Int = at[2 * word - 1]

    /** A few words were measured as no time at all, or too short to be heard: they are lit with the ayah and not offered alone. */
    fun canPlay(word: Int): Boolean = word in 1..words && end(word) - start(word) >= SHORTEST

    /** The word that is heard at [ms], or was heard last. Null before the first. */
    fun wordAt(ms: Long): Int? = (words downTo 1).firstOrNull { ms >= start(it) }

    /** Some files were replaced after they were measured. Then only the whole ayah is lit, and no word is played alone. */
    fun fits(durationMs: Long, wordCount: Int): Boolean = words == wordCount && end <= durationMs + SLACK

    private companion object {
        const val SLACK = 60
        const val SHORTEST = 60
    }
}

/** The times of one recitation: «surah:ayah» to its words. An ayah that is missing has none. */
class WordTimes(private val rows: Map<String, IntArray>) {
    val count: Int get() = rows.size
    fun of(surah: Int, ayah: Int): AyahTimes? = rows["$surah:$ayah"]?.takeIf { it.size >= 2 && it.size % 2 == 0 }?.let(::AyahTimes)

    /** About how long a surah is, for its size before it is saved. */
    fun lengthMs(surah: Int, ayat: Int): Long {
        val known = (1..ayat).mapNotNull { of(surah, it)?.end?.toLong() }
        return if (known.isEmpty()) 0 else known.sum() * ayat / known.size
    }

    companion object {
        fun parse(json: String): WordTimes {
            val o = JSONObject(json)
            val rows = HashMap<String, IntArray>(o.length() * 2)
            for (key in o.keys()) rows[key] = o.getJSONArray(key).let { a -> IntArray(a.length()) { a.getInt(it) } }
            return WordTimes(rows)
        }

        /** The ayat of one surah inside its one file: ayah to its start and end. Ayah 0 is what is said before the first. */
        fun parseSurah(json: String): Map<Int, LongRange> = JSONArray(json).let { a ->
            (0 until a.length()).map { a.getJSONObject(it) }.filter { it.optLong("end_time") > it.optLong("start_time") }
                .associate { it.getInt("ayah") to it.getLong("start_time")..it.getLong("end_time") }
        }
    }
}

/** Something that is played: an ayah, one [word] of it, or the basmala before a surah ([ayah] is 0). */
data class Heard(val surah: Int, val ayah: Int, val word: Int? = null) : Comparable<Heard> {
    override fun compareTo(other: Heard): Int = compareValuesBy(this, other, { it.surah }, { it.ayah })
    val isBasmala: Boolean get() = ayah == 0
}

/** «كرّر»: how often each ayah and the whole, and whether a silence as long as the ayah follows it. */
data class Repeat(val each: Int = 1, val whole: Int = 1, val pause: Boolean = false)

enum class StopAfter(val labelAr: String, val minutes: Int? = null) {
    END("النهاية"), AYAH("نهاية الآية"), PAGE("نهاية الصفحة"), SURAH("نهاية السورة"), QUARTER("١٥ دقيقة", 15), HALF("٣٠ دقيقة", 30), HOUR("٦٠ دقيقة", 60),
}

enum class Speed(val labelAr: String, val factor: Float) { SLOW("أبطأ ×٠٫٧٥", 0.75f), NORMAL("عادية", 1f), FAST("أسرع ×١٫٢٥", 1.25f) }

/** What is heard one after the other. Pure. */
object VoiceQueue {
    /** From one ayah to another, each [Repeat.each] times. The basmala is heard before a surah that begins in the middle or at the start. */
    fun of(from: Heard, to: Heard, counts: List<Int>, repeat: Repeat = Repeat()): List<Heard> = buildList {
        for (surah in from.surah..to.surah) {
            val first = if (surah == from.surah) from.ayah else 1
            val last = if (surah == to.surah) to.ayah else counts[surah - 1]
            if (first == 1 && surah != 1 && surah != 9) add(Heard(surah, 0))
            for (ayah in first..last) repeat(repeat.each.coerceAtLeast(1)) { add(Heard(surah, ayah)) }
        }
    }

    fun page(page: Int, index: MadinahPageIndex): Pair<Heard, Heard> {
        val from = index.firstAyahOf(page).let { Heard(it.first, it.second) }
        if (page >= index.pageCount) return from to Heard(MadinahPageIndex.SURA_COUNT, index.suraAyahCounts.last())
        val (s, a) = index.firstAyahOf(page + 1)
        return from to if (a > 1) Heard(s, a - 1) else Heard(s - 1, index.suraAyahCounts[s - 2])
    }

    /** The last place in the queue that is still heard when it stops after this ayah, page or surah. Null: nothing stops it. */
    fun lastBeforeStop(queue: List<Heard>, now: Int, stop: StopAfter, pageOf: (Heard) -> Int): Int? {
        val here = queue.getOrNull(now) ?: return null
        val same: (Heard) -> Boolean = when (stop) {
            StopAfter.AYAH -> { h -> h.surah == here.surah && (h.ayah == here.ayah || here.isBasmala && h.ayah == 1) }
            StopAfter.PAGE -> { h -> pageOf(h) == pageOf(here) }
            StopAfter.SURAH -> { h -> h.surah == here.surah }
            else -> return null
        }
        var last = now
        while (last + 1 < queue.size && same(queue[last + 1])) last++
        return last
    }
}
