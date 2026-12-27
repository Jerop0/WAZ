package com.wadhakkir.notice

import com.wadhakkir.feature.notice.domain.NoticeSample
import com.wadhakkir.feature.notice.domain.NoticeForm
import com.wadhakkir.core.notifications.AlertRoom
import com.wadhakkir.core.notifications.AlertText
import com.wadhakkir.feature.notice.domain.Notice
import com.wadhakkir.feature.notice.domain.NoticeComposer
import com.wadhakkir.feature.notice.domain.NoticeHistory
import com.wadhakkir.feature.notice.domain.NoticeSlot
import com.wadhakkir.feature.reminder.domain.DailyPost
import com.wadhakkir.feature.worship.domain.LineType
import com.wadhakkir.feature.worship.domain.LineUpdates
import com.wadhakkir.feature.worship.domain.Moment
import com.wadhakkir.feature.worship.domain.NoticeLayout
import com.wadhakkir.feature.worship.domain.SectionKind
import com.wadhakkir.feature.worship.domain.WorshipLibrary
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The rules of the notifications, checked on the lines the app really ships. */
class NoticeComposerTest {
    private val library: WorshipLibrary by lazy { bundledLibrary() }
    private val prayers = listOf("fajr", "dhuhr", "asr", "maghrib", "isha")
    private val prayerAr = mapOf("fajr" to "الفجر", "dhuhr" to "الظهر", "asr" to "العصر", "maghrib" to "المغرب", "isha" to "العشاء")

    /** One day of the app, in order. */
    private val day = listOf(NoticeSlot(Moment.MORNING)) +
        prayers.flatMap { p -> listOf(Moment.BEFORE, Moment.AT, Moment.AFTER).map { NoticeSlot(it, p) } } + NoticeSlot(Moment.EVENING)

    private data class Sent(val slot: NoticeSlot, val day: Long, val notice: Notice, val before: NoticeHistory)

    private fun send(days: Int, lib: WorshipLibrary = library, room: AlertRoom = AlertRoom.MODERN, slots: List<NoticeSlot> = day): List<Sent> {
        var history = NoticeHistory.EMPTY
        var name: String? = null
        return (FIRST_DAY until FIRST_DAY + days).flatMap { d ->
            slots.map { slot ->
                val r = NoticeComposer.compose(lib, slot, d, history, room, name.takeIf { slot.moment == Moment.AT })!!
                val sent = Sent(slot, d, r.notice, history)
                history = r.history
                name = r.nameId.takeIf { slot.moment == Moment.BEFORE }
                sent
            }
        }
    }

    private val month by lazy { send(30) }

    @Test
    fun everyNotificationHasThreeToFiveSectionsInTheFixedOrder() {
        for (s in month) {
            assertTrue("${s.slot.key}: ${s.notice.sections.size}", s.notice.sections.size in 3..5)
            assertTrue(s.notice.shown.size in 3..5)
            val order = s.notice.sections.map { SectionKind.entries.indexOf(it.kind) }
            assertEquals(s.slot.key, order.sorted(), order)
            assertEquals(listOf(SectionKind.INTENTION, SectionKind.BENEFIT, SectionKind.NAME), s.notice.sections.take(3).map { it.kind })
            assertTrue("each section has its short name", s.notice.sections.all { it.label.isNotBlank() && it.text.isNotBlank() })
        }
    }

    @Test
    fun aLineOfOnePrayerNeverAppearsAtAnother() {
        for (s in month) for (section in s.notice.sections) {
            val line = library.items.getValue(section.itemId!!).line!!
            assertTrue("سطر ${line.no} at ${s.slot.key}", line.on && (s.slot.prayer == null || line.prayers.isEmpty() || s.slot.prayer in line.prayers))
            if (section.kind != SectionKind.MOMENT) assertTrue("سطر ${line.no} at ${s.slot.key}", s.slot.moment in line.moments)
        }
    }

