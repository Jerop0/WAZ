package com.wadhakkir.notice

import com.wadhakkir.feature.fasting.domain.FastingAnswers
import com.wadhakkir.feature.fasting.domain.FastingCalendar
import com.wadhakkir.feature.fasting.domain.HijriDay
import com.wadhakkir.feature.fasting.domain.eating
import com.wadhakkir.feature.notice.data.DeathHadiths
import com.wadhakkir.feature.notice.data.NoticeMessage
import com.wadhakkir.feature.notice.domain.EatingDay
import com.wadhakkir.feature.notice.domain.LineMark
import com.wadhakkir.feature.notice.domain.LineMarks
import com.wadhakkir.feature.notice.domain.Notice
import com.wadhakkir.feature.notice.domain.NoticeBuilder
import com.wadhakkir.feature.notice.domain.NoticeForm
import com.wadhakkir.feature.notice.domain.NoticeHistory
import com.wadhakkir.feature.notice.domain.NoticeKind
import com.wadhakkir.feature.notice.domain.NoticeSample
import com.wadhakkir.feature.notice.domain.NoticeSection
import com.wadhakkir.feature.notice.domain.NoticeSlot
import com.wadhakkir.feature.notice.domain.PagePost
import com.wadhakkir.feature.notice.domain.Part
import com.wadhakkir.feature.notice.domain.mark
import com.wadhakkir.feature.worship.domain.LineType
import com.wadhakkir.feature.worship.domain.LineUpdates
import com.wadhakkir.feature.worship.domain.Moment
import com.wadhakkir.feature.worship.domain.SectionKind
import com.wadhakkir.feature.worship.domain.WorshipLibrary
import java.io.File
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The rules of the notifications of 29 December 2026, checked for a whole year on the lines the app really ships. */
class NoticeBuilderTest {
    private val library: WorshipLibrary by lazy { bundledLibrary() }
    private val hadiths by lazy { DeathHadiths.parse(file("src/main/assets/hadith/hadith_80.json", "app/src/main/assets/hadith/hadith_80.json").readText()) }
    private val prayers = listOf("fajr", "dhuhr", "asr", "maghrib", "isha")
    private val prayerAr = mapOf("fajr" to "الفجر", "dhuhr" to "الظهر", "asr" to "العصر", "maghrib" to "المغرب", "isha" to "العشاء")

    private data class Sent(val slot: NoticeSlot, val day: Long, val notice: Notice, val nameId: String, val eating: EatingDay)

    /** One day of the app, in order. */
    private fun slots(qiyam: Boolean) = listOf(NoticeSlot(Moment.BEFORE, "fajr"), NoticeSlot(Moment.AT, "fajr"), NoticeSlot(Moment.AFTER, "fajr"), NoticeSlot(Moment.MORNING)) +
        prayers.drop(1).flatMap { p -> listOf(Moment.BEFORE, Moment.AT, Moment.AFTER).map { NoticeSlot(it, p) } } + NoticeSlot(Moment.EVENING, qiyam = qiyam)

    private fun send(days: Int, lib: WorshipLibrary = library, slots: List<NoticeSlot> = slots(false), eating: (Long) -> EatingDay = { EatingDay.ORDINARY }): List<Sent> {
        var history = NoticeHistory.EMPTY
        return (FIRST_DAY until FIRST_DAY + days).flatMap { d ->
            slots.map { slot ->
                val r = NoticeBuilder.compose(lib, slot, d, history, hadiths, eating(d))!!
                val sent = Sent(slot, d, r.notice, r.nameId!!, eating(d))
                history = r.history
                sent
            }
        }
    }

    private val year by lazy { send(365) }

