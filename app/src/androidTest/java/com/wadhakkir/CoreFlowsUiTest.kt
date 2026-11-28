package com.wadhakkir

import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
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
 * Sample text only. The flow tolerates an already-completed onboarding.
 */
@RunWith(AndroidJUnit4::class)
class CoreFlowsUiTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun exists(text: String) = rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    private fun waitFor(text: String, ms: Long = 15_000) = rule.waitUntil(ms) { exists(text) }

    @Test
    fun createGoal_createTask_changeTheme() {
        // Fresh install shows onboarding; skip it.
        rule.waitUntil(20_000) { exists("تخطٍّ الآن") || exists("السلام عليكم") }
        if (exists("تخطٍّ الآن")) rule.onNodeWithText("تخطٍّ الآن").performClick()
        waitFor("السلام عليكم")

        // 1. Create a goal in غايتي.
        rule.onAllNodesWithText("غايتي")[0].performClick()
        waitFor("هدف جديد")
        rule.onNodeWithText("هدف جديد").performClick()
        waitFor("حفظ")
        rule.onAllNodes(hasSetTextAction())[0].performTextInput("هدف تجريبي للاختبار")
        rule.onNodeWithText("حفظ").performScrollTo().performClick()
        waitFor("هدف تجريبي للاختبار") // back on the hub, persisted and listed

        // 2. Create a task for the selected day in وقتي.
        rule.onAllNodesWithText("وقتي")[0].performClick()
        waitFor("نشاط جديد")
        rule.onNodeWithText("نشاط جديد").performClick()
        waitFor("مهمة جديدة")
        rule.onAllNodes(hasSetTextAction())[0].performTextInput("مهمة تجريبية للاختبار")
        rule.onNodeWithText("حفظ").performScrollTo().performClick()
        waitFor("مهمة تجريبية للاختبار") // shown in the day view after saving

        // 3. Settings: switch to the dark theme; the choice is selected and persisted.
        rule.onAllNodesWithContentDescription("الإعدادات")[0].performClick()
        waitFor("المظهر")
        rule.onNodeWithText("داكن").performClick()
        rule.waitUntil(10_000) {
            runCatching { rule.onNodeWithText("داكن").assertIsSelected() }.isSuccess
        }
        rule.onNodeWithText("داكن").assertIsSelected()
    }
}
