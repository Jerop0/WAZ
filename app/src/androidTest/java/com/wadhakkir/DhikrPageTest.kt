package com.wadhakkir

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.wadhakkir.core.designsystem.theme.WaDhakkirTheme
import com.wadhakkir.feature.azkar.ui.AzkarReadActions
import com.wadhakkir.feature.azkar.ui.AzkarReadContent
import com.wadhakkir.feature.azkar.ui.AzkarReadState
import com.wadhakkir.feature.azkar.ui.ReadyDhikr
import com.wadhakkir.feature.azkar.domain.DhikrDisplay
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The page of a dhikr: a tap counts, a swipe moves, and the buttons do not count. */
@RunWith(AndroidJUnit4::class)
class DhikrPageTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun aTapCountsAndASwipeGoesToTheNextOrTheOneBefore() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as WaDhakkirApp
        val section = app.container.azkarRepository.section("evening")!!
        val dhikr = section.items.map { ReadyDhikr(it, DhikrDisplay.parts(it.text, it.count, emptyList()) { _, _ -> null }, null, null, emptyList()) }
        val did = mutableListOf<String>()
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                WaDhakkirTheme(darkTheme = false) {
                    AzkarReadContent(
                        AzkarReadState(section.title, dhikr, 1, mapOf(1 to 0)),
                        AzkarReadActions(onTap = { did += "tap" }, onNext = { did += "next" }, onPrevious = { did += "previous" }, onSize = { did += "size" }), hint = true,
                    )
                }
            }
        }
        rule.onNodeWithTag("dhikr_page").performClick()
        rule.onNodeWithTag("dhikr_ring").performClick()
        rule.onNodeWithTag("dhikr_page").performTouchInput { swipeRight() }
        rule.onNodeWithTag("dhikr_page").performTouchInput { swipeLeft() }
        rule.onNodeWithTag("dhikr_menu").performClick()
        rule.onNodeWithText("الذكر التالي").performClick()
        assertEquals(listOf("tap", "tap", "next", "previous", "next"), did)
        assertEquals(1, rule.onAllNodesWithTag("dhikr_hint", useUnmergedTree = true).fetchSemanticsNodes().size)
    }
}