    @Test
    fun everyDayOfAYearHasFiveWholeSentencesInOrder() {
        for (s in year) {
            val kind = NoticeKind.of(s.slot, s.eating)
            val where = "${s.slot.key} ${s.day}"
            assertEquals(where, kind.long, s.notice.long.map { it.part })
            assertEquals(where, 5, s.notice.long.size)
            assertEquals(where, kind.short, s.notice.short.map { it.part })
            assertEquals("three sentences, and the ayah with its name", 4, s.notice.short.size)
            val all = s.notice.long + s.notice.short
            assertTrue(where, all.all { it.text.isNotBlank() })
            assertFalse("$where is cut", all.any { "…" in it.text || "..." in it.text || "\n" in it.text })
            assertEquals("$where says something twice", s.notice.long.size, s.notice.long.map { it.text }.toSet().size)
        }
    }

    @Test
    fun noSentenceHasATitleOrAShortenedText() {
        val titles = listOf("النية:", "الاسم:", "الصلاة:", "الفائدة:", "من أسماء الله:", "الليلة:", "اليوم:")
        val whole = library.items.values.mapNotNull { it.line }.flatMap { listOfNotNull(it.text, it.ayah, it.prayerAdvice?.text, it.lifeAdvice?.text) }.toSet() + hadiths.map { it.quoted }
        for (s in year) for (x in s.notice.long + s.notice.short) {
            assertTrue("${s.slot.key}: ${x.text}", titles.none { x.text.startsWith(it) })
            assertTrue("not a whole text of the library: ${x.text}", x.text in whole)
        }
    }

    @Test
    fun aNameIsNeverSeparatedFromItsOwnAyahAndAClosedNameNeverComes() {
        for (s in year) for (form in listOf(s.notice.long, s.notice.short)) {
            val i = form.indexOfFirst { it.part == Part.NAME }
            val line = library.items.getValue(s.nameId).line!!
            assertEquals(line.text, form[i].text)
            assertEquals(line.ayah, form[i + 1].text)
            assertTrue(line.on && line.ayah.startsWith("﴿") && line.ayah.endsWith("]"))
        }
        val off = library.items.values.filter { it.isName && it.line?.on == false }.map { it.id }.toSet()
        assertEquals(3, off.size)
        assertTrue(year.none { it.nameId in off })
        // Closed in the dashboard: it is gone the same day.
        val closed = library.items.getValue("name_khabir").let { it.copy(line = it.line!!.copy(on = false)) }
        assertTrue(send(40, library.copy(items = library.items + (closed.id to closed))).none { it.nameId == closed.id })
    }

    /** The start of a new user: before and at each prayer, sunrise and القيام. */
    private val usual get() = slots(true).filter { it.moment != Moment.AFTER }

    @Test
    fun aNameComesBackOnlyAfterAllTheOthers() {
        for ((what, sent) in mapOf("معتاد" to send(365, slots = usual), "every notification" to year)) {
            val last = HashMap<String, Int>()
            val apart = HashMap<Boolean, Int>()
            sent.forEachIndexed { i, s ->
                last.put(s.nameId, i)?.let { before -> apart.merge(NoticeBuilder.isOfLiving(library.items.getValue(s.nameId)), i - before, ::minOf) }
            }
            println("$what: the same name after ${apart[false]} notifications at the earliest, one about provision after ${apart[true]}")
            assertEquals("$what: every name", 96, last.size)
            // While a name about provision waits for the sunrise, the others move up by as many places as such names wait.
            val waiting = library.items.values.count { it.isName && it.line?.on == true && NoticeBuilder.isOfLiving(it) }
            assertTrue("$what: $apart", apart.getValue(false) >= 96 - waiting && apart.getValue(true) >= 96 - waiting)
            if (what == "معتاد") assertEquals(96, apart.getValue(false))
        }
    }

    @Test
    fun aNameRestsForThreeDaysAndAnyOtherSentenceForAWholeDay() {
        val names = setOf(Part.NAME, Part.AYAH, Part.OWN)
        for ((what, sent) in mapOf("معتاد" to send(365, slots = usual), "every notification" to year)) {
            val last = HashMap<String, Long>()
            val closest = HashMap<String, Long>()
            for (s in sent) for ((part, text) in (s.notice.long + s.notice.short).distinct().map { it.part to it.text }) {
                val kind = if (part in names) "name" else if (text == eatingText) "eating" else "other"
                // Two names may share an ayah; the name itself is what rests.
                if (part == Part.AYAH || part == Part.OWN) continue
                last.put(text, s.day)?.let { closest.merge(kind, s.day - it, ::minOf) }
            }
            println("$what: the same again after this many days at the earliest: $closest")
            assertTrue("$what $closest", closest.getValue("name") >= 3 && closest.getValue("other") >= NoticeBuilder.LEAST_DAYS && closest.getValue("eating") >= 1)
        }
    }

