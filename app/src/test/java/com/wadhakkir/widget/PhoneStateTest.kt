package com.wadhakkir.widget

import com.wadhakkir.feature.azkar.data.AzkarItem
import com.wadhakkir.feature.prayer.data.PrayerLocation
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.today.domain.DayTime
import com.wadhakkir.feature.widget.PhoneLines
import com.wadhakkir.feature.widget.PhoneState
import com.wadhakkir.feature.widget.WidgetHelp
import com.wadhakkir.notice.NoticeBuilderTest
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The widgets and the lock screen: what is next, when it is written again, and only whole texts of ours. */
class PhoneStateTest {
    private val zone = ZoneId.of("Africa/Cairo")
    private val cairo = PrayerLocation(cityAr = "القاهرة", countryAr = "مصر", lat = 30.0444, lon = 31.2357)
    private fun at(text: String) = LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun betweenFajrAndSunriseItCountsToSunriseAndNamesTheNextPrayer() {
        val (times, next, atMs) = PhoneState.next(cairo, at("2027-01-01T06:13:00"), zone)!!
        assertEquals(DayTime.SUNRISE, next.time)
        assertEquals(times.getValue(DayTime.SUNRISE), next.minuteOfDay)
        assertEquals(LocalDateTime.of(2027, 1, 1, next.minuteOfDay / 60, next.minuteOfDay % 60).atZone(zone).toInstant().toEpochMilli(), atMs)
        val s = state().copy(next = next, times = times, nowMinute = 373)
        assertEquals("الصلاة القادمة: الظهر", s.prayerAfterAr)
        assertTrue(s.nextAr!!.startsWith("الشروق "))
        assertNull("without a city nothing is invented", PhoneState.next(PrayerLocation(), at("2027-01-01T06:13:00"), zone))
    }

    @Test
    fun theMomentIsRightAcrossMidnightAndTheChangeOfTheClock() {
        // Egypt moves the clock an hour ahead at the first minute of Friday 30 April 2027.
        val night = at("2027-04-29T22:30:00")
        val (_, next, atMs) = PhoneState.next(cairo, night, zone)!!
        assertTrue(next.tomorrow && next.time == DayTime.FAJR)
        assertEquals("the counter and the written time agree", next.minutesLeft.toLong(), (atMs - night + 59_999) / 60_000)
        assertEquals(next.minuteOfDay, java.time.Instant.ofEpochMilli(atMs).atZone(zone).let { it.hour * 60 + it.minute })
    }

    @Test
    fun itIsWrittenAgainAfterFiveMinutesOrAtTheTimeItself() {
        val now = at("2027-01-01T12:02:10")
        assertEquals(at("2027-01-01T12:05:00"), PhoneState.nextRefresh(now, null))
        assertEquals(at("2027-01-01T12:03:01"), PhoneState.nextRefresh(now, at("2027-01-01T12:03:00")))
        assertEquals("a time that has passed holds nothing up", at("2027-01-01T12:05:00"), PhoneState.nextRefresh(now, at("2027-01-01T12:01:00")))
    }

    @Test
    fun aPrayerIsMarkedOnlyAfterItsTimeAndSunriseIsNotCounted() {
        val times = mapOf(DayTime.FAJR to 321, DayTime.SUNRISE to 412, DayTime.DHUHR to 721, DayTime.ASR to 887, DayTime.MAGHRIB to 1025, DayTime.ISHA to 1109)
        val s = state().copy(times = times, nowMinute = 721, done = setOf(PrayerName.FAJR, PrayerName.DHUHR))
        assertEquals(listOf(true, true, false, false, false), PrayerName.entries.map(s::canMark))
        assertEquals("٢ من ٥", s.countAr)
        assertFalse("without a city the app does not know the times", state().canMark(PrayerName.FAJR))
    }

    private fun state() = PhoneState(20_819, "٢٣ رجب ١٤٤٨ هـ", null, "سطر", "ذكر")

    private val adhkar by lazy {
        val items = ArrayList<AzkarItem>()
        fun walk(o: Any?) {
            when (o) {
                is JSONObject -> { if (o.has("ref") && o.has("text")) items += AzkarItem(o.getString("text"), 1, o.getInt("ref")); o.keys().forEach { walk(o.get(it)) } }
                is JSONArray -> for (i in 0 until o.length()) walk(o.get(i))
            }
        }
        val raw = listOf("src/main/assets/adhkar/hisn_full.json", "app/src/main/assets/adhkar/hisn_full.json").map(::File).first { it.isFile }.readText().trim()
        walk(if (raw.startsWith("[")) JSONArray(raw) else JSONObject(raw))
        PhoneLines.adhkar(items)
    }

    @Test
    fun everyDhikrIsWholeAndHasNoSignOfTheBook() {
        assertEquals("$adhkar", PhoneLines.GENERAL.size, adhkar.size)
        // The marks of one letter may stand in either order.
        fun same(t: String) = java.text.Normalizer.normalize(t, java.text.Normalizer.Form.NFC)
        assertEquals(same("سُبْحَانَ اللَّهِ وَبِحَمْدِهِ"), same(adhkar.first()))
        assertTrue(adhkar.none { t -> t.any { it in "()«»[]﴿﴾\n" } })
        // None that belongs to the morning, the evening or the bed.
        assertTrue(adhkar.none { listOf("أَصْبَح", "أَمْسَ", "أَمُوتُ").any { w -> same(w) in same(it) } })
    }

    @Test
    fun theChangingLineFitsInOneLineAndTakesTurns() {
        val lines = PhoneLines.lines(NoticeBuilderTest.bundledLibrary(), adhkar)
        assertTrue(lines.all { it.isNotBlank() && PhoneLines.letters(it) <= PhoneLines.ONE_LINE && "…" !in it })
        assertTrue("${lines.toSet().size}", lines.toSet().size > 100)
        lines.zipWithNext { a, b -> assertTrue(a != b) }
        val now = at("2027-01-01T12:02:10")
        assertEquals("the same for five minutes", PhoneLines.at(adhkar, now, 5), PhoneLines.at(adhkar, now + 60_000, 5))
        assertTrue("then another", PhoneLines.at(adhkar, now, 5) != PhoneLines.at(adhkar, now + 300_000, 5))
        assertTrue("a touch brings the next at once", PhoneLines.at(adhkar, now, 5) != PhoneLines.at(adhkar, now, 5, moved = 1))
        assertEquals("", PhoneLines.at(emptyList(), now, 5))
    }

    @Test
    fun theHelpHasThreeStepsOnEveryPhone() {
        for (phone in listOf("samsung", "Xiaomi", "Google", null)) assertEquals(3, WidgetHelp.steps(phone).size)
        assertTrue(WidgetHelp.needsPermission("Xiaomi") && !WidgetHelp.needsPermission("samsung"))
    }
}
