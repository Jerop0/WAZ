package com.wadhakkir.widget

import com.wadhakkir.feature.azkar.data.AzkarItem
import com.wadhakkir.feature.prayer.data.PrayerLocation
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.today.domain.DayTime
import com.wadhakkir.feature.widget.Laid
import com.wadhakkir.feature.widget.LineGroup
import com.wadhakkir.feature.widget.NextTexts
import com.wadhakkir.feature.widget.PhoneLine
import com.wadhakkir.feature.widget.PhoneLines
import com.wadhakkir.feature.widget.PhoneScreen
import com.wadhakkir.feature.widget.PhoneState
import com.wadhakkir.feature.widget.PhoneTurns
import com.wadhakkir.feature.widget.Ruler
import com.wadhakkir.feature.widget.WidgetFit
import com.wadhakkir.feature.widget.WidgetHelp
import com.wadhakkir.notice.NoticeBuilderTest
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.ceil
import kotlin.random.Random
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
        assertTrue(state().copy(next = next, times = times, nowMinute = 373).nextAr!!.startsWith("الشروق "))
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

    private fun state() = PhoneState(20_819, "٢٣ رجب ١٤٤٨ هـ", null)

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
        val texts = adhkar.map { it.forms.single() }
        assertEquals(same("سُبْحَانَ اللَّهِ وَبِحَمْدِهِ"), same(texts.first()))
        assertTrue(texts.none { t -> t.any { it in "()«»[]﴿﴾\n" } })
        // None that belongs to the morning, the evening or the bed.
        assertTrue(texts.none { listOf("أَصْبَح", "أَمْسَ", "أَمُوتُ").any { w -> same(w) in same(it) } })
    }

    private val noon by lazy { PhoneLines.of(NoticeBuilderTest.bundledLibrary(), adhkar, 12 * 60) }

    @Test
    fun aNameNeverStandsAloneAndEveryTextIsWhole() {
        val names = noon.filter { it.group == LineGroup.NAME }
        assertTrue("${names.size}", names.size >= 90)
        for (n in names) {
            assertEquals("من أسماء الله: ${n.forms.last().substringAfter(": ")}", n.forms.last())
            assertTrue("${n.forms}", n.forms.size >= 2 && n.forms.dropLast(1).all { it.substringAfter(": ").length > 5 })
        }
        assertEquals("المصور: يعطي كل مخلوق صورته وهيئته التي شاءها له", names.single { it.forms.last().endsWith(" المصور") }.forms.first().substringBefore("،"))
        assertTrue(noon.flatMap { it.forms }.all { it.isNotBlank() && "…" !in it && "\n" !in it })
        assertEquals(noon.size, noon.map { it.id }.toSet().size)
    }

    @Test
    fun whatBelongsToTheNightIsNotShownAtNoon() {
        val night = PhoneLines.of(NoticeBuilderTest.bundledLibrary(), adhkar, 22 * 60)
        fun has(lines: List<PhoneLine>, words: String) = lines.any { words in it.forms.first() }
        assertTrue(has(night, "نم بنية") && !has(noon, "نم بنية"))
        assertTrue(has(noon, "بركعتي الضحى") && !has(night, "بركعتي الضحى"))
    }

    @Test
    fun noSentenceComesBackBeforeTheOthersOfItsGroupAndTwoScreensNeverAgree() {
        // The lock screen has one row, the others more.
        val fits = mapOf<PhoneScreen, (String) -> Boolean>(PhoneScreen.WIDGET to { PhoneLines.letters(it) <= 90 }, PhoneScreen.LOCK to { PhoneLines.letters(it) <= 41 }, PhoneScreen.DHIKR to { true })
        var turns = PhoneTurns()
        val random = Random(7)
        val seen = HashMap<Pair<PhoneScreen, LineGroup>, MutableList<String>>()
        repeat(1_500) {
            for (screen in PhoneScreen.entries) {
                val turn = turns.next(screen, noon, random, fits.getValue(screen))!!
                // As it is kept on the phone between two updates.
                turns = PhoneTurns.parse(turn.turns.toJson())
                assertEquals(turn.turns, turns)
                assertTrue(fits.getValue(screen)(turn.text))
                seen.getOrPut(screen to turn.line.group) { ArrayList() } += turn.line.id
                assertEquals("never the same together", turns.shown.size, turns.shown.values.toSet().size)
                assertEquals("it stays until the next turn", turn.text, turns.now(screen, noon, fits.getValue(screen))?.text)
            }
        }
        for ((where, ids) in seen) {
            val all = noon.count { it.group == where.second && it.fitting(fits.getValue(where.first)) != null }
            // The widget of the adhkar has one group only, so it cannot wait for what another screen shows.
            ids.take(if (where.first == PhoneScreen.DHIKR) all - 2 else all).let { assertEquals("$where of $all", it.size, it.toSet().size) }
            ids.zipWithNext().forEach { (a, b) -> assertTrue("$where $a", a != b) }
            assertEquals("$where", all, ids.toSet().size)
        }
        assertEquals(setOf(LineGroup.DHIKR), seen.keys.filter { it.first == PhoneScreen.DHIKR }.map { it.second }.toSet())
        assertEquals("an unreadable order begins again", PhoneTurns(), PhoneTurns.parse("{"))
    }

    /** Letters of 0.45 of their size, and rows of 1.6: about what a phone draws. */
    private val ruler = Ruler { text, sp, width ->
        val long = PhoneLines.letters(text) * sp * 0.45f
        val rows = if (width == Float.MAX_VALUE) 1 else ceil(long / width).toInt().coerceAtLeast(1)
        Laid(rows, rows * sp * 1.6f, minOf(long, width))
    }

    @Test
    fun withLessRoomAWholePartStaysAwayFirstRamadanThenTheDate() {
        val texts = NextTexts("العصر ٢:٤٧ م", "باقٍ 00:00:00", "٢٣ رجب ١٤٤٨ هـ", "باقٍ على رمضان ٣٨ يومًا", "انوِ بأذكارك شكر الله أن أقامك بين يديه وأعانك على الفريضة.")
        val plans = (220 downTo 40 step 4).map { WidgetFit.plan(320f, it.toFloat(), texts, ruler) }
        assertTrue("everything in a large one", plans.first().run { ramadan && date && line && head >= 1f })
        assertTrue("the sentence goes last", plans.all { (!it.ramadan || it.date) && (!it.date || it.line) })
        val order = plans.map { listOf(it.ramadan, it.date, it.line).count { on -> on } }
        assertEquals("parts only go away", order.sortedDescending(), order)
        assertEquals(setOf(0, 1, 2, 3), order.toSet())
        assertTrue("the prayer is larger than what stands under it, and grows with the widget", WidgetFit.plan(600f, 400f, texts, ruler).run { head > 1.5f && head > scale && sentence > WidgetFit.LINE })
        assertTrue("a word that had to be broken does not fit", !WidgetFit.hasRoom("س", 320f, 160f, texts) { text, sp, width -> ruler.lay(text, sp, width).copy(whole = text != "س") })
        assertTrue("a narrow one has the time under the name", WidgetFit.plan(110f, 60f, texts, ruler).run { stacked && left })
        assertTrue("and the smallest only the prayer", WidgetFit.plan(110f, 40f, texts, ruler).run { stacked && !left })
        assertTrue("no room for two rows", !WidgetFit.hasRoom("س".repeat(200), 320f, 160f, texts, ruler))
        assertTrue("a size without a sentence has no say", WidgetFit.hasRoom("س".repeat(200), 110f, 50f, texts, ruler))
        // Without Ramadan's date nothing is left empty for it.
        assertFalse(WidgetFit.plan(320f, 220f, texts.copy(ramadan = null), ruler).ramadan)
    }

    @Test
    fun theHelpHasThreeStepsOnEveryPhone() {
        for (phone in listOf("samsung", "Xiaomi", "Google", null)) assertEquals(3, WidgetHelp.steps(phone).size)
        assertTrue(WidgetHelp.needsPermission("Xiaomi") && !WidgetHelp.needsPermission("samsung"))
    }
}
