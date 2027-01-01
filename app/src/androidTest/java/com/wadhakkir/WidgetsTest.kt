package com.wadhakkir

import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.wadhakkir.core.designsystem.theme.WaDhakkirTheme
import com.wadhakkir.feature.hijri.data.PhoneWidget
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.today.domain.DayTime
import com.wadhakkir.feature.today.domain.NextTime
import com.wadhakkir.feature.today.domain.UpcomingPrayer
import com.wadhakkir.feature.widget.PhoneState
import com.wadhakkir.feature.widget.WidgetViews
import com.wadhakkir.feature.widget.WidgetsContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The widgets as Android itself inflates them, in both sizes, and the page that adds them. */
@RunWith(AndroidJUnit4::class)
class WidgetsTest {
    @get:Rule
    val rule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val times = mapOf(DayTime.FAJR to 321, DayTime.SUNRISE to 412, DayTime.DHUHR to 721, DayTime.ASR to 887, DayTime.MAGHRIB to 1025, DayTime.ISHA to 1109)
    private val dawn = PhoneState(
        20_819, "٢٣ رجب ١٤٤٨ هـ", "باقٍ على رمضان ٣٨ يومًا", "الحمد لله رب العالمين", "سبحان الله وبحمده", times = times, nowMinute = 373,
        next = NextTime(DayTime.SUNRISE, 412, 39, tomorrow = false, UpcomingPrayer(PrayerName.DHUHR, 721, 348, tomorrow = false)),
        nextAtMs = System.currentTimeMillis() + 39 * 60_000, done = setOf(PrayerName.FAJR),
    )

    private fun texts(v: View): List<String> = when {
        v.visibility != View.VISIBLE -> emptyList()
        v is TextView -> listOf(v.text.toString())
        v is ViewGroup -> (0 until v.childCount).flatMap { texts(v.getChildAt(it)) }
        else -> emptyList()
    }

    private fun drawn(widget: PhoneWidget, s: PhoneState, small: Boolean): List<String> {
        var out = emptyList<String>()
        rule.runOnUiThread { out = texts(WidgetViews.of(context, widget, s, small).apply(context, FrameLayout(context))) }
        return out
    }

    @Test
    fun everyWidgetIsDrawnInBothSizes() {
        drawn(PhoneWidget.NEXT, dawn, small = false).let { t ->
            assertTrue("$t", "الشروق ٦:٥٢" in t && "الصلاة القادمة: الظهر" in t && "٢٣ رجب ١٤٤٨ هـ · باقٍ على رمضان ٣٨ يومًا" in t && "الحمد لله رب العالمين" in t)
        }
        drawn(PhoneWidget.PRAYERS, dawn, small = false).let { t ->
            assertTrue("$t", "١ من ٥" in t && "الشروق" in t)
            assertEquals("only what was marked has a tick", 1, t.count { it == "✓" })
        }
        assertTrue("سبحان الله وبحمده" in drawn(PhoneWidget.DHIKR, dawn, small = true))
        PhoneWidget.entries.forEach { assertTrue(it.name, drawn(it, dawn, small = true).isNotEmpty()) }
        assertTrue("without a city", "٢٣ رجب ١٤٤٨ هـ" in drawn(PhoneWidget.NEXT, dawn.copy(next = null, times = emptyMap()), small = false))
    }

    @Test
    fun onePressAsksForAWidgetAndOnlyAPlacedOneIsCalledAdded() {
        val did = mutableListOf<String>()
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                WaDhakkirTheme(darkTheme = false) { WidgetsContent(setOf(PhoneWidget.PRAYERS), help = true, lockScreen = false, onAdd = { did += it.name }, onLockScreen = { did += "lock $it" }) }
            }
        }
        rule.onNodeWithTag("add_NEXT").performClick()
        rule.onNodeWithTag("lock_screen").performScrollTo().performClick()
        rule.onNodeWithTag("widget_help").performScrollTo().assertExists()
        assertEquals(listOf("NEXT", "lock true"), did)
        assertEquals(1, rule.onAllNodesWithTag("added_PRAYERS").fetchSemanticsNodes().size)
        assertEquals(0, rule.onAllNodesWithTag("add_PRAYERS").fetchSemanticsNodes().size)
    }
}
