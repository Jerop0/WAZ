package com.wadhakkir.prayer

import com.wadhakkir.feature.prayer.data.CalculationMethod
import com.wadhakkir.feature.prayer.data.Cities
import com.wadhakkir.feature.prayer.data.DeviceLocation
import com.wadhakkir.feature.prayer.data.KnownFix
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

    /** The large cities written by hand had no English name: "Cairo" found only New Cairo. */
    @Test fun everyCityIsFoundByItsEnglishName() {
        assertTrue(all.filter { it.nameEn.isBlank() }.map { it.nameAr }.toString(), all.none { it.nameEn.isBlank() })
        for ((en, ar) in mapOf("cairo" to "القاهرة", "Mecca" to "مكة المكرمة", "Riyadh" to "الرياض", "dubai" to "دبي", "london" to "لندن")) {
            assertTrue(en, Cities.search(all, en).take(3).any { it.nameAr == ar })
        }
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
        assertEquals("the app's default", CalculationMethod.EGYPT, Cities.suggestedMethod(null))
        assertEquals(CalculationMethod.MWL, Cities.suggestedMethod("المغرب"))
        assertTrue(Cities.usesHanafiAsr("باكستان") && !Cities.usesHanafiAsr("مصر") && !Cities.usesHanafiAsr(null))
    }

    @Test fun aFixFarFromEveryCityStillTakesItsCountrysMethod() {
        val farm = Cities.fromFix(all, 25.4, 28.9) // the desert west of the Nile, over 40 km from a listed city
        assertEquals("موقعي التقريبي", farm.nameAr)
        assertEquals(CalculationMethod.EGYPT, Cities.methodFor(all, farm))
        assertEquals(CalculationMethod.MAKKAH, Cities.methodFor(all, all.first { it.nameAr == "مكة المكرمة" }))
        assertEquals(CalculationMethod.EGYPT, Cities.methodFor(all, Cities.fromFix(all, 0.0, -30.0)))
    }

    @Test fun theNewestUsableFixWinsAndAnOldOneIsNeverUsed() {
        val hour = 60 * 60_000L
        val old = KnownFix(1.0, 1.0, 30 * hour, 5f)
        val morning = KnownFix(2.0, 2.0, 5 * hour, 5f)
        val now = KnownFix(3.0, 3.0, 20_000L, 2_000f)
        val nowPrecise = KnownFix(4.0, 4.0, 40_000L, 30f)
        assertEquals(nowPrecise, DeviceLocation.best(listOf(old, morning, now, nowPrecise), DeviceLocation.FRESH_MS))
        assertNull(DeviceLocation.best(listOf(old, morning), DeviceLocation.FRESH_MS))
        assertEquals(morning, DeviceLocation.best(listOf(old, morning), DeviceLocation.USABLE_MS))
        assertNull(DeviceLocation.best(listOf(old, KnownFix(0.0, 0.0, -hour, 1f)), DeviceLocation.USABLE_MS))
    }

    /** Printed in the newspapers from the Egyptian General Survey Authority: Cairo, 18 December 2025. */
    @Test fun cairoFollowsTheEgyptianAuthorityToTheMinute() {
        val official = mapOf(
            PrayerName.FAJR to 5 * 60 + 12, PrayerName.DHUHR to 11 * 60 + 52, PrayerName.ASR to 14 * 60 + 39,
            PrayerName.MAGHRIB to 16 * 60 + 58, PrayerName.ISHA to 18 * 60 + 21,
        )
        val times = PrayerLocation(cityAr = "القاهرة", countryAr = "مصر", lat = 30.0444, lon = 31.2357).timesOn(LocalDate.of(2025, 12, 18), 2.0)
        official.forEach { (prayer, minute) -> assertTrue("$prayer ${times[prayer]} for $minute", times.getValue(prayer) - minute in 0..1) }
        assertTrue(PrayerLocation().timesOn(LocalDate.of(2025, 12, 18), 2.0).isEmpty())
    }

    @Test fun aPositionWithAnErrorOfTensOfKilometresIsNoAnswer() {
        val tower = KnownFix(29.0, 29.75, 1_000L, 90_000f)
        val street = KnownFix(30.05, 31.24, 50_000L, 2_000f)
        assertEquals(street, DeviceLocation.best(listOf(tower, street), DeviceLocation.FRESH_MS))
        assertNull(DeviceLocation.best(listOf(tower), DeviceLocation.USABLE_MS))
    }
}
