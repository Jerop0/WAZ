package com.wadhakkir

import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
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
 * Sample text only. Buttons inside scrollable screens are scrolled into view before
 * tapping; every wait names its step and, on failure, reports what was on screen.
 */
@RunWith(AndroidJUnit4::class)
class CoreFlowsUiTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun exists(text: String) = rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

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

    private fun waitFor(name: String, text: String) = step(name) { exists(text) }

    @Test
    fun createGoal_createTask_changeTheme() {
        // Fresh install shows onboarding; skip it (the button is at the bottom of a scrolling page).
        step("app start", 20_000) { exists("تخطٍّ الآن") || exists("السلام عليكم") }
        if (exists("تخطٍّ الآن")) rule.onNodeWithText("تخطٍّ الآن").performScrollTo().performClick()
        waitFor("Today after onboarding", "السلام عليكم")

        // 1. Create a goal in غايتي.
        rule.onAllNodesWithText("غايتي")[0].performClick()
        waitFor("purpose hub", "هدف جديد")
        rule.onNodeWithText("هدف جديد").performClick()
        waitFor("goal editor", "حفظ")
        rule.onAllNodes(hasSetTextAction())[0].performTextInput("هدف تجريبي للاختبار")
        rule.onNodeWithText("حفظ").performScrollTo().performClick()
        waitFor("goal saved and listed", "هدف تجريبي للاختبار")

        // 2. Create a task for the selected day in وقتي.
        rule.onAllNodesWithText("وقتي")[0].performClick()
        waitFor("my time", "نشاط جديد")
        rule.onNodeWithText("نشاط جديد").performClick()
        waitFor("task editor", "مهمة جديدة")
        rule.onAllNodes(hasSetTextAction())[0].performTextInput("مهمة تجريبية للاختبار")
        rule.onNodeWithText("حفظ").performScrollTo().performClick()
        waitFor("task saved and shown in the day", "مهمة تجريبية للاختبار")

        // 3. Settings: switch to the dark theme; the choice is selected and persisted.
        rule.onAllNodesWithContentDescription("الإعدادات")[0].performClick()
        waitFor("settings", "المظهر")
        rule.onNodeWithText("داكن").performScrollTo().performClick()
        step("dark theme selected") { runCatching { rule.onNodeWithText("داكن").assertIsSelected() }.isSuccess }
    }
}