    @Test
    fun foodWorkAndProvisionAreSpokenOfOnceADay() {
        for (s in year.filter { it.slot.moment != Moment.MORNING }) for (x in s.notice.long + s.notice.short) {
            assertFalse("${s.slot.key}: ${x.text}", x.part != Part.DEATH && Regex("رزق|كسب|طعام|عملك").containsMatchIn(x.text))
        }
        assertTrue("at sunrise these names have their turn", year.filter { it.slot.moment == Moment.MORNING }.map { it.nameId }.toSet().contains("name_razzaq"))
    }

    @Test
    fun aNewSentenceComesFirstAndThenOneThatIsLinkedToTheName() {
        val slot = NoticeSlot(Moment.BEFORE, "asr")
        val r = NoticeBuilder.compose(library, slot, FIRST_DAY, NoticeHistory.EMPTY, preferName = "name_khabir")!!
        val first = library.items.values.first { it.line?.text == r.notice.long[0].text }
        val close = library.items.values.any { it.category == "prayer_intentions" && it.line!!.fits(Moment.BEFORE, "asr") && NoticeBuilder.linked(it, library.items["name_khabir"]) }
        assertEquals("linked when there is one", close, NoticeBuilder.linked(first, library.items["name_khabir"]))
        val again = NoticeBuilder.compose(library, slot, FIRST_DAY, r.history, preferName = "name_khabir")!!
        assertTrue("a new one before the same again", again.notice.long[0].text != r.notice.long[0].text)
    }

    @Test
    fun aLineOfOnePrayerNeverAppearsAtAnother() {
        for (s in year.take(16 * 60)) for (section in s.notice.window) {
            val line = section.itemId?.let { library.items.getValue(it).line!! } ?: continue
            assertTrue("سطر ${line.no} at ${s.slot.key}", line.on && (s.slot.prayer == null || line.prayers.isEmpty() || s.slot.prayer in line.prayers))
            if (section.label == "السنة الراتبة") assertTrue("${s.slot.key}: ${line.text}", prayerAr.filterKeys { it != s.slot.prayer }.values.none { it in line.text })
        }
    }

    // ---- eating, fasting and the night ----------------------------------------------------------------------------

    private val eatingText get() = library.items.getValue("int_daily_eating").line!!.text

    @Test
    fun eatingStandsAtSunriseOrAtIftarAndNeverWhenThePersonMayBeFasting() {
        fun texts(slot: NoticeSlot, eating: EatingDay) = (FIRST_DAY until FIRST_DAY + 14).map { d -> NoticeBuilder.compose(library, slot, d, NoticeHistory.EMPTY, hadiths, eating)!!.notice }
        val sunrise = NoticeSlot(Moment.MORNING)
        val maghrib = NoticeSlot(Moment.AT, "maghrib")
        texts(sunrise, EatingDay.ORDINARY).forEach { assertEquals(eatingText, it.long[1].text) }
        texts(maghrib, EatingDay.FASTING).forEach { n -> assertEquals(eatingText, n.long[1].text); assertEquals(eatingText, n.short[1].text) }
        for (n in texts(sunrise, EatingDay.FASTING) + texts(sunrise, EatingDay.MAYBE) + texts(maghrib, EatingDay.MAYBE) + texts(maghrib, EatingDay.ORDINARY)) {
            assertFalse((n.long + n.short).any { it.text == eatingText })
            assertEquals(5, n.long.size)
        }
        for (n in texts(NoticeSlot(Moment.AT, "isha"), EatingDay.FASTING)) assertFalse(n.long.any { it.text == eatingText })
    }

