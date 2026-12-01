package com.wadhakkir

import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Startup + navigation smoke on the real app (real Activity, database, DataStore and
 * navigation), run on an emulator in CI. It verifies the app boots, onboarding can be
 * skipped, the mandatory daily ayah is on Today, and the V1 primary tabs (المنشورات, النية)
 * open. Create/persist flows are verified at the repository level (RoomRepositoryTest),
 * which is less brittle than driving multi-screen text entry.
 */
@RunWith(AndroidJUnit4::class)
class CoreFlowsUiTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun textExists(text: String) = rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    private fun tagExists(tag: String) = rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    private fun visibleTexts(): String {
        val out = ArrayList<String>()
        fun walk(n: SemanticsNode) {
            n.config.getOrNull(SemanticsProperties.Text)?.forEach { out += it.text }
            n.children.forEach(::walk)
        }
        walk(rule.onRoot(useUnmergedTree = true).fetchSemanticsNode())
        return out.distinct().take(40).joinToString(" | ")
    }

    private fun step(name: String, ms: Long = 15_000, condition: () -> Boolean) {
        try {
            rule.waitUntil(ms) { condition() }
        } catch (e: ComposeTimeoutException) {
            throw AssertionError("Step '$name' timed out after ${ms}ms. On screen: ${visibleTexts()}", e)
        }
    }

    @Test
    fun boots_skipsOnboarding_showsAyah_andOpensTabs() {
        step("app start", 25_000) { tagExists("intro_enter") || textExists("السلام عليكم") }
        // IntroScreen is a centered, non-scrolling Column, so the button is always on screen.
        // No performScrollTo() here — the node has no scrollable parent and it would throw.
        if (tagExists("intro_enter")) rule.onNodeWithTag("intro_enter").performClick()

        step("Today") { textExists("السلام عليكم") }
        step("daily ayah is present on Today") { textExists("آية اليوم") } // mandatory feature, on device

        // Posts tab: the "الكل" topic chip is always present even before content is added.
        rule.onAllNodesWithText("المنشورات")[0].performClick()
        step("Posts tab opens") { textExists("الكل") }

        // Intention tab: the permanent concept line is always rendered.
        rule.onAllNodesWithText("النية")[0].performClick()
        step("Intention tab opens") { textExists("حوّل كل عادة إلى عبادة بتغيير النية") }
    }
}
