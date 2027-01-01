package com.wadhakkir.feature.prayer.data

import android.content.Context
import org.json.JSONArray

/** One prayer-rulings lesson: an ordered list with its school + source attribution. */
data class PrayerLesson(
    val id: String,
    val title: String,
    val school: String,
    val source: String,
    val note: String,
    val items: List<String>,
)

/** One proof of a point: an ayah, named only by its place because its text is ours, or a hadith with its book and number. */
sealed interface PrayerProof {
    data class OfQuran(val surah: Int, val ayah: Int, val name: String) : PrayerProof
    data class OfHadith(val book: String, val number: Int, val text: String) : PrayerProof

    companion object {
        /** By the lesson and the words of the point. A point with an empty list waits for a person who knows. */
        fun parse(json: String): Map<Pair<String, String>, List<PrayerProof>> = JSONArray(json).let { all ->
            (0 until all.length()).map { all.getJSONObject(it) }.associate { o ->
                val list = o.getJSONArray("evidence")
                (o.getString("lesson") to o.getString("item")) to List(list.length()) { i ->
                    list.getJSONObject(i).let { e -> if (e.has("surah")) OfQuran(e.getInt("surah"), e.getInt("ayah"), e.getString("name")) else OfHadith(e.getString("book"), e.getInt("number"), e.getString("text")) }
                }
            }
        }
    }
}

/**
 * Loads the bundled prayer-rulings lessons (`assets/prayer_learning/lessons.json`). Fully
 * offline — no API, no network. The four categories are kept separate and ordered, each
 * labelled with its school (الحنبلي) and a note that schools differ.
 */
class PrayerLearningRepository(context: Context) {
    private val appContext = context.applicationContext
    @Volatile private var cache: List<PrayerLesson>? = null

    fun lessons(): List<PrayerLesson> {
        cache?.let { return it }
        val loaded = runCatching {
            val json = appContext.assets.open("prayer_learning/lessons.json").bufferedReader().use { it.readText() }
            val arr = JSONArray(json)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val itemsArr = o.getJSONArray("items")
                PrayerLesson(
                    id = o.getString("id"),
                    title = o.getString("title"),
                    school = o.optString("school"),
                    source = o.optString("source"),
                    note = o.optString("note"),
                    items = (0 until itemsArr.length()).map { j -> itemsArr.getString(j) },
                )
            }
        }.getOrDefault(emptyList())
        cache = loaded
        return loaded
    }

    /** The proofs of every point, chosen for the app and compared with their books; no scholar has read the choice yet. */
    val proofs: Map<Pair<String, String>, List<PrayerProof>> by lazy {
        runCatching { PrayerProof.parse(appContext.assets.open("prayer_learning/evidence.json").bufferedReader().use { it.readText() }) }.getOrDefault(emptyMap())
    }

    fun lesson(id: String): PrayerLesson? = lessons().firstOrNull { it.id == id }
}