    @Test
    fun whichDaysAreFastingDays() {
        fun of(date: String, hijri: HijriDay, intended: Boolean = false, declined: Boolean = false): EatingDay {
            val day = LocalDate.parse(date)
            val n = day.toEpochDay()
            return FastingCalendar.day(day, hijri, emptyList()).eating(FastingAnswers(if (intended) setOf(n) else emptySet(), if (declined) setOf(n) else emptySet()))
        }
        val monday = "2026-12-28"
        assertEquals("Ramadan", EatingDay.FASTING, of("2027-02-10", HijriDay(1448, 9, 3)))
        assertEquals("«ناوي أصوم»", EatingDay.FASTING, of(monday, HijriDay(1448, 7, 19), intended = true))
        assertEquals("«ليس الآن»", EatingDay.ORDINARY, of(monday, HijriDay(1448, 7, 19), declined = true))
        assertEquals("no answer", EatingDay.MAYBE, of(monday, HijriDay(1448, 7, 19)))
        assertEquals(EatingDay.ORDINARY, of("2026-12-29", HijriDay(1448, 7, 20)))
        for (feast in listOf(HijriDay(1448, 10, 1), HijriDay(1448, 12, 10), HijriDay(1448, 12, 11), HijriDay(1448, 12, 13))) {
            assertEquals("$feast", EatingDay.ORDINARY, of("2027-05-17", feast, intended = true))
        }
    }

    @Test
    fun workRestsOnFridayAndSaturday() {
        for (s in year.filter { it.slot.moment == Moment.MORNING }) {
            val category = library.items.values.first { it.line?.text == s.notice.long[0].text }.category
            assertEquals("${s.day}", if (LocalDate.ofEpochDay(s.day).dayOfWeek.value in 5..6) "daily_intentions" else "work_intentions", category)
        }
    }

    @Test
    fun theNightSpeaksOfDeathOnlyFromWhatWeHave() {
        val short = hadiths.filter { it.isShort }
        assertEquals(setOf(2877, 6507, 1631, 6514), short.map { it.number }.toSet())
        val allowed = short.map { it.quoted } + library.items.getValue("pm_015_malik").line!!.text
        for (qiyam in listOf(false, true)) {
            val nights = send(60, slots = listOf(NoticeSlot(Moment.EVENING, qiyam = qiyam)))
            assertEquals(allowed.toSet(), nights.map { it.notice.long[1].text }.toSet())
            val third = nights.map { s -> library.items.values.first { it.line?.text == s.notice.long[2].text } }
            if (qiyam) assertEquals(setOf("np_008_knots", "np_009_wake_dhikr"), third.map { it.id }.toSet()) else assertTrue(third.all { it.category == "sleep_adhkar" })
            // The long hadiths are read in the window, whole and with their source.
            assertTrue(nights.all { s -> s.notice.window.any { w -> w.post?.id?.startsWith("hadith:") == true && hadiths.any { h -> !h.isShort && h.quoted == w.text } } })
        }
        assertEquals("«لَا يَمُوتَنَّ أَحَدُكُمْ إِلَّا وَهُوَ يُحْسِنُ بِاللهِ الظَّنَّ» [صحيح مسلم: ٢٨٧٧]", short.first { it.number == 2877 }.quoted)
    }

    // ---- the window, the forms and the reminders ------------------------------------------------------------------