    /** The picture that started this: the Sunnah of Fajr under «السنة الراتبة بعد المغرب». */
    @Test
    fun aSunnahLineNamesNoOtherPrayer() {
        val sunnah = month.flatMap { s -> s.notice.sections.filter { it.label == "السنة الراتبة" }.map { s.slot to it.text } }
        assertTrue(sunnah.isNotEmpty())
        for ((slot, text) in sunnah) {
            val others = prayerAr.filterKeys { it != slot.prayer }.values.filter { it in text }
            assertTrue("${slot.key}: $text", others.isEmpty())
        }
        assertFalse(sunnah.any { (slot, text) -> slot.prayer != "fajr" && "ركعتا الفجر" in text })
        assertFalse("Asr has no Sunnah prayer after it", sunnah.any { (slot, _) -> slot.prayer == "asr" })
    }

    @Test
    fun aNameIsNeverSeparatedFromItsOwnAyah() {
        for (s in month) {
            val name = s.notice.shown.single { it.kind == SectionKind.NAME }
            val line = library.items.getValue(name.itemId!!).line!!
            assertEquals(line.text + "\n" + line.ayah, name.text)
            assertTrue(name.text, line.ayah.startsWith("﴿") && line.ayah.endsWith("]"))
        }
    }

    @Test
    fun aScholarsWordsAppearOnlyWhenLinkedToTheSameNotificationAndNeverAlone() {
        val quotes = month.filter { s -> s.notice.sections.any { it.kind == SectionKind.QUOTE } }
        assertTrue(quotes.size > 100)
        for (s in quotes) {
            val items = s.notice.sections.map { library.items.getValue(it.itemId!!) }
            val quote = items.single { it.line!!.type == LineType.QUOTE }.line!!.quote!!
            val beside = items.filter { it.line!!.type in setOf(LineType.INTENTION, LineType.NAME, LineType.DHIKR) || it.id in quote.links }
            assertTrue(s.slot.key, beside.any { it.id in quote.links || ("dhikr" in quote.links && it.line!!.type == LineType.DHIKR) })
            assertTrue("who, where and about what", listOf(quote.by, quote.book, quote.page, quote.about).all { it.isNotBlank() })
        }
        // At the time of a prayer there is no dhikr section, so a quote about dhikr has nothing to stand beside.
        val general = library.items.values.filter { it.line?.quote?.links == setOf("dhikr") }.map { it.id }.toSet()
        assertFalse(month.any { s -> s.slot.moment in setOf(Moment.BEFORE, Moment.AT) && s.notice.sections.any { it.itemId in general } })
    }

    @Test
    fun aQuoteWithoutALinkIsNeverShown() {
        val unlinked = library.copy(items = library.items.mapValues { (_, i) ->
            i.copy(line = i.line?.let { l -> l.copy(quote = l.quote?.copy(links = emptySet())) })
        })
        assertFalse(send(5, unlinked).any { s -> s.notice.sections.any { it.kind == SectionKind.QUOTE } })
    }

    @Test
    fun theWholeTextFitsOnNewAndOldPhones() {
        for (room in listOf(AlertRoom.MODERN, AlertRoom.BEFORE_ANDROID_12)) for (s in send(20, room = room)) {
            val lines = s.notice.shown.sumOf { AlertText.linesOf(it.text, room.letters) } + s.notice.shown.size * AlertRoom.HEADING
            assertTrue("$lines of ${room.lines} at ${s.slot.key}", lines <= room.lines + 0.001)
            assertFalse("nothing is cut", s.notice.sections.any { "…" in it.text || "..." in it.text })
            // What did not fit is still in the reading window, whole.
            assertEquals(s.notice.shown, s.notice.sections.filter { it in s.notice.shown })
        }
    }

    @Test
    fun veryLargeTextStillGetsThreeWholeSections() {
        val huge = AlertRoom.of(sdk = 26, fontScale = 2f)
        for (s in send(3, room = huge)) assertEquals(3, s.notice.shown.size)
    }

