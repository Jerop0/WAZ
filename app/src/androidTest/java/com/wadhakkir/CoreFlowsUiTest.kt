package com.wadhakkir

import android.Manifest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isOn
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Startup + navigation smoke on the real app (real Activity, database, DataStore and
 * navigation), run on an emulator in CI. It verifies the app boots, onboarding can be
 * skipped, the ayah of the day is on Today, and the pages of the bottom bar open. Create/persist flows are verified at the repository level (RoomRepositoryTest),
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

    private fun tap(tag: String) {
        step("«$tag» is there") { tagExists(tag) }
        rule.onNodeWithTag(tag).performClick()
    }

    @Test
    fun theFirstOpeningIsSkippedAndTheFivePagesOpen() {
        step("app start", 25_000) { tagExists("setup_skip") || tagExists("today_list") }
        if (tagExists("setup_skip")) {
            repeat(3) { n ->
                step("step ${n + 1}") { tagExists("setup_skip") }
                rule.onNodeWithTag("setup_skip").performClick()
                rule.waitForIdle()
            }
            tap("setup_next")
        }
        step("Today") { tagExists("today_list") }
        // No city yet: a way to choose one, and no invented time.
        step("the city is asked for") { tagExists("choose_city") && !tagExists("today_left") }
        step("the ayah of the day", 40_000) { tagExists("today_ayah") }
        rule.onNodeWithTag("today_wird").performScrollTo().assertExists()

        tap("tab_quran")
        step("the Quran opens", 40_000) { tagExists("quran_continue") && tagExists("quran_khatma") }
        tap("tab_posts")
        step("the posts open") { tagExists("posts") }
        tap("posts_search")
        step("the search of the posts") { tagExists("search_field") }
        tap("tab_ramadan")
        step("Ramadan opens") { tagExists("ramadan") }
        tap("tab_worship_hub")
        step("the worship page opens") { tagExists("worship_now") && tagExists("worship_marks") }
        // The mark of the page is the one of «زادي اليوم».
        rule.onNodeWithTag("mark_FAJR").performClick()
        step("الفجر is marked") { rule.onAllNodes(hasTestTag("mark_FAJR") and isOn()).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("door_provision").performScrollTo().performClick()
        step("and there too") { rule.onAllNodes(hasText("الفجر") and isOn()).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithContentDescription("رجوع").performClick()
        step("back on the worship page") { tagExists("door_hadith") }
        rule.onNodeWithTag("door_hadith").performScrollTo().performClick()
        step("a hadith is on the page", 25_000) { tagExists("hadith_text") }
        rule.onNodeWithContentDescription("رجوع").performClick()
        tap("tab_today")
        tap("open_settings")
        step("the settings open at once") { tagExists("settings") && tagExists("group_PRAYER") }
        rule.onNodeWithTag("row_theme").performScrollTo().assertExists()
        rule.onNodeWithTag("search_field").performScrollTo().performTextInput("داكن")
        step("the search finds the look") { tagExists("settings_found") && tagExists("row_theme") && !tagExists("row_city") }
        rule.onNodeWithTag("search_field").performTextClearance()
        rule.onNodeWithTag("search_field").performTextInput("أستخدم")
        step("and the guide") { tagExists("row_guide") }
        rule.onNodeWithTag("row_guide").performClick()
        step("the guide with its pictures") { tagExists("guide_CITY") }
    }
}