    @Test
    fun theWindowHasEverySentenceAndWhatTheNotificationLeftOut() {
        for (s in year.take(16 * 40)) {
            val texts = s.notice.window.joinToString("\n") { it.text }
            for (x in s.notice.long + s.notice.short) assertTrue("${s.slot.key}: ${x.text}", x.text in texts)
            assertTrue("each part has its title", s.notice.window.all { it.label.isNotBlank() })
            assertEquals("${s.slot.key} ${s.day}", s.notice.window.size, s.notice.window.map { it.text }.toSet().size)
        }
        val labels = year.take(16 * 40).flatMap { s -> s.notice.window.map { it.label } }.toSet()
        assertTrue("$labels", labels.containsAll(listOf("الفائدة", LineType.QUOTE.labelAr, "السنة الراتبة")))
        val post = PagePost("p", "منشور اللوحة", "نص المنشور كاملًا", emptyList())
        val n = NoticeBuilder.compose(library, NoticeSlot(Moment.MORNING), FIRST_DAY, NoticeHistory.EMPTY, hadiths, post = post)!!.notice
        assertEquals("the post of the dashboard stands first in the window", post, n.window.first().post)
        assertFalse("and takes the place of no sentence", n.long.any { it.text == post.text })
        assertEquals(5, n.long.size)
    }

    @Test
    fun aSmallerFormLeavesOutWholeSentencesOnly() {
        for (s in year.take(16 * 7)) for (form in NoticeForm.entries) {
            val forms = s.notice.forms(form)
            assertEquals(if (form == NoticeForm.FULL) s.notice.long else s.notice.short, forms.first())
            for (f in forms) {
                assertTrue(f.isNotEmpty() && f.all { it in s.notice.long || it in s.notice.short })
                assertEquals("a name and its ayah go together", f.any { it.part == Part.NAME }, f.any { it.part == Part.AYAH })
            }
            assertEquals(1, forms.last().size)
        }
    }

    @Test
    fun theQuestionOfAFastingDayAlwaysStays() {
        val question = "بكرة الاثنين، تحب تصوم؟"
        val quote = NoticeSection("الفائدة", "«كلام»", post = PagePost("f", "من فضل الصيام", "«كلام»", listOf("صحيح مسلم")))
        val n = NoticeBuilder.remind(library, NoticeSlot(Moment.EVENING, tag = "fasting"), FIRST_DAY, NoticeHistory.EMPTY, "أصوم ابتغاء رضا الله وحده.", quote, "صيام الغد", question)!!.notice
        for (form in NoticeForm.entries) for (f in n.forms(form)) assertTrue("$f", f.any { it.text == question })
        assertEquals(question, n.forms(NoticeForm.FULL).last().single().text)
        assertEquals("صيام الغد", n.window.last().label)
    }

    @Test
    fun aMessageTravelsToThePlayingAdhanWhole() {
        val n = NoticeSample.of(library)!!
        val message = NoticeMessage("at-asr-1", NoticeSample.TITLE, n.forms(NoticeForm.FULL), "نص المشاركة")
        assertEquals(message, NoticeMessage.parse(message.toJson()))
        assertEquals("حيّ على الصلاة", NoticeMessage.plain("العصر", "حيّ على الصلاة").body)
    }

    @Test
    fun theHistoryOfAnOlderVersionStillCounts() {
        val slot = NoticeSlot(Moment.BEFORE, "asr")
        val first = NoticeBuilder.compose(library, slot, FIRST_DAY, NoticeHistory.EMPTY)!!
        // 1.2.0 saved the names of a slot under the same key, without a day.
        val old = NoticeHistory.ofLists(mapOf("before:asr|name" to listOf(first.nameId!!), "at:fajr|name" to listOf("name_khabir", "name_malik")), mapOf("name_malik@at:fajr|name" to 3L, "name_khabir@at:fajr|name" to 5L))
        assertEquals("by the day of the last use", listOf(first.nameId, "name_malik", "name_khabir"), old.order)
        assertFalse(NoticeBuilder.compose(library, slot, FIRST_DAY + 1, old)!!.nameId == first.nameId)
    }

    // ---- the words in colour ---------------------------------------------------------------------------------------

