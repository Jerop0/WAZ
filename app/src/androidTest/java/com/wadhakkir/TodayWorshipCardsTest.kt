package com.wadhakkir

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.wadhakkir.core.designsystem.theme.WaDhakkirTheme
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.quran.data.DailyQuranEntity
import com.wadhakkir.feature.today.IntentionPrompt
import com.wadhakkir.feature.today.IntentionTodayCard
import com.wadhakkir.feature.today.PrayerTodayCard
import com.wadhakkir.feature.today.TodayWorshipState
import com.wadhakkir.feature.today.WirdTodayCard
import com.wadhakkir.feature.today.domain.SectionProgress
import com.wadhakkir.feature.today.domain.UpcomingPrayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The worship cards of Today in every state, right to left and at 320 dp. */
@RunWith(AndroidJUnit4::class)
class TodayWorshipCardsTest {
    @get:Rule
    val rule = createComposeRule()

    private val opened = mutableListOf<String>()

    private fun show(state: TodayWorshipState, intention: IntentionPrompt? = null) = rule.setContent {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            WaDhakkirTheme(darkTheme = false) {
                Column(Modifier.width(320.dp).verticalScroll(rememberScrollState())) {
                    PrayerTodayCard(state, onToggle = { opened += it.name }, onOpenPrayer = { opened += "prayer" })
                    intention?.let { IntentionTodayCard(it) { id -> opened += "post $id" } }
                    WirdTodayCard(
                        state,
                        onReadQuran = { opened += "quran" },
                        onOpenQuranPlan = { opened += "plan" },
                        onOpenAdhkar = { opened += "adhkar $it" },
                        onOpenMyWird = { opened += "wird" },
                    )
                }
            }
        }
    }

    private fun count(text: String) = rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().size

    private val configured = TodayWorshipState(
        loading = false,
        locationConfigured = true,
        times = mapOf(PrayerName.FAJR to 310, PrayerName.DHUHR to 715, PrayerName.ASR to 880, PrayerName.MAGHRIB to 1017, PrayerName.ISHA to 1100),
        upcoming = UpcomingPrayer(PrayerName.ASR, 880, 125, tomorrow = false),
        prayersDone = setOf(PrayerName.FAJR),
        adhkar = SectionProgress("evening", "أذكار المساء", 4, 21),
    )

    @Test
    fun withoutACityThereIsASetupActionAndNoInventedTime() {
        show(TodayWorshipState(loading = false))
        assertEquals(0, count("متبقٍّ"))
        rule.onNodeWithText("ضبط المواقيت").performClick()
        assertEquals(listOf("prayer"), opened)
        // Tracking still works without prayer times.
        rule.onNodeWithTag("today_ISHA").assertIsOff().performClick()
        assertEquals("ISHA", opened.last())
    }

    @Test
    fun theNextPrayerIsShownAndOnlyTheUsersMarksAreChecked() {
        show(configured)
        assertEquals(1, count("متبقٍّ"))
        rule.onNodeWithTag("today_FAJR").assertIsOn()
        // Dhuhr has passed (the next one is Asr) and stays unmarked until the user taps it.
        rule.onNodeWithTag("today_DHUHR").assertIsOff()
    }

    @Test
    fun theFivePrayersRunRightToLeftAndFitANarrowPhone() {
        show(configured)
        val bounds = PrayerName.entries.map { rule.onNodeWithTag("today_${it.name}").getUnclippedBoundsInRoot() }
        bounds.zipWithNext().forEach { (first, second) -> assertTrue("$first before $second", first.left >= second.right) }
        assertTrue(bounds.all { it.left >= 0.dp && it.right <= rule.onNodeWithTag("today_prayer").getUnclippedBoundsInRoot().right })
        assertTrue("touch target", bounds.all { it.right - it.left >= 40.dp && it.bottom - it.top >= 48.dp })
    }

    @Test
    fun anEmptyWirdOffersSetupInsteadOfADefaultQuota() {
        show(configured.copy(adhkar = null))
        assertEquals(0, count("أُنجز"))
        rule.onNodeWithText("تحديد الورد").performScrollTo().performClick()
        rule.onNodeWithText("إضافة ذكر").performScrollTo().performClick()
        assertEquals(listOf("plan", "wird"), opened)
    }

    @Test
    fun partialProgressIsShownAndEveryPartOpensItsOwnScreen() {
        show(
            configured.copy(
                quran = DailyQuranEntity(dateEpochDay = 1, pagesRead = 2, targetPages = 5, updatedAtMs = 0),
                dhikrDone = 1, dhikrTotal = 3,
            ),
        )
        assertEquals(3, count("أُنجز")) // Quran pages, adhkar section, own adhkar
        rule.onNodeWithText("قراءة القرآن").performScrollTo().performClick()
        rule.onNodeWithText("تسجيل ما قرأت").performScrollTo().performClick()
        rule.onNodeWithText("فتح أذكار المساء").performScrollTo().performClick()
        rule.onNodeWithText("متابعة أذكاري").performScrollTo().performClick()
        assertEquals(listOf("quran", "plan", "adhkar evening", "wird"), opened)
    }

    @Test
    fun theIntentionIsLabelledEditorialAndOpensItsPost() {
        show(configured, IntentionPrompt("نية العمل", 1101L))
        assertEquals(1, count("تذكير تحريري، ليس قرآنًا ولا حديثًا."))
        rule.onNodeWithText("قراءة المزيد").performScrollTo().performClick()
        assertEquals(listOf("post 1101"), opened)
    }

    @Test
    fun theBuiltInIntentionHasNothingToOpen() {
        show(configured, IntentionPrompt("انوِ خيرًا", null))
        assertEquals(0, count("قراءة المزيد"))
    }
}