    /** Dhuhr had the same intention on 23 and 24 December. */
    @Test
    fun aLineDoesNotComeBackWhileOthersOfItsGroupAreUnused() {
        for (s in month.filter { it.slot.moment != Moment.AT }) for (kind in listOf(SectionKind.INTENTION, SectionKind.BENEFIT)) {
            val id = s.notice.sections.single { it.kind == kind }.itemId!!
            val used = s.before.usedIn(NoticeComposer.groupKey(s.slot, kind))
            if (id !in used) continue
            val unused = NoticeComposer.candidates(library, s.slot, kind, s.day).map { it.id }.filter { it !in used }
            assertTrue("${s.slot.key} ${s.day}: $id came back before $unused", unused.isEmpty())
        }
        val dhuhr = month.filter { it.slot == NoticeSlot(Moment.BEFORE, "dhuhr") }.map { s -> s.notice.sections.first().itemId }
        assertEquals("ten days, ten intentions", 10, dhuhr.take(10).toSet().size)
    }

    @Test
    fun theNameBeforeThePrayerIsTheNameOfThatPrayer() {
        month.filter { it.slot.moment != Moment.AFTER }.zipWithNext().filter { (a, b) -> a.slot.moment == Moment.BEFORE && b.slot.moment == Moment.AT }.forEach { (a, b) ->
            assertEquals(a.notice.sections.single { it.kind == SectionKind.NAME }.itemId, b.notice.sections.single { it.kind == SectionKind.NAME }.itemId)
        }
    }