    @Test
    fun everyMarkStandsInItsTextAsWholeWords() {
        var marks = 0
        for ((id, parts) in library.marks) {
            val line = library.items[id]?.line ?: continue
            for ((key, piece) in parts) {
                val text = when (key) { "ayah" -> line.ayah; "prayer" -> line.prayerAdvice?.text; "life" -> line.lifeAdvice?.text; else -> line.text }.orEmpty()
                val place = LineMarks.place(text, piece)
                assertNotNull("$id $key: «$piece» in «$text»", place)
                assertTrue(piece in text.substring(place!!))
                marks++
            }
        }
        assertTrue("$marks", marks > 500)
        for (item in library.items.values.filter { it.line != null }) for (which in LineMark.entries) {
            val line = item.line!!
            val text = when (which) { LineMark.TEXT -> line.text; LineMark.AYAH -> line.ayah; LineMark.PRAYER -> line.prayerAdvice?.text.orEmpty(); LineMark.LIFE -> line.lifeAdvice?.text.orEmpty() }
            val mark = library.mark(item, which)
            assertTrue("${item.id} $which", mark in text)
            // A colour never ends between two joined letters.
            LineMarks.place(text, mark)?.let { p ->
                assertTrue("${item.id} $which «$mark»", (p.first == 0 || !text[p.first - 1].isLetter()) && (p.last == text.lastIndex || !text[p.last + 1].isLetter()))
            }
            if (which == LineMark.TEXT) assertTrue("${item.id} has a colour", mark.isNotEmpty())
        }
    }

    @Test
    fun aTextWithoutAMarkHasTheNameOrItsFirstTwoWords() {
        assertEquals("الخبير", LineMarks.rule("قبل عملك: الخبير يعلم نيتك.", "الخبير"))
        assertEquals("ٱلْخَبِيرُ", LineMarks.rule("﴿وَهُوَ ٱللَّطِيفُ ٱلْخَبِيرُ﴾ [الملك: ١٤]", "الخبير", ayah = true))
        assertEquals("in an ayah only the name", "", LineMarks.rule("﴿إِنَّ رَبَّكَ﴾ [هود: ١]", "الجميل", ayah = true))
        assertEquals("انوِ بصلاتك", LineMarks.rule("انوِ بصلاتك شكر الله."))
        assertEquals("لَا يَمُوتَنَّ", LineMarks.rule("«لَا يَمُوتَنَّ أَحَدُكُمْ»"))
        assertEquals("a joined letter goes with its word", "فالسلام", "ابدأ، فالسلام اسم".let { it.substring(LineMarks.place(it, "السلام")!!) })
    }

    /** The approved picture: «الطويل: كله عن الخبير». */
    @Test
    fun theSampleIsTheNotificationOfThePicture() {
        val n = NoticeSample.of(library)!!
        assertEquals("الخبير — الذي لطف علمه حتى أدرك السرائر والضمائر والخفايا.", n.long[1].text)
        assertEquals("الخبير يعلم أين قلبك الآن؛ فأعده إلى صلاتك.", n.long[3].text)
        assertEquals("الخبير", n.long[1].mark)
        assertEquals("ٱلْخَبِيرُ", n.long[2].mark)
        assertTrue(NoticeBuilder.linked(library.items.values.first { it.line?.text == n.long[0].text }, library.items.getValue("name_khabir")))
    }

    // ---- the lines themselves --------------------------------------------------------------------------------------

    /** «وأنت تصلي» was put before advice for daily life. */
    @Test
    fun whileYouPrayIsOnlyForALineAboutThePrayer() {
        val daily = listOf("name_asma_076", "name_asma_094", "name_asma_018")
        for (id in daily) assertEquals(id, null, library.items.getValue(id).line!!.prayerAdvice)
        val words = listOf("صلا", "صلّ", "تصلي", "ركع", "ركوع", "سجود", "سجد", "تسجد", "اسجد", "السجدتين", "تقرأ", "اقرأ", "قل ", "تقول", "قلت", "ادعُ", "الدعاء", "دعاءك", "جبهتك", "وقوفك", "قيامك", "الوتر", "تكبّر", "عبادته")
        for (item in library.items.values) item.line?.prayerAdvice?.let { a -> assertTrue("${item.title}: ${a.text}", words.any { it in a.text }) }
    }

    @Test
    fun everyNameHasALineOfItsOwn() {
        for (item in library.items.values.filter { it.isName }) item.line!!.let { assertTrue(item.id, it.prayerAdvice != null || it.lifeAdvice != null) }
    }

