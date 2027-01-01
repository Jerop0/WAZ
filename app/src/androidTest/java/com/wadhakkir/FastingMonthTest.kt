package com.wadhakkir

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertContentDescriptionContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.wadhakkir.core.designsystem.theme.WaDhakkirTheme
import com.wadhakkir.core.time.HijriDates
import com.wadhakkir.feature.fasting.domain.FastingAnswers
import com.wadhakkir.feature.fasting.domain.FastingCalendar
import com.wadhakkir.feature.fasting.domain.HijriDay
import com.wadhakkir.feature.fasting.ui.FastingDayCard
import com.wadhakkir.feature.fasting.ui.FastingMonthCard
import com.wadhakkir.feature.fasting.ui.FastingMonthState
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The calendar of fasting: رجب ١٤٤٨ as on the approved picture, on a narrow phone. */
@RunWith(AndroidJUnit4::class)
class FastingMonthTest {
    @get:Rule
    val rule = createComposeRule()

    private val today = LocalDate.of(2026, 12, 31)
    private val grid = HijriDates.month(1448, 7, 0, today)
    private val days = grid.days.map { FastingCalendar.day(it.gregorian, HijriDay(1448, 7, it.hijriDay), emptyList()) }

    @Test
    fun aTouchSaysWhyAndOffersBothButtons() {
        var state by mutableStateOf(FastingMonthState(grid, days, FastingAnswers(), days[21], today.toEpochDay()))
        val asked = mutableListOf<String>()
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                WaDhakkirTheme(darkTheme = false) {
                    Column(Modifier.width(320.dp).verticalScroll(rememberScrollState())) {
                        FastingMonthCard(state, {}) { date -> state = state.copy(chosen = days.first { it.date == date }) }
                        FastingDayCard(state, null, { d, on -> asked += "fast $d $on" }, { d, on -> asked += "remind $d $on" })
                    }
                }
            }
        }
        rule.onNodeWithTag("fasting_month_name").assertTextEquals("رجب ١٤٤٨")
        rule.onNodeWithTag("fasting_day_22").assertContentDescriptionContains("اليوم", substring = true)
        rule.onNodeWithTag("fasting_day_29").performScrollTo().performClick()
        rule.onNodeWithTag("fasting_why").performScrollTo().assertTextEquals("يوم خميس، يُستحب صيامه.")
        rule.onNodeWithTag("fasting_intend").performScrollTo().performClick()
        rule.onNodeWithTag("fasting_remind").performScrollTo().performClick()
        assertEquals(listOf("fast 2027-01-07 true", "remind 2027-01-07 true"), asked)
        rule.onNodeWithTag("fasting_day_13").performScrollTo().performClick()
        assertEquals("a day that has passed offers nothing", 0, rule.onAllNodesWithTag("fasting_intend").fetchSemanticsNodes().size)
    }
}
