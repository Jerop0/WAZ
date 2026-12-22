package com.wadhakkir.prayer

import com.wadhakkir.feature.prayer.data.CalculationMethod
import com.wadhakkir.feature.prayer.data.Cities
import com.wadhakkir.feature.prayer.data.PrayerLocation
import com.wadhakkir.feature.prayer.domain.PrayerName
import java.io.File
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CitiesTest {
    private val all by lazy {
        Cities.parse(listOf("src/main/assets/prayer/cities.json", "app/src/main/assets/prayer/cities.json").map(::File).first { it.isFile }.readText())
    }

    @Test fun theListIsLargeUniqueAndValid() {
        assertTrue(all.size > 2000)
        assertEquals("list keys must be unique", all.size, all.map { it.displayAr }.toSet().size)
        assertTrue(all.all { it.lat in -90.0..90.0 && it.lon in -180.0..180.0 })
    }

    @Test fun searchIgnoresHamzaTaMarbutaAndTheArticleAndAcceptsEnglish() {
        assertEquals("الإسكندرية", Cities.search(all, "اسكندريه").first().nameAr)
        assertEquals("القاهرة", Cities.search(all, "قاهرة").first().nameAr)
        assertTrue(Cities.search(all, "tanta").any { it.nameAr == "طنطا" })
        assertTrue(Cities.search(all, "zzzz").isEmpty())
    }

    @Test fun aDeviceFixKeepsItsOwnPointAndTakesTheNearestName() {
        val cairo = Cities.fromFix(all, 30.05, 31.24)
        assertEquals("مصر", cairo.countryAr)
        assertEquals(30.05, cairo.lat, 0.0)
        assertEquals("موقعي التقريبي", Cities.fromFix(all, 0.0, -30.0).nameAr)
    }

    @Test fun theFirstCitySuggestsItsCountrysAuthority() {
        assertEquals(CalculationMethod.EGYPT, Cities.suggestedMethod("مصر"))
        assertEquals(CalculationMethod.MAKKAH, Cities.suggestedMethod("السعودية"))
        assertEquals(CalculationMethod.MWL, Cities.suggestedMethod(null))
    }

    @Test fun manualCorrectionStaysInsideTheDay() {
        val loc = PrayerLocation(corrections = mapOf(PrayerName.FAJR to 3, PrayerName.ISHA to 30))
        assertEquals(303, loc.corrected(PrayerName.FAJR, 300))
        assertEquals(1439, loc.corrected(PrayerName.ISHA, 1430))
        assertEquals(700, loc.corrected(PrayerName.DHUHR, 700))
        assertNull(loc.corrected(PrayerName.ASR, null))
    }

    @Test fun everyTimeOfADayCarriesItsCorrection() {
        val date = LocalDate.of(2026, 12, 23)
        val cairo = PrayerLocation(lat = 30.0444, lon = 31.2357, method = CalculationMethod.EGYPT.name)
        val plain = cairo.timesOn(date, 2.0)
        val moved = cairo.copy(corrections = mapOf(PrayerName.FAJR to -2, PrayerName.MAGHRIB to 3)).timesOn(date, 2.0)
        assertEquals(PrayerName.entries.toSet(), plain.keys)
        PrayerName.entries.forEach { p ->
            val expected = when (p) { PrayerName.FAJR -> -2; PrayerName.MAGHRIB -> 3; else -> 0 }
            assertEquals(p.name, expected, moved.getValue(p) - plain.getValue(p))
        }
        assertTrue(PrayerLocation().timesOn(date, 2.0).isEmpty())
    }
}
