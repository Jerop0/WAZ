package com.wadhakkir.share

import com.wadhakkir.core.notifications.AlertRoom
import com.wadhakkir.feature.azkar.data.AzkarItem
import com.wadhakkir.feature.azkar.data.AzkarJson
import com.wadhakkir.feature.content.data.Ayah
import com.wadhakkir.feature.content.data.ContentItemEntity
import com.wadhakkir.feature.content.data.LibraryPosts
import com.wadhakkir.feature.fasting.data.FastingGuide
import com.wadhakkir.feature.fasting.data.FastingSources
import com.wadhakkir.feature.hadith.data.HadithEntity
import com.wadhakkir.feature.hadith.domain.HadithProvenance
import com.wadhakkir.feature.notice.domain.NoticeComposer
import com.wadhakkir.feature.notice.domain.NoticeHistory
import com.wadhakkir.feature.notice.domain.NoticePage
import com.wadhakkir.feature.notice.domain.NoticeSlot
import com.wadhakkir.feature.notice.domain.PagePost
import com.wadhakkir.feature.notice.domain.PageSection
import com.wadhakkir.feature.share.domain.ShareText
import com.wadhakkir.feature.worship.domain.Moment
import com.wadhakkir.notice.NoticeComposerTest
import java.io.File
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** «نسخ» and «مشاركة»: the whole text of every kind of content, with its source, and nothing that is not for the reader. */
class ShareTextTest {
    private val main = listOf("src/main", "app/src/main").map(::File).first { it.isDirectory }
    private val library by lazy { NoticeComposerTest.bundledLibrary() }
    private val website = Regex("(?i)https?:|www\\.|\\.(com|net|org|info)\\b")
    private val lineNumber = Regex("سطر [0-9٠-٩]")

    private fun asset(path: String) = File(main, "assets/$path").readText()

    private fun check(name: String, shared: String, vararg whole: String) {
        for (text in whole) assertTrue("$name lost: $text", shared.contains(text))
        assertTrue(name, shared.endsWith("\n\nمن تطبيق وَذَكِّر"))
        assertTrue("$name has no source", shared.contains("المصدر: ") || shared.contains("المصادر:\n"))
        assertEquals(name, null, website.find(shared)?.value)
        assertEquals(name, null, lineNumber.find(shared)?.value)
    }

    @Test
    fun everyItemOfTheWorshipLibraryIsWhole() {
        for (item in library.items.values) {
            val sources = item.sources.map { it.citation }.toTypedArray()
            check(item.id, ShareText.worship(item), item.title, item.fullPost, item.arabicText, item.action, *sources)
        }
    }

    @Test
    fun aNameGoesWithItsAyah() {
        val names = library.byCategory("allah_names").filter { it.line?.on == true }
        assertTrue(names.size > 90)
        for (name in names) {
            val ayah = name.line!!.ayah.substringAfter('﴿').substringBefore('﴾')
            assertTrue(name.id, ayah.isNotBlank())
            check(name.id, ShareText.worship(name), ayah)
            val row = LibraryPosts.items(library).single { it.id == LibraryPosts.idOf(name.id) }
            check(name.id, ShareText.post(row, library), ayah, row.bodyAr!!)
        }
    }

    @Test
    fun aPostOfTheLibraryGetsTheSourceItsRowDoesNotHold() {
        for (row in LibraryPosts.items(library)) check(row.titleAr, ShareText.post(row, library), row.titleAr, row.bodyAr!!)
    }

    @Test
    fun aDashboardPostKeepsItsTextAndLosesOnlyAnAddress() {
        val row = ContentItemEntity(
            section = "POSTS", topicId = null, type = "ARTICLE", titleAr = "عنوان", bodyAr = "قال ﷺ: «الدِّينُ النَّصِيحَةُ»\n\nاقرأ أكثر: https://example.com/a?b=1\nوالسلام.",
            sourceAr = "صحيح مسلم", referenceAr = "55", gradeAr = "صحيح", remoteId = "x",
        )
        assertEquals(
            "عنوان\nقال ﷺ: «الدِّينُ النَّصِيحَةُ»\n\nاقرأ أكثر:\nوالسلام.\nالمصدر: صحيح مسلم — 55 — الدرجة: صحيح\n\nمن تطبيق وَذَكِّر",
            ShareText.post(row, library),
        )
        assertEquals("a post with a video only", "عنوان\n\nمن تطبيق وَذَكِّر", ShareText.post(row.copy(bodyAr = null, sourceAr = null, referenceAr = null, gradeAr = null), null))
    }

    @Test
    fun everyHadithHasItsBookItsNumberAndWhatIsKnownOfItsGrade() {
        val rows = JSONArray(asset("hadith/hadith.json"))
        assertTrue(rows.length() > 70)
        for (i in 0 until rows.length()) {
            val o = rows.getJSONObject(i)
            val h = HadithEntity(collectionAr = o.getString("collectionAr"), numberAr = o.getString("numberAr"), textAr = o.getString("textAr"))
            val shared = ShareText.hadith(h)
            check("${h.collectionAr} ${h.numberAr}", shared, h.textAr, "المصدر: ${h.collectionAr} (${h.numberAr}) — ")
            assertTrue(shared.contains(HadithProvenance.referenceLabel(h) ?: HadithProvenance.GRADE_UNVERIFIED))
        }
    }

