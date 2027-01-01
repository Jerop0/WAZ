package com.wadhakkir.feature.quran.box

/** The point inside an address such as «https://earth.google.com/web/@23.77,38.78,106a…». Pure. */
object PlaceOnMap {
    private val POINT = Regex("(?:@|/web/)(-?\\d{1,2}(?:\\.\\d+)?),(-?\\d{1,3}(?:\\.\\d+)?)")

    fun of(text: String): Pair<Double, Double>? {
        val m = POINT.find(text) ?: return null
        val lat = m.groupValues[1].toDouble()
        val lng = m.groupValues[2].toDouble()
        return if (lat in -90.0..90.0 && lng in -180.0..180.0) lat to lng else null
    }
}