    @Test
    fun noLineCarriesFixedMinutesOrAWebsiteOrAGrade() {
        for (item in library.items.values) {
            val line = item.line ?: continue
            assertFalse("سطر ${line.no}", Regex("(خمس|عشر|ربع|\\d+|[٠-٩]+) ?(دقائق|دقيقة|ساعة)").containsMatchIn(line.text))
            assertFalse("سطر ${line.no}", Regex("https?://|رواه|أخرجه|\\(\\d+\\)").containsMatchIn(line.text))
        }
    }

    /** «من لا يَرحم لا يُرحم» was shown as an intention. */
    @Test
    fun anIntentionStartsAsAnIntention() {
        val start = listOf("انوِ", "إن ", "صِل", "كُل", "نم", "مارس", "خذ", "زر", "أعِن", "تعلّم", "نظّف", "اجعل", "حوّل", "رعايتك", "استحضر")
        library.items.values.mapNotNull { it.line }.filter { it.type == LineType.INTENTION }.forEach { l -> assertTrue("سطر ${l.no}: ${l.text}", start.any { l.text.startsWith(it) }) }
    }

    @Test
    fun theBundledLibraryHoldsEveryNameAndIntentionWithFixedNumbers() {
        assertEquals(99, library.byCategory("allah_names").size)
        assertEquals(69, listOf("prayer_intentions", "after_prayer_intentions", "work_intentions", "daily_intentions").sumOf { library.byCategory(it).size })
        val numbers = library.items.values.mapNotNull { it.line?.no }
        assertEquals(numbers.size, numbers.toSet().size)
        assertTrue(numbers.all { it > 0 })
    }

    /** The same answer that the backend test writes: an edit and a line switched off reach the text. */
    @Test
    fun whatTheDashboardPublishesReachesTheNotification() {
        val updates = LineUpdates.parse(file("../backend/tests/fixtures/lines_payload.json", "backend/tests/fixtures/lines_payload.json").readText())
        val merged = library.mergedWith(updates)
        val edited = merged.items.getValue("int_prayer_shukr").line!!
        assertEquals("انوِ بصلاتك شكر الله على نعمة واحدة تذكرها الآن.", edited.text)
        assertFalse(merged.items.getValue("pb_001_river").line!!.on)
        assertEquals("the number never changes", library.items.getValue("int_prayer_shukr").line!!.no, edited.no)
        val texts = send(40, merged).flatMap { s -> s.notice.window.map { it.text } }
        assertTrue(edited.text in texts)
        assertFalse(library.items.getValue("pb_001_river").line!!.text in texts)
        assertFalse(library.items.getValue("int_prayer_shukr").line!!.text in texts)
        assertTrue("the edited text has its colour", LineMarks.place(edited.text, merged.mark(merged.items.getValue("int_prayer_shukr"), LineMark.TEXT)) != null)
        assertEquals("the order of the older phones is still read", SectionKind.NAME, merged.layout.order(Moment.AFTER, "isha").first())
        assertTrue(runCatching { LineUpdates.parse("""{"schemaVersion":2,"items":[],"off":[]}""") }.isFailure)
        assertEquals("no answer yet: the bundled lines", library, library.mergedWith(null))
        // A mark from the dashboard stands beside the text and wins over the bundled one.
        val marked = library.items.getValue("name_khabir").let { it.copy(line = it.line!!.copy(marks = mapOf("lifeMark" to "قبل عملك"))) }
        assertEquals("قبل عملك", library.mark(marked, LineMark.LIFE))
    }

    companion object {
        const val FIRST_DAY = 20_800L

        fun file(vararg paths: String): File = paths.map(::File).first { it.isFile }

        fun bundledLibrary(): WorshipLibrary = WorshipLibrary.parse(
            file("src/main/assets/worship/library.json", "app/src/main/assets/worship/library.json").readText(),
            LineMarks.parse(file("src/main/assets/worship/marks.json", "app/src/main/assets/worship/marks.json").readText()),
        )
    }
}
