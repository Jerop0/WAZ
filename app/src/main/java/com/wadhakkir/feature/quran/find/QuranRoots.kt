package com.wadhakkir.feature.quran.find

import android.content.Context
import java.util.zip.GZIPInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** A word of the Quran by its place; [word] counts from 1 in its ayah, as [com.wadhakkir.feature.quran.mushaf.MushafLayout.wordsOf] does. */
data class WordPlace(val surah: Int, val ayah: Int, val word: Int)

/** The roots of the words (Quranic Arabic Corpus v0.4). One word can have more than one root listed. */
class QuranRoots(private val places: Map<String, List<WordPlace>>, val source: String) {
    private val spelled: Map<String, List<String>> = places.keys.groupBy(::plain)
    private val ofWord: Map<WordPlace, String> by lazy {
        HashMap<WordPlace, String>(52_000).also { map -> places.forEach { (root, list) -> list.forEach { map.putIfAbsent(it, root) } } }
    }

    val count: Int get() = places.size
    fun all(): Map<String, List<WordPlace>> = places

    /** The root as the list writes it, whichever hamza was typed; null when there is none. */
    fun named(text: String): String? {
        val typed = text.filterNot { it == ' ' || it == '-' || it == '\u0640' }
        return if (typed in places) typed else spelled[plain(typed)]?.maxByOrNull { places[it]?.size ?: 0 }
    }

    fun placesOf(root: String): List<WordPlace> = places[root].orEmpty()
    fun rootOf(place: WordPlace): String? = ofWord[place]

    companion object {
        /** The ending is not «.gz»: the build tools would unpack that by themselves. */
        const val ASSET = "quran/roots.json.gzip"
        private val lock = Mutex()
        @Volatile private var ready: QuranRoots? = null

        private fun plain(root: String) = root.replace(Regex("[أإآؤئء]"), "ا").replace('ى', 'ي')

        fun parse(json: String): QuranRoots {
            val o = JSONObject(json)
            val rows = o.getJSONObject("roots")
            val map = HashMap<String, List<WordPlace>>(rows.length() * 2)
            rows.keys().forEach { root ->
                val list = rows.getJSONArray(root)
                map[root] = List(list.length()) { i -> list.getString(i).split(':').let { WordPlace(it[0].toInt(), it[1].toInt(), it[2].toInt()) } }
            }
            return QuranRoots(map, o.optString("source"))
        }

        suspend fun open(context: Context): QuranRoots = ready ?: lock.withLock {
            ready ?: withContext(Dispatchers.Default) {
                parse(GZIPInputStream(context.applicationContext.assets.open(ASSET)).bufferedReader().use { it.readText() })
            }.also { ready = it }
        }

        /** «وردت مادة (نظر) في ١٢٩ كلمة». */
        fun countAr(root: String, n: Int, digits: (Long) -> String): String =
            "وردت مادة ($root) في " + when (n) { 1 -> "كلمة واحدة"; 2 -> "كلمتين"; else -> digits(n.toLong()) + if (n % 100 in 3..10) " كلمات" else " كلمة" }
    }
}
