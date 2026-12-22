package com.wadhakkir

import android.Manifest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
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
    // Pre-grant POST_NOTIFICATIONS (API 33+) BEFORE the activity launches, so the first-run
    // welcome card does not auto-open the system permission dialog. That dialog is a separate
    // system window that steals focus from the app and makes the tab clicks/text assertions below
    // time out. order = 0 makes this grant the outermost rule, applied before the compose rule
    // (order = 1) starts MainActivity. This mirrors a user who has allowed notifications.
    @get:Rule(order = 0)
    val permission: GrantPermissionRule =
        GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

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
        // The setup's buttons sit in a fixed bar below the scrolling page, so this one is always on screen.
        // No performScrollTo() here — the node has no scrollable parent and it would throw.
        if (tagExists("intro_enter")) rule.onNodeWithTag("intro_enter").performClick()

        step("Today") { textExists("السلام عليكم") }
        // Worship first: the prayer card leads, with a setup action because no city is chosen yet.
        step("prayer card leads Today") { tagExists("today_prayer") && textExists("ضبط المواقيت") }
        rule.onNodeWithTag("today_list").performScrollToNode(hasText("وردي اليوم"))
        rule.onNodeWithTag("today_list").performScrollToNode(hasText("تحديد الورد"))
        rule.onNodeWithText("تحديد الورد").performClick()
        step("the daily Quran screen opens from Today") { textExists("الهدف اليومي") }
        rule.onNodeWithContentDescription("رجوع").performClick()
        step("back on Today") { tagExists("today_list") }
        rule.onNodeWithTag("today_list").performScrollToNode(hasText("آية اليوم"))
        step("daily ayah is present on Today") { textExists("آية اليوم") } // mandatory feature, on device

        // Posts tab: one feed («كل المنشورات (N)» chip) with search, even before content is added.
        rule.onAllNodesWithText("المنشورات")[0].performClick()
        step("Posts tab opens") { rule.onAllNodesWithText("كل المنشورات", substring = true).fetchSemanticsNodes().isNotEmpty() }
        step("Format filters appear") { textExists("فيديو") && textExists("مقال") }
        rule.onAllNodesWithText("فيديو")[0].performClick()
        rule.onAllNodesWithText("مقال")[0].performClick()
        rule.onAllNodesWithText("الكل")[0].performClick()
        step("Posts search is present") { textExists("ابحث في العناوين والنصوص") }

        // The seasonal Ramadan tab (one route; its label follows the configured local dates).
        val ramadanLabel = if (textExists("رمضان")) "رمضان" else "الاستعداد لرمضان"
        rule.onAllNodesWithText(ramadanLabel)[0].performClick()
        step("Ramadan hub opens") { textExists("ماذا أعددت لرمضان؟") }
    }
}
