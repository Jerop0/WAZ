package com.wadhakkir.worship

import com.wadhakkir.core.notifications.AlertText
import com.wadhakkir.feature.prayer.domain.PrayerTimes
import com.wadhakkir.feature.content.data.LibraryPosts
import com.wadhakkir.feature.worship.domain.PostSubject
import com.wadhakkir.feature.worship.domain.RenderedWorship
import com.wadhakkir.feature.worship.domain.UseRecord
import com.wadhakkir.feature.worship.domain.WorshipLibrary
import com.wadhakkir.feature.worship.domain.WorshipSelector
import com.wadhakkir.feature.worship.domain.WorshipTimes
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorshipSelectorTest {
    /** The library the app ships. */
    private val library: WorshipLibrary by lazy {
        val file = listOf("src/main/assets/worship/library.json", "app/src/main/assets/worship/library.json").map(::File).first { it.isFile }
        WorshipLibrary.parse(file.readText())
    }

    private fun pick(occasion: String, prayer: String?, day: Long, history: List<UseRecord>, prefer: String? = null) =
        WorshipSelector.select(library, occasion, prayer, day, history, "الفجر", "١٠ دقائق", prefer)

    @Test fun theBundledLibraryHoldsNinetyNineNamesEachWithItsMeaning() {
        val names = library.byCategory("allah_names")
        assertEquals(99, names.size)
        assertTrue(names.all { it.nameLine.contains(" — ") })
        // One name (الحيي) has its evidence in the Sunnah only, so no ayah is shown for it.
        assertEquals(listOf("الحيي"), names.filter { it.verse.isBlank() }.map { it.title })
        val quotes = library.byCategory("dhikr_benefits").map { it.quoteLine }.filter { it.isNotBlank() }
        assertEquals(65, quotes.size)
        assertTrue("the reader sees whose words and what about", quotes.all { q -> q.startsWith("قال ") && listOf("ذكر", "الله", "الصلاة", "الكرسي").any { it in q.substringBefore("«") } })
    }

    @Test fun everyPrayerNotificationIsLongAndComplete() {
        var history = emptyList<UseRecord>()
        for (day in 0L until 30L) for (prayer in listOf("fajr", "dhuhr", "asr", "maghrib", "isha")) {
            for (occasion in listOf("prayer_before", "prayer_at", "prayer_after")) {
                val r = pick(occasion, prayer, day, history)!!
                history = WorshipSelector.record(history, r, day)
                val text = r.expanded
                assertTrue(text, text.contains("من أسماء الله: "))
                assertTrue(text, text.lines().size >= 3)
                assertTrue("a phone shows all of it: $text", AlertText.linesOf(text) <= AlertText.MAX_LINES)
                assertFalse("no sentence is cut: $text", text.contains("…"))
                if (occasion == "prayer_before") assertTrue(text, text.startsWith("تهيّأ للوقوف بين يدي الله"))
                // A scholar's words appear only beside dhikr, after the prayer, and say what they are about.
                if (occasion == "prayer_after") assertTrue(text, text.lines().any { it.startsWith("قال ") && "«" in it })
                else assertFalse(text, text.contains("قال ابن") || text.contains("قال شيخ"))
                assertFalse("no label without its text: $text", text.lines().any { it.trim().endsWith(":") })
            }
        }
    }

    /** The owner's rule: nothing repeats inside a week. The before-prayer name stays for its own prayer. */
    @Test fun namesQuotesAndWholeTextsDoNotRepeatWithinAWeek() {
        var history = emptyList<UseRecord>()
        val seen = HashMap<String, Long>()
        for (day in 0L until 60L) for (prayer in listOf("fajr", "dhuhr", "asr", "maghrib", "isha")) {
            var name: String? = null
            for (occasion in listOf("prayer_before", "prayer_at", "prayer_after")) {
                val r = pick(occasion, prayer, day, history, name.takeIf { occasion == "prayer_at" })!!
                history = WorshipSelector.record(history, r, day)
                val shownName = r.opens.first { library.items.getValue(it).isName }
                val fresh = r.opens.filter { library.items.getValue(it).let { i -> i.isName || i.category == "dhikr_benefits" } } + r.expanded
                for (key in fresh) {
                    if (key == name && occasion == "prayer_at") continue // the same prayer's own name
                    seen[key]?.let { last -> assertTrue("$key came back after ${day - last} days ($occasion $prayer)", day - last >= 7) }
                    seen[key] = day
                }
                name = shownName
            }
        }
    }

    @Test fun aServerItemReplacesTheBundledOneAndKeepsItsAyah() {
        val own = library.items.getValue("name_razzaq")
        val server = WorshipLibrary(mapOf(own.id to own.copy(short = "نص جديد من اللوحة", verse = "", nameLine = "")), emptyMap(), emptyList())
        val merged = library.mergedWith(server)
        assertEquals("نص جديد من اللوحة", merged.items.getValue(own.id).short)
        assertEquals(own.verse, merged.items.getValue(own.id).verse)
        assertEquals(library.items.size, merged.items.size)
        assertEquals(library.combos.size, merged.combos.size)
    }

    @Test fun aPostIsFollowedByAnIntentionANameAndAnAyah() {
        val other = WorshipSelector.companion(library, 5, emptyList(), PostSubject.OTHER)!!.expanded
        assertTrue(other, other.contains("النيّة: ") && other.contains("من أسماء الله: "))
        val onName = WorshipSelector.companion(library, 5, emptyList(), PostSubject.NAME)!!.expanded
        assertTrue(onName, onName.contains("النيّة: ") && !onName.contains("من أسماء الله: "))
        assertFalse(WorshipSelector.companion(library, 5, emptyList(), PostSubject.INTENTION)!!.expanded.contains("النيّة: "))
        for (subject in PostSubject.entries) for (day in 0L until 40L) {
            assertFalse(WorshipSelector.companion(library, day, emptyList(), subject)!!.expanded.contains("قال "))
        }
    }

    /** The owner's screenshot: a line about dhikr after the prayers under an intention about mercy. */
    @Test fun theDailyTextNeverCarriesAScholarsQuote() {
        var history = emptyList<UseRecord>()
        for (day in 0L until 60L) {
            val r = pick("daily", null, day, history)!!
            history = WorshipSelector.record(history, r, day)
            assertFalse(r.expanded, r.expanded.contains("قال "))
        }
    }

    @Test fun libraryPostsHaveUniqueStableIds() {
        val posts = LibraryPosts.items(library)
        assertEquals(posts.size, posts.map { it.id }.toSet().size)
        assertTrue(posts.size > 250)
        assertTrue(posts.all { it.notifyEligible && it.id > 2000 && !it.bodyAr.isNullOrBlank() })
    }

    @Test fun fajrStartsWithTheEditorialCombinationThenRotates() {
        val first = pick("prayer_at", "fajr", 100, emptyList())!!
        assertEquals("tpl_fajr_editorial", first.comboId)
        assertEquals("حان وقت صلاة الفجر", first.title)
        assertTrue(first.body.startsWith("انوِ أن تبدأ يومك بطاعة الله"))
        assertTrue(first.expanded.contains("الرزاق") && first.expanded.contains("تهيّأ للوقوف بين يدي الله"))
        assertEquals(listOf("int_prayer_fajr", "pp_002_leave_busy", "name_razzaq", "pm_009_takbir"), first.opens)
        val history = WorshipSelector.record(emptyList(), first, 100)
        val next = pick("prayer_at", "fajr", 101, history)!!
        assertNotEquals("editorial waits for its cooldown", first.comboId, next.comboId)
        val afterWeek = pick("prayer_at", "fajr", 107, history)!!
        assertEquals("editorial returns after its cooldown", "tpl_fajr_editorial", afterWeek.comboId)
    }

    @Test fun combosDoNotRepeatBackToBack() {
        var history = emptyList<UseRecord>()
        val combos = mutableListOf<String>()
        for (day in 200L until 230L) {
            val r = pick("prayer_before", "dhuhr", day, history)!!
            combos += r.comboId
            history = WorshipSelector.record(history, r, day)
        }
        assertTrue(combos.zipWithNext().none { (a, b) -> a == b })
    }

    @Test fun workCombinationLinksANameOfTheChosenIntentionAndItsOwnAction() {
        val r = pick("work", null, 300, emptyList())!!
        val intention = library.items.getValue(r.opens.first())
        assertEquals("work_intentions", intention.category)
        val name = r.opens.map { library.items.getValue(it) }.firstOrNull { it.isName }
        if (name != null) assertTrue("the name is linked to the intention", name.id in intention.related)
        assertTrue(r.expanded.lines().size in 3..6)
    }

    @Test fun notificationsNeverCarrySourcesOrGrades() {
        var history = emptyList<UseRecord>()
        val occasions = listOf("prayer_at" to "fajr", "prayer_at" to "isha", "prayer_before" to "asr", "prayer_after" to "maghrib",
            "duha" to null, "night" to null, "last_third" to null, "witr" to null, "sleep" to null, "wake" to null, "work" to null)
        for ((i, o) in occasions.withIndex()) {
            val r: RenderedWorship = pick(o.first, o.second, 400L + i, history) ?: error("no notification for ${o.first}")
            history = WorshipSelector.record(history, r, 400L + i)
            val text = r.title + r.body + r.expanded
            assertFalse(text, Regex("https?://|رواه|أخرجه|\\(\\d+\\)").containsMatchIn(text))
        }
    }

    @Test fun approvedCatalogIsUsedAndUnpublishedReferencesAreSkipped() {
        val catalog = """
            {"schemaVersion":1,"revision":3,"checksum":"x",
             "items":[{"id":"int_a","category":"prayer_intentions","contentType":"suggested_intention","title":"ن","notificationTitle":"",
                       "notificationShort":"انوِ بصلاتك طاعة الله.","notificationExpanded":"","fullPost":"منشور","practicalAction":"اعمل",
                       "arabicText":"","count":0,"countNote":"","events":["fajr"],"prayers":[],"relatedItems":["name_b"],"sources":[],"extra":{}},
                      {"id":"name_b","category":"allah_names","contentType":"scholarly_explanation","title":"الرزاق","notificationTitle":"",
                       "notificationShort":"الله الرزاق.","notificationExpanded":"","fullPost":"منشور","practicalAction":"",
                       "arabicText":"","count":0,"countNote":"","events":[],"prayers":[],"relatedItems":[],"sources":[],
                       "extra":{"variations":["أ","في الصلاة: الله الرزاق.","ب"]}}],
             "pools":[{"id":"pool_i","title":"ن","members":["int_a"],"rotation":"no_repeat_until_exhausted","cooldownDays":3}],
             "combos":[{"id":"c_missing","occasion":"prayer_at","prayers":["fajr"],"mode":"editorial","title":"ت","body":"{x}","expanded":"",
                        "slots":{"x":{"fixed":"not_published","field":"short"}},"weight":1},
                       {"id":"c_ok","occasion":"prayer_at","prayers":[],"mode":"rotating","title":"حان وقت صلاة {prayer}","body":"{i}","expanded":"{i}\n{n}",
                        "slots":{"i":{"pool":"pool_i","field":"short"},"n":{"linked":"i","via":"related_items","field":"name_prayer"}},"weight":1}]}
        """.trimIndent()
        val lib = WorshipLibrary.parse(catalog)
        val r = WorshipSelector.select(lib, "prayer_at", "fajr", 1, emptyList(), "الفجر")!!
        assertEquals("c_ok", r.comboId)
        assertEquals("حان وقت صلاة الفجر", r.title)
        assertEquals("انوِ بصلاتك طاعة الله.\nفي الصلاة: الله الرزاق.", r.expanded)
        assertNull("nothing for an occasion without combos", WorshipSelector.select(lib, "duha", null, 1, emptyList()))
        assertTrue(runCatching { WorshipLibrary.parse("""{"schemaVersion":2,"items":[]}""") }.isFailure)
    }

    @Test fun historyKeepsTheLastUseOnlyAndIsBounded() {
        var h = emptyList<UseRecord>()
        repeat(400) { h = WorshipSelector.record(h, RenderedWorship("c", "t", "b", "e", listOf("a", "b")), it.toLong()) }
        assertEquals(listOf(UseRecord("c", 399), UseRecord("a", 399), UseRecord("b", 399)), h)
        repeat(2000) { h = WorshipSelector.record(h, RenderedWorship("c$it", "t", "b", "e", emptyList()), 400L) }
        assertEquals(WorshipSelector.HISTORY_LIMIT, h.size)
    }

    @Test fun duhaNeverStartsAtSunriseAndIsConfigurable() {
        val w = WorshipTimes.duha(sunrise = 6 * 60, dhuhr = 12 * 60)!!
        assertEquals(6 * 60 + 15, w.start)
        assertEquals(12 * 60 - 10, w.end)
        assertTrue(w.middle in w.start..w.end)
        assertEquals(6 * 60 + 20, WorshipTimes.duha(360, 720, startAfterSunrise = 20)!!.start)
        assertNull(WorshipTimes.duha(null, 720))
        assertNull("sunrise itself is refused", WorshipTimes.duha(360, 720, startAfterSunrise = 0))
    }

    @Test fun lastThirdComesFromMaghribToFajrNotAFixedMidnight() {
        val zone = ZoneId.of("Africa/Cairo")
        val winter = PrayerTimes.night(LocalDate.of(2026, 1, 10), zone, sunset = 17 * 60 + 10, isha = 18 * 60 + 35, dawn = 5 * 60 + 20)!!
        val summer = PrayerTimes.night(LocalDate.of(2026, 1, 10), zone, sunset = 19 * 60 + 50, isha = 21 * 60 + 15, dawn = 3 * 60 + 15)!!
        assertEquals(1 * 60 + 16, winter.lastThird) // 12 h 10 min night: a third is 4 h 03 min 20 s, so 01:16:40
        assertNotEquals(winter.lastThird, summer.lastThird)
    }

    @Test fun preparationOptionsMigrateTheOldSlider() {
        assertEquals(5, WorshipTimes.nearestPreparation(0))
        assertEquals(10, WorshipTimes.nearestPreparation(12))
        assertEquals(15, WorshipTimes.nearestPreparation(13))
        assertEquals(30, WorshipTimes.nearestPreparation(45))
        assertEquals("١٠ دقائق", WorshipTimes.minutesPhraseAr(10) { n -> n.toString().map { "٠١٢٣٤٥٦٧٨٩"[it - '0'] }.joinToString("") })
        assertEquals("15 دقيقة", WorshipTimes.minutesPhraseAr(15))
    }
}
