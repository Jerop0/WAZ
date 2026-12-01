package com.wadhakkir.feature.prayer.data

import android.content.Context
import org.json.JSONArray

/** A selectable city with fixed coordinates (bundled; no GPS / no location permission). */
data class City(
    val nameAr: String,
    val countryAr: String,
    val lat: Double,
    val lon: Double,
) {
    val displayAr: String get() = "$nameAr، $countryAr"
}

/** Loads the bundled city list from assets and offers a simple Arabic substring search. */
class CityRepository(context: Context) {
    private val appContext = context.applicationContext

    @Volatile private var cache: List<City>? = null

    fun all(): List<City> {
        cache?.let { return it }
        val loaded = runCatching {
            val json = appContext.assets.open("prayer/cities.json").bufferedReader().use { it.readText() }
            val arr = JSONArray(json)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                City(o.getString("nameAr"), o.getString("countryAr"), o.getDouble("lat"), o.getDouble("lon"))
            }
        }.getOrDefault(emptyList())
        cache = loaded
        return loaded
    }

    fun search(query: String): List<City> {
        val q = query.trim()
        if (q.isEmpty()) return all()
        return all().filter { it.nameAr.contains(q) || it.countryAr.contains(q) }
    }
}
