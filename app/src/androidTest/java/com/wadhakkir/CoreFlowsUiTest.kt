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
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Startup + navigation smoke on the real app (real Activity, database, DataStore and
 * navigation), run on an emulator in CI. It verifies the app boots, onboarding can be
 * skipped, the mandatory daily ayah is on Today, and the core tabs (التركيز, غايتي)
 * open. Create/persist flows are verified at the repository level (RoomRepositoryTest),
 * which is less brittle than driving multi-screen text entry.
 *
 * Anchors are stable test tags or plain Arabic words, never diacritic-heavy strings.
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
    fun boots_skipsOnboarding_showsAyah_andOpensCoreTabs() {
        step("app start", 25_000) { tagExists("onboarding_skip") || textExists("السلام عليكم") }
        if (tagExists("onboarding_skip")) rule.onNodeWithTag("onboarding_skip").performScrollTo().performClick()

        step("Today") { textExists("السلام عليكم") }
        step("daily ayah is present on Today") { textExists("آية اليوم") } // mandatory feature, on device

        rule.onAllNodesWithText("التركيز")[0].performClick()
        step("Focus tab opens") { textExists("وقت التركيز") || textExists("جلسة تركيز") }

        rule.onAllNodesWithText("غايتي")[0].performClick()
        // Anchor on a plain Text node near the top of the hub (the reflect card, always
        // present), not the FAB label — the merged semantics tree does not expose the FAB
        // text — and not "أهدافي", which sits lower and can be below the fold.
        step("Purpose tab opens") { textExists("لماذا أنا هنا؟") || textExists("أهدافي") }
    }
}
