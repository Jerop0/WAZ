package com.wadhakkir

import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * End-to-end on the real app (real Activity, database and navigation), run on an
 * emulator in CI: onboarding → create a goal → create a task in My Time → switch theme.
 *
 * Anchors use stable test tags or plain Arabic words (no diacritics), never
 * diacritic-heavy strings, which are brittle to match byte-for-byte. Sample text only.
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
    fun createGoal_createTask_changeTheme() {
        // Fresh install shows onboarding; skip it via its stable tag. Returning users land on Today.
        step("app start", 25_000) { tagExists("onboarding_skip") || textExists("السلام عليكم") }
        if (tagExists("onboarding_skip")) rule.onNodeWithTag("onboarding_skip").performScrollTo().performClick()
        step("Today after onboarding") { textExists("السلام عليكم") }

        // 1. Create a goal in غايتي (plain word, safe to match).
        rule.onAllNodesWithText("غايتي")[0].performClick()
        step("purpose hub") { textExists("هدف جديد") }
        rule.onNodeWithText("هدف جديد").performClick()
        step("goal editor") { textExists("حفظ") }
        rule.onAllNodes(hasSetTextAction())[0].performTextInput("هدف تجريبي للاختبار")
        rule.onNodeWithText("حفظ").performScrollTo().performClick()
        step("goal saved and listed") { textExists("هدف تجريبي للاختبار") }

        // 2. Create a task for the selected day in وقتي.
        rule.onAllNodesWithText("وقتي")[0].performClick()
        step("my time") { textExists("نشاط جديد") }
        rule.onNodeWithText("نشاط جديد").performClick()
        step("task editor") { textExists("مهمة جديدة") }
        rule.onAllNodes(hasSetTextAction())[0].performTextInput("مهمة تجريبية للاختبار")
        rule.onNodeWithText("حفظ").performScrollTo().performClick()
        step("task saved and shown in the day") { textExists("مهمة تجريبية للاختبار") }

        // 3. Settings: switch to the dark theme; the choice is selected and persisted.
        rule.onAllNodesWithContentDescription("الإعدادات")[0].performClick()
        step("settings") { textExists("المظهر") }
        rule.onNodeWithText("داكن").performScrollTo().performClick()
        step("dark theme selected") { runCatching { rule.onNodeWithText("داكن").assertIsSelected() }.isSuccess }
    }
}