    /** «وأنت تصلي» was put before advice for daily life. */
    @Test
    fun whileYouPrayIsOnlyForALineAboutThePrayer() {
        val daily = listOf("name_asma_076", "name_asma_094", "name_asma_018")
        for (id in daily) assertEquals(id, null, library.items.getValue(id).line!!.prayerAdvice)
        val words = listOf("صلا", "صلّ", "تصلي", "ركع", "ركوع", "سجود", "سجد", "تسجد", "اسجد", "السجدتين", "تقرأ", "اقرأ", "قل ", "تقول", "قلت", "ادعُ", "الدعاء", "دعاءك", "جبهتك", "وقوفك", "قيامك", "الوتر", "تكبّر", "عبادته")
        for (item in library.items.values) item.line?.prayerAdvice?.let { a -> assertTrue("${item.title}: ${a.text}", words.any { it in a.text }) }
        for (s in month) s.notice.sections.filter { it.label == "وأنت تصلي" }.forEach { assertEquals(Moment.AT, s.slot.moment) }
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
    fun workIntentionsRestOnFridayAndSaturday() {
        val ids = month.filter { it.slot.moment == Moment.MORNING && java.time.LocalDate.ofEpochDay(it.day).dayOfWeek.value in 5..6 }
            .map { s -> library.items.getValue(s.notice.sections.first().itemId!!).category }
        assertTrue(ids.isNotEmpty() && "work_intentions" !in ids)
    }

    @Test
    fun aDayHasExactlyTwoPostsOutsideThePrayers() {
        assertEquals(2, DailyPost.entries.size)
        assertEquals(setOf(Moment.MORNING, Moment.EVENING), DailyPost.entries.map { it.moment }.toSet())
        assertEquals(2, day.count { it.prayer == null })
    }

    @Test
    fun theBundledLibraryHoldsEveryNameAndIntentionWithFixedNumbers() {
        assertEquals(99, library.byCategory("allah_names").size)
        assertEquals(69, listOf("prayer_intentions", "after_prayer_intentions", "work_intentions", "daily_intentions").sumOf { library.byCategory(it).size })
        val numbers = library.items.values.mapNotNull { it.line?.no }
        assertEquals(numbers.size, numbers.toSet().size)
        assertTrue(numbers.all { it > 0 })
    }

    @Test
    fun aClosedSectionLeavesTheOthersAndTwoClosedSectionsStillLeaveThree() {
        val order = NoticeLayout(mapOf("after" to listOf(SectionKind.NAME, SectionKind.INTENTION, SectionKind.BENEFIT), "after:dhuhr" to listOf(SectionKind.INTENTION, SectionKind.NAME, SectionKind.QUOTE)))
        val lib = library.copy(layout = order)
        val maghrib = send(3, lib, slots = listOf(NoticeSlot(Moment.AFTER, "maghrib"))).first().notice
        assertEquals(listOf(SectionKind.NAME, SectionKind.INTENTION, SectionKind.BENEFIT), maghrib.sections.map { it.kind })
        // Only two sections could be filled: the app falls back to its own order instead of sending two.
        val dhuhr = send(3, lib, slots = listOf(NoticeSlot(Moment.AFTER, "dhuhr"))).first().notice
        assertTrue(dhuhr.sections.size >= 3)
    }

    @Test
    fun aTextOfItsOwnTakesOneSectionAndTheReminderAlwaysStays() {
        val fixed = mapOf(
            SectionKind.INTENTION to NoticeComposer.Fixed("النية", "أصوم ابتغاء رضا الله وحده."),
            SectionKind.BENEFIT to NoticeComposer.Fixed("الفائدة", "«" + "كلمة ".repeat(20) + "»"),
            SectionKind.MOMENT to NoticeComposer.Fixed("صيام الغد", "بكرة الاثنين، تحب تصوم؟"),
        )
        for (room in listOf(AlertRoom.MODERN, AlertRoom.BEFORE_ANDROID_12)) {
            val r = NoticeComposer.compose(library, NoticeSlot(Moment.EVENING, tag = "fasting"), FIRST_DAY, NoticeHistory.EMPTY, room, fixed = fixed)
            assertNotNull(r)
            assertTrue(r!!.notice.shown.any { it.label == "صيام الغد" })
            assertTrue(r.notice.sections.size in 3..5 && r.notice.sections.any { it.kind == SectionKind.NAME })
        }
    }

    /** The same answer that the backend test writes: an edit, a line switched off, and a new order reach the text. */
    @Test
    fun whatTheDashboardPublishesReachesTheNotification() {
        val updates = LineUpdates.parse(file("../backend/tests/fixtures/lines_payload.json", "backend/tests/fixtures/lines_payload.json").readText())
        val merged = library.mergedWith(updates)
        val edited = merged.items.getValue("int_prayer_shukr").line!!
        assertEquals("انوِ بصلاتك شكر الله على نعمة واحدة تذكرها الآن.", edited.text)
        assertFalse(merged.items.getValue("pb_001_river").line!!.on)
        assertEquals("the number never changes", library.items.getValue("int_prayer_shukr").line!!.no, edited.no)
        val texts = send(20, merged).flatMap { s -> s.notice.sections.map { it.text } }
        assertTrue(edited.text in texts)
        assertFalse(library.items.getValue("pb_001_river").line!!.text in texts)
        assertFalse(library.items.getValue("int_prayer_shukr").line!!.text in texts)
        assertEquals(SectionKind.NAME, merged.layout.order(Moment.AFTER, "isha").first())
        assertEquals(SectionKind.INTENTION, merged.layout.order(Moment.AFTER, "fajr").first())
        assertTrue(runCatching { LineUpdates.parse("""{"schemaVersion":2,"items":[],"off":[]}""") }.isFailure)
        assertEquals("no answer yet: the bundled lines", library, library.mergedWith(null))
    }

    // ---- «مختصر» --------------------------------------------------------------------------------

    private fun one(slot: NoticeSlot, day: Long, history: NoticeHistory, form: NoticeForm, name: String? = null, fixed: Map<SectionKind, NoticeComposer.Fixed> = emptyMap()) =
        NoticeComposer.compose(library, slot, day, history, AlertRoom.MODERN, name, fixed, form)!!

    /** A month in one form, as [send] does for the full one. */
    private fun month(form: NoticeForm): List<Sent> {
        var history = NoticeHistory.EMPTY
        var name: String? = null
        return (FIRST_DAY until FIRST_DAY + 30).flatMap { d ->
            day.map { slot ->
                val r = one(slot, d, history, form, name.takeIf { slot.moment == Moment.AT })
                Sent(slot, d, r.notice, history).also { history = r.history; name = r.nameId.takeIf { slot.moment == Moment.BEFORE } }
            }
        }
    }

    @Test
    fun theShortFormIsAlwaysThreeRowsInOrderAndEachFitsOneRow() {
        for (s in month(NoticeForm.SHORT)) {
            val third = when (s.slot.moment) { Moment.MORNING -> "اليوم"; Moment.EVENING -> "الليلة"; else -> "الصلاة" }
            assertEquals("${s.slot.key} ${s.day}", listOf("النية", "الاسم", third), s.notice.short.map { it.label })
            for (row in s.notice.short) {
                assertTrue("${row.label}: ${row.text}", AlertText.fitsRow(row.label, row.text))
                assertFalse(row.text, "…" in row.text || "﴿" in row.text || "\n" in row.text)
            }
            assertTrue("the window keeps every section, the name with its ayah", s.notice.sections.size in 3..5 &&
                s.notice.sections.single { it.kind == SectionKind.NAME }.text.contains("﴿"))
        }
    }

    /** The rows are the chosen lines and nothing else, and the third is about this prayer. */
    @Test
    fun theShortRowsComeFromTheSectionsOfTheSameNotification() {
        for (s in month(NoticeForm.SHORT)) {
            val lines = s.notice.sections.map { library.items.getValue(it.itemId!!).line!! }
            val texts = lines.flatMap { l -> listOfNotNull(l.short, l.prayerAdvice?.short, l.lifeAdvice?.short.takeIf { s.slot.prayer == null }) }
            for (row in s.notice.short) assertTrue("${s.slot.key}: ${row.text}", row.text in texts)
            assertTrue(lines.all { it.type != LineType.QUOTE || it.short.isEmpty() })
        }
    }

    @Test
    fun bothFormsUseTheSameLinesAndTheSameHistory() {
        var same = 0
        for (s in month) {
            val name = s.notice.sections.single { it.kind == SectionKind.NAME }.itemId.takeIf { s.slot.moment == Moment.AT }
            val full = one(s.slot, s.day, s.before, NoticeForm.FULL, name)
            val short = one(s.slot, s.day, s.before, NoticeForm.SHORT, name)
            if (full.notice.short.isEmpty()) continue // a chosen line has no short text: only then the next one that has is taken
            same++
            assertEquals(full, short)
        }
        assertTrue("$same", same > 100)
    }

    @Test
    fun theShortFormDoesNotRepeatFromOneDayToTheNext() {
        for ((_, days) in month(NoticeForm.SHORT).groupBy { it.slot }) for ((a, b) in days.zipWithNext()) {
            assertFalse("${a.slot.key} ${a.day}", a.notice.short == b.notice.short)
            assertFalse("the intention of ${a.slot.key}", a.notice.short[0] == b.notice.short[0])
            if (a.slot.moment != Moment.AT) assertFalse("the name of ${a.slot.key}", a.notice.short[1] == b.notice.short[1])
        }
    }

    /** A short text is our own words, or the whole line, or our own title or step: never a piece of what is not ours. */
    @Test
    fun noAyahHadithOrScholarsWordsAreShortened() {
        val own = setOf("suggested_intention", "practical_advice")
        var checked = 0
        for (item in library.items.values) {
            val line = item.line?.takeIf { it.short.isNotEmpty() } ?: continue
            if (line.type == LineType.NAME) {
                val meaning = line.short.removePrefix(item.title + "، ")
                assertTrue(line.short, line.text.startsWith(item.title + " — " + meaning))
                assertTrue("a whole clause: ${line.short}", line.text.removePrefix(item.title + " — " + meaning).first() in "،؛.")
            } else if (item.contentType !in own) {
                checked++
                assertTrue("سطر ${line.no}: ${line.short}", line.short == line.text.trim().trimEnd('.') || line.short == item.title || line.short in item.action)
            } else {
                assertTrue("سطر ${line.no}: ${line.short}", line.text.startsWith(line.short) || line.short == item.title || line.short in item.action)
            }
        }
        assertTrue("$checked", checked > 30)
    }

    @Test
    fun theFastingQuestionStaysWholeInTheShortForm() {
        val question = "إحنا في العشر الأوائل من ذي الحجة، والعمل الصالح فيها له فضل كبير. تحب تصوم بكرة؟"
        val fixed = mapOf(
            SectionKind.INTENTION to NoticeComposer.Fixed("النية", "أصوم ابتغاء رضا الله وحده."),
            SectionKind.BENEFIT to NoticeComposer.Fixed("الفائدة", "«كلام»"), SectionKind.MOMENT to NoticeComposer.Fixed("صيام الغد", question),
        )
        val short = one(NoticeSlot(Moment.EVENING, tag = "fasting"), FIRST_DAY, NoticeHistory.EMPTY, NoticeForm.SHORT, fixed = fixed).notice.short
        assertEquals(listOf("النية", "الاسم", "صيام الغد"), short.map { it.label })
        assertEquals(question, short.last().text)
    }

    /** A morning post has its title above: the rows beside it are the intention, the name and one thing to do. */
    @Test
    fun aMorningPostKeepsThreeRows() {
        val fixed = mapOf(SectionKind.BENEFIT to NoticeComposer.Fixed("المنشور", "أول المنشور."))
        for (d in 0L until 20L) {
            val n = one(NoticeSlot(Moment.MORNING), FIRST_DAY + d, NoticeHistory.EMPTY, NoticeForm.SHORT, fixed = fixed).notice
            assertEquals(listOf("النية", "الاسم", "اليوم"), n.short.map { it.label })
            assertFalse(n.short.any { "المنشور" in it.text })
        }
    }

    @Test
    fun aLineThatLostItsShortTextFallsBackToTheFullForm() {
        val none = library.copy(items = library.items.mapValues { (_, i) -> i.copy(line = i.line?.copy(short = "")) })
        val n = NoticeComposer.compose(none, NoticeSlot(Moment.AT, "asr"), FIRST_DAY, NoticeHistory.EMPTY, AlertRoom.MODERN, form = NoticeForm.SHORT)!!.notice
        assertTrue(n.short.isEmpty() && n.shown.size >= 3)
        val long = library.copy(items = library.items.mapValues { (_, i) -> i.copy(line = i.line?.copy(short = "كلمة ".repeat(12).trim())) })
        assertTrue("too long for a row: never cut, never shown", NoticeComposer.compose(long, NoticeSlot(Moment.AT, "asr"), FIRST_DAY, NoticeHistory.EMPTY, AlertRoom.MODERN, form = NoticeForm.SHORT)!!.notice.short.isEmpty())
    }

    /** The owner's own example. */
    @Test
    fun theTwoCardsShowTheSameLines() {
        val n = NoticeSample.of(library)!!
        assertEquals(listOf("النية: انوِ المحافظة على العصر", "الاسم: الرزاق، كثير الرزق", "الصلاة: وجهك إلى الكعبة، وقلبك إلى رب الكعبة"), n.short.map { "${it.label}: ${it.text}" })
        assertEquals(listOf("النية", "الفائدة", "الاسم والآية"), n.sections.map { it.label })
        assertTrue("the ayah stays in the full card", n.sections.last().text.startsWith("الرزاق — ") && "﴿" in n.sections.last().text)
    }

    companion object {
        const val FIRST_DAY = 20_800L

        fun file(vararg paths: String): File = paths.map(::File).first { it.isFile }

        fun bundledLibrary(): WorshipLibrary =
            WorshipLibrary.parse(file("src/main/assets/worship/library.json", "app/src/main/assets/worship/library.json").readText())
    }
}
