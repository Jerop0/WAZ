package com.wadhakkir

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.wadhakkir.core.designsystem.theme.WaDhakkirTheme
import com.wadhakkir.feature.prayer.data.City
import com.wadhakkir.feature.prayer.data.PrayerLocation
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.prayer.domain.QuietAlert
import com.wadhakkir.feature.prayer.ui.EachPrayerCard
import com.wadhakkir.feature.prayer.ui.LocationChooser
import com.wadhakkir.feature.prayer.ui.PrayerActions
import com.wadhakkir.feature.prayer.ui.QuietAlertCard
import com.wadhakkir.feature.setup.SetupScreen
import com.wadhakkir.feature.setup.SetupStep
import com.wadhakkir.feature.setup.SetupViewModel
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The first-launch setup and the prayer settings cards on a real Compose runtime. No step here saves a
 * setting, so the other tests in the same install still start without a city.
 */
@RunWith(AndroidJUnit4::class)
class SetupScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val container get() = (ApplicationProvider.getApplicationContext<Context>() as WaDhakkirApp).container

    private fun show(content: @Composable () -> Unit) = rule.setContent {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            WaDhakkirTheme(darkTheme = false) { content() }
        }
    }

    @Test
    fun everyPageOpensInOrder() {
        val c = container
        val viewModel = SetupViewModel(
            c.appPrefs, c.prayerLocationPrefs, c.adhanPrefs, c.cityRepository, c.notificationCoordinator,
        )
        show { SetupScreen(viewModel, onDone = {}) }
        SetupStep.entries.dropLast(1).forEach { step ->
            rule.onNodeWithText(step.titleAr).assertIsDisplayed()
            rule.onNodeWithTag("setup_next").performClick()
        }
        rule.onNodeWithText(SetupStep.DONE.titleAr).assertIsDisplayed()
    }

    @Test
    fun aCityIsChosenByItsEnglishNameWithoutAPermission() {
        var picked: City? = null
        val cities = container.cityRepository.all()
        show {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                LocationChooser(PrayerLocation(), cities, onPick = { picked = it }, onDevice = {})
            }
        }
        rule.onNodeWithTag("location_manual").performClick()
        rule.onNodeWithTag("city_search").performTextInput("tanta")
        rule.onNodeWithText("طنطا، مصر").performClick()
        rule.runOnIdle { assertEquals("طنطا", picked?.nameAr) }
    }

    @Test
    fun onePrayerChangesOnlyItsOwnReminder() {
        val calls = mutableListOf<String>()
        val actions = PrayerActions(
            onBefore = { p, on -> calls.add("before $p $on") },
            onAfter = { p, on -> calls.add("after $p $on") },
        )
        show {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                EachPrayerCard(PrayerLocation(lat = 30.0, lon = 31.0, remindersEnabled = true), actions)
            }
        }
        rule.onNodeWithText(PrayerName.DHUHR.labelAr).performClick()
        rule.onNodeWithText("التذكير قبل الصلاة").performScrollTo().performClick()
        rule.runOnIdle { assertEquals(listOf("before DHUHR false"), calls) }
    }

    @Test
    fun theSilentPhoneChoiceIsExplainedAndSaved() {
        var chosen by mutableStateOf(QuietAlert.NONE)
        show { QuietAlertCard(chosen, onListen = {}, onSelect = { chosen = it }) }
        QuietAlert.entries.forEach { rule.onNodeWithText(it.aboutAr).assertIsDisplayed() }
        rule.onNodeWithTag("quiet_TONE").performClick()
        rule.runOnIdle { assertEquals(QuietAlert.TONE, chosen) }
    }
}