    @Test
    fun everyDhikrIsWholeWithItsNumberInTheBook() {
        for (file in listOf("adhkar/adhkar.json", "adhkar/hisn_full.json")) {
            for (section in AzkarJson.parseSections(asset(file))) for (item in section.items) {
                check("${section.id} ${item.ref}", ShareText.dhikr(item, section.title, null, emptyList()), section.title, item.text, "حصن المسلم")
            }
        }
        val repeated = ShareText.dhikr(AzkarItem("سبحان الله", 33, ref = 5), null, null, emptyList())
        assertEquals("سبحان الله\n\nالتكرار: ٣٣\nالمصدر: حصن المسلم، الذكر رقم ٥ — لم يتم التحقق من الدرجة\n\nمن تطبيق وَذَكِّر", repeated)
    }

    @Test
    fun anAyahHasItsSurahAndNumber() {
        assertEquals("﴿قُلْ هُوَ ٱللَّهُ أَحَدٌ﴾\nالمصدر: سورة الإخلاص، الآية ١\n\nمن تطبيق وَذَكِّر", ShareText.ayah("قُلْ هُوَ ٱللَّهُ أَحَدٌ", "الإخلاص", 1))
        val today = Ayah(surahNumber = 112, surahNameAr = "الإخلاص", ayahStart = 1, textAr = "قُلْ هُوَ ٱللَّهُ أَحَدٌ")
        check("ayah of the day", ShareText.ayah(today), "﴿${today.textAr}﴾", "المصدر: سورة الإخلاص، الآية 1")
    }

    @Test
    fun everySecretRuleAndNarrationOfFastingHasItsEvidence() {
        val guide = FastingGuide.parse(asset("fasting/guide.json"))
        for (l in guide.secrets + guide.rules) check(l.titleAr, ShareText.lesson(l), l.titleAr, l.textAr, l.evidenceAr, l.citationAr)
        for (s in FastingSources.parse(asset("fasting/sources.json"))) check(s.id, ShareText.narration(s), s.quoteAr, s.citationAr)
    }

    @Test
    fun aNotificationIsSharedAsItWasShown() {
        val slots = listOf("fajr", "dhuhr", "asr", "maghrib", "isha").flatMap { p -> listOf(Moment.BEFORE, Moment.AT, Moment.AFTER).map { NoticeSlot(it, p) } } +
            NoticeSlot(Moment.MORNING) + NoticeSlot(Moment.EVENING)
        for (slot in slots) for (day in 0L until 20L) {
            val notice = NoticeComposer.compose(library, slot, NoticeComposerTest.FIRST_DAY + day, NoticeHistory.EMPTY, AlertRoom.MODERN)!!.notice
            val page = NoticePage.of(library, notice, "بعد صلاة المغرب", "٥:٢٠ م", emptyList())
            val shared = ShareText.notice(page)
            val parts = notice.sections.map { "\n\n${it.label}\n${it.text}" }
            check(slot.key, shared, *parts.toTypedArray())
            assertTrue(shared.startsWith("بعد صلاة المغرب\n\n"))
            assertEquals("the order stays", parts.map(shared::indexOf).sorted(), parts.map(shared::indexOf))
            for (s in page.sections) {
                check(slot.key, ShareText.section(s), s.text)
                for (source in s.post!!.sources) assertTrue(shared.contains(source))
            }
        }
    }

    /** The tray shows the opening of a long post; what is shared is the post. */
    @Test
    fun theMorningPostIsSharedWhole() {
        val body = "أول المنشور. ".repeat(40) + "آخره."
        val page = NoticePage(
            "عنوان المنشور", "٨:٠٠ ص", listOf(PageSection("المنشور", "أول المنشور…", 0, PagePost("p", "عنوان المنشور", body, listOf("ابن القيم، الفوائد (١)")))),
            emptyList(), emptyList(), "content/1",
        )
        check("morning", ShareText.notice(page), body, "ابن القيم، الفوائد (١)")
        assertFalse(ShareText.notice(page).contains("…"))
    }

    /** Goals, tasks, reflections, the user's own dhikr list and the Ramadan checklist never leave the phone from a button. */
    @Test
    fun theUsersOwnThingsHaveNoShareButton() {
        val features = File(main, "java/com/wadhakkir/feature")
        val own = listOf("purpose", "tasks", "accountability", "focus", "learning", "mytime", "availability", "adhkar", "protectedday")
            .flatMap { File(features, it).walkTopDown().filter { f -> f.extension == "kt" } } +
            File(features, "ramadan/ui/RamadanHub.kt") + File(features, "quran/ui/DailyQuranScreen.kt")
        assertTrue(own.size > 30)
        for (f in own) assertFalse(f.path, Regex("CopyShareRow|ShareText|TextSharing|ACTION_SEND").containsMatchIn(f.readText()))
    }
}
