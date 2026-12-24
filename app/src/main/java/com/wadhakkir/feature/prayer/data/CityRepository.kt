package com.wadhakkir.feature.prayer.data

import android.content.Context
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import org.json.JSONArray

/** A selectable city with fixed coordinates (bundled; works without a location permission). */
data class City(
    val nameAr: String,
    val countryAr: String,
    val lat: Double,
    val lon: Double,
    val nameEn: String = "",
) {
    val displayAr: String get() = "$nameAr، $countryAr"

    /** Arabic name, country and English name as the search compares them: prepared once, not on every letter typed. */
    internal val searchKeys: List<String> = listOf(nameAr, countryAr, nameEn).map(Cities::fold)
}

/** Pure lookups over the bundled city list. */
object Cities {
    private const val EARTH_KM = 6371.0
    /** A device fix farther than this from every listed city keeps a neutral label. */
    const val NEAR_KM = 40.0
    private const val SAME_COUNTRY_KM = 300.0
    /** Stands for the country of a position that is far from every listed city. */
    const val DEVICE_COUNTRY = "حسب موقع الجهاز"
    private val HANAFI_ASR = setOf("باكستان", "الهند", "بنغلاديش", "أفغانستان")

    fun parse(json: String): List<City> {
        val arr = JSONArray(json)
        return List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            City(o.getString("nameAr"), o.getString("countryAr"), o.getDouble("lat"), o.getDouble("lon"), o.optString("nameEn"))
        }
    }

    private val marks = Regex("[\\u064B-\\u0652\\u0640]")

    fun fold(s: String): String = s.trim().lowercase().replace(marks, "")
        .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ة', 'ه').replace('ى', 'ي')

    /** Cities whose Arabic or English name or country contains [query]; names that start with it come first. */
    fun search(all: List<City>, query: String): List<City> {
        val q = fold(query)
        if (q.isEmpty()) return all
        fun starts(key: String) = key.startsWith(q) || key.removePrefix("ال").startsWith(q)
        return all.filter { city -> city.searchKeys.any { q in it } }
            .sortedByDescending { city -> starts(city.searchKeys.first()) || starts(city.searchKeys.last()) }
    }

    fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1) / 2
        val dLon = Math.toRadians(lon2 - lon1) / 2
        val h = sin(dLat) * sin(dLat) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon) * sin(dLon)
        return 2 * EARTH_KM * asin(sqrt(h))
    }

    /** The device's own approximate coordinates, named after the closest listed city. */
    fun fromFix(all: List<City>, lat: Double, lon: Double): City {
        val near = all.minByOrNull { distanceKm(lat, lon, it.lat, it.lon) }
            ?.takeIf { distanceKm(lat, lon, it.lat, it.lon) <= NEAR_KM }
        return City(near?.nameAr ?: "موقعي التقريبي", near?.countryAr ?: DEVICE_COUNTRY, lat, lon)
    }

    /** The calculation method for [city]. A device fix far from every listed city uses the nearest country. */
    fun methodFor(all: List<City>, city: City): CalculationMethod {
        if (all.any { it.countryAr == city.countryAr }) return suggestedMethod(city.countryAr)
        val near = all.minByOrNull { distanceKm(city.lat, city.lon, it.lat, it.lon) }
            ?.takeIf { distanceKm(city.lat, city.lon, it.lat, it.lon) <= SAME_COUNTRY_KM }
        return suggestedMethod(near?.countryAr)
    }

    /**
     * The calculation authority commonly followed in the city's country (the regions follow praytimes.org).
     * The Egyptian authority is the app's default: it is used wherever the country is not known. A known
     * country without an entry follows the Muslim World League.
     */
    fun suggestedMethod(countryAr: String?): CalculationMethod = when (countryAr) {
        null, DEVICE_COUNTRY, "مصر", "السودان", "ليبيا", "سوريا", "لبنان" -> CalculationMethod.EGYPT
        "السعودية", "اليمن", "البحرين", "قطر", "الكويت", "الإمارات", "عُمان" -> CalculationMethod.MAKKAH
        "باكستان", "الهند", "بنغلاديش", "أفغانستان" -> CalculationMethod.KARACHI
        "الولايات المتحدة", "كندا" -> CalculationMethod.ISNA
        else -> CalculationMethod.MWL
    }

    /** Countries whose printed timetables use the later (Hanafi) Asr. */
    fun usesHanafiAsr(countryAr: String?): Boolean = countryAr in HANAFI_ASR
}

/** Loads the bundled city list from assets once. */
class CityRepository(context: Context) {
    private val appContext = context.applicationContext

    @Volatile private var cache: List<City>? = null

    fun all(): List<City> = cache ?: runCatching {
        Cities.parse(appContext.assets.open("prayer/cities.json").bufferedReader().use { it.readText() })
    }.getOrDefault(emptyList()).also { cache = it }
}
