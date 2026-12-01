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

    fun lesson(id: String): PrayerLesson? = lessons().firstOrNull { it.id == id }
}
