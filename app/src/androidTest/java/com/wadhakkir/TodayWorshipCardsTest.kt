package com.wadhakkir

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.wadhakkir.core.designsystem.theme.WaDhakkirTheme
import com.wadhakkir.feature.content.data.Ayah
import com.wadhakkir.feature.content.data.DayAyah
import com.wadhakkir.feature.hadith.data.HadithEntity
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.ramadan.domain.RamadanDeed
import com.wadhakkir.feature.ramadan.domain.RamadanPhase
import com.wadhakkir.feature.ramadan.domain.RamadanRegion
import com.wadhakkir.feature.ramadan.domain.RamadanSeason
import com.wadhakkir.feature.ramadan.ui.RamadanActions
import com.wadhakkir.feature.ramadan.ui.RamadanHubContent
import com.wadhakkir.feature.ramadan.ui.RamadanHubState
import com.wadhakkir.feature.today.IntentionPrompt
import com.wadhakkir.feature.today.TodayActions
import com.wadhakkir.feature.today.TodayContent
import com.wadhakkir.feature.today.TodayState
import com.wadhakkir.feature.today.domain.DayTime
import com.wadhakkir.feature.today.domain.NextTime
import com.wadhakkir.feature.today.domain.UpcomingPrayer
import com.wadhakkir.feature.today.domain.Wird
import com.wadhakkir.feature.today.domain.WirdPart
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The first page in every state, right to left and at 320 dp, and the Ramadan page before, during and after the month. */
@RunWith(AndroidJUnit4::class)
class TodayWorshipCardsTest {
    @get:Rule
    val rule = createComposeRule()

    private val opened = mutableListOf<String>()

    private fun page(content: @Composable () -> Unit) = rule.setContent {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            WaDhakkirTheme(darkTheme = false) { Box(Modifier.width(320.dp)) { content() } }
        }
    }

    private fun show(state: TodayState) = page {
        TodayContent(
            state,
            TodayActions(
                onPrayer = { opened += "prayer" }, onIntention = { opened += "post $it" }, onWird = { opened += "wird $it" },
                onAyah = { s, a -> opened += "ayah $s:$a" }, onHadith = { opened += "hadith $it" },
            ),
        )
    }

    private val times = mapOf(PrayerName.FAJR to 310, PrayerName.DHUHR to 715, PrayerName.ASR to 880, PrayerName.MAGHRIB to 1017, PrayerName.ISHA to 1100)
    private val configured = TodayState(
        loading = false, dateAr = "الخميس ٢٤ ديسمبر", hijriAr = "١٥ رجب ١٤٤٨", locationConfigured = true, times = DayTime.of(times, 412),
        next = NextTime(DayTime.ASR, 880, 125, tomorrow = false, UpcomingPrayer(PrayerName.ASR, 880, 125, tomorrow = false)), marked = 3,
        intention = IntentionPrompt("انوِ خيرًا", null),
        ayah = DayAyah(Ayah(112, "الإخلاص", 1), listOf(1 to "قُلۡ هُوَ ٱللَّهُ أَحَدٌ")),
        hadith = HadithEntity(id = 8001, collectionAr = "صحيح البخاري", numberAr = "1", textAr = "نص الحديث", narratorAr = "عمر بن الخطاب"),
    )

    @Test
    fun withoutACityThereIsOneActionAndNoInventedTime() {
        show(configured.copy(locationConfigured = false, times = emptyMap(), next = null))
        assertEquals(0, rule.onAllNodesWithTag("today_left").fetchSemanticsNodes().size)
        rule.onNodeWithTag("choose_city").performClick()
        assertEquals(listOf("prayer"), opened)
    }

    @Test
    fun theNextPrayerAndTheTimeLeftAreWrittenInWords() {
        show(configured)
        rule.onNodeWithTag("today_left", useUnmergedTree = true).assertTextEquals("باقٍ ساعتان و٥ دقائق")
        assertEquals("the prayer after it is said only at sunrise", 0, rule.onAllNodesWithTag("today_next_prayer", useUnmergedTree = true).fetchSemanticsNodes().size)
    }

    @Test
    fun afterFajrTheNextIsSunriseAndThePrayerStandsUnderIt() {
        show(configured.copy(next = NextTime(DayTime.SUNRISE, 412, 39, tomorrow = false, UpcomingPrayer(PrayerName.DHUHR, 715, 342, tomorrow = false))))
        rule.onNodeWithTag("today_next", useUnmergedTree = true).assertTextEquals("الشروق")
        rule.onNodeWithTag("today_left", useUnmergedTree = true).assertTextEquals("باقٍ ٣٩ دقيقة")
        rule.onNodeWithTag("today_next_prayer", useUnmergedTree = true).assertTextEquals("الصلاة القادمة: الظهر، ١١:٥٥")
    }

    @Test
    fun theMarksOfTheDayAndRamadanOpenTheirPages() {
        page { TodayContent(configured, TodayActions(onProvision = { opened += "zad" }, onRamadan = { opened += "ramadan" }), countdown = "باقٍ على رمضان ٣٨ يومًا") }
        rule.onNodeWithText("صلاتك وأذكارك ووردك · ٣ من ١٠", useUnmergedTree = true).assertExists()
        rule.onNodeWithTag("today_provision").performScrollTo().performClick()
        rule.onNodeWithTag("today_ramadan").performScrollTo().performClick()
        assertEquals(listOf("zad", "ramadan"), opened)
    }

    @Test
    fun theSixTimesRunRightToLeftAndFitANarrowPhone() {
        show(configured)
        val bounds = DayTime.entries.map { rule.onNodeWithTag("today_${it.name}", useUnmergedTree = true).getUnclippedBoundsInRoot() }
        bounds.zipWithNext().forEach { (first, second) -> assertTrue("$first before $second", first.left >= second.right - 1.dp) }
        assertTrue(bounds.all { it.left >= 0.dp && it.right <= 321.dp })
    }

    @Test
    fun theWirdHasOneButtonForWhatIsLeft() {
        show(configured.copy(wird = Wird(setOf(WirdPart.MORNING), WirdPart.QURAN), wirdTitle = "سورة النور", wirdDetail = "الصفحة ٣٥٠ · بقيت صفحتان"))
        rule.onNodeWithTag("read_wird").performScrollTo().performClick()
        assertEquals(listOf("wird QURAN"), opened)
        assertEquals(1, rule.onAllNodesWithText("١ من ٤").fetchSemanticsNodes().size)
    }

    @Test
    fun theAyahAndTheHadithAreTwoCardsWithTheirActions() {
        show(configured)
        rule.onNodeWithTag("open_ayah").performScrollTo().performClick()
        rule.onNodeWithTag("open_hadith").performScrollTo().performClick()
        for (action in listOf("copy_text", "share_text", "save_mark")) assertEquals(action, 2, rule.onAllNodesWithTag(action).fetchSemanticsNodes().size)
        assertEquals(listOf("ayah 112:1", "hadith 8001"), opened)
    }

    @Test
    fun theIntentionOpensItsPostAndTheBuiltInOneOpensNothing() {
        var state by mutableStateOf(configured)
        page { TodayContent(state, TodayActions(onIntention = { opened += "post $it" })) }
        rule.onNodeWithText("انوِ خيرًا").performScrollTo().performClick()
        rule.runOnIdle { state = configured.copy(intention = IntentionPrompt("نية العمل", 1101L)) }
        rule.onNodeWithText("نية العمل").performScrollTo().performClick()
        assertEquals(listOf("post 1101"), opened)
    }

    // ---- رمضان ---------------------------------------------------------------------------------------------------

    private val season = RamadanSeason(1448, LocalDate.of(2027, 2, 8), LocalDate.of(2027, 3, 9), confirmed = true)
    private val region = RamadanRegion("EG", "مصر", "Africa/Cairo", "دار الإفتاء المصرية", null, listOf(season))
    private val ramadan = RamadanHubState(region = region, times = times, tomorrow = times, nowMinute = 900, today = 100, secrets = 8, rules = 9, loading = false)
    private fun ramadan(state: RamadanHubState, actions: RamadanActions = RamadanActions()) = page { RamadanHubContent(state, actions) }
    private fun exists(tag: String) = rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun beforeRamadanTheDaysLeftAndThePlan() {
        ramadan(ramadan.copy(phase = RamadanPhase.Preparing(season.copy(confirmed = false), 46)))
        rule.onNodeWithText("٤٦", substring = true, useUnmergedTree = true).assertExists()
        rule.onNodeWithText("· موعد متوقع", substring = true, useUnmergedTree = true).assertExists()
        rule.onNodeWithText("أضف خطوة").performScrollTo().assertExists()
        assertFalse(exists("ramadan_count") || exists("ramadan_closing"))
    }

    @Test
    fun duringRamadanTheTimeToIftarAndTheMarksOfTheDay() {
        val marked = mutableListOf<RamadanDeed>()
        ramadan(ramadan.copy(phase = RamadanPhase.Active(season, 12), deeds = mapOf(99L to setOf(RamadanDeed.PRAYERS))), RamadanActions(onDeed = { d, _ -> marked += d }))
        rule.onNodeWithText("اليوم ١٢ من رمضان").assertExists()
        rule.onNodeWithText("الإفطار بعد", useUnmergedTree = true).assertExists()
        rule.onNodeWithText("وردي: الجزء الثاني عشر").performScrollTo().assertExists()
        // Yesterday's mark is not today's.
        rule.onNodeWithText("الصلوات في وقتها").performScrollTo().assertIsOff().performClick()
        assertEquals(listOf(RamadanDeed.PRAYERS), marked)
        assertFalse(exists("last_ten"))
    }

    @Test
    fun theLastTenNightsHaveAHeadingOfTheirOwn() {
        ramadan(ramadan.copy(phase = RamadanPhase.Active(season, 22), nowMinute = 1100))
        rule.onNodeWithTag("last_ten").assertTextEquals("العشر الأواخر · ليلة ٢٣")
        rule.onNodeWithText("ينتهي السحور بعد", useUnmergedTree = true).assertExists()
    }

    @Test
    fun afterRamadanAShortClosingWithoutAScore() {
        val day = season.start.toEpochDay()
        ramadan(ramadan.copy(phase = RamadanPhase.After(season), deeds = (day until day + 12).associateWith { setOf(RamadanDeed.TARAWIH) }))
        assertTrue(exists("ramadan_closing"))
        rule.onNodeWithText("التراويح في ١٢ يومًا").assertExists()
        assertEquals(0, rule.onAllNodesWithText("صدقة اليوم", substring = true).fetchSemanticsNodes().size)
    }
}
