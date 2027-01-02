package com.wadhakkir

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.wadhakkir.core.designsystem.theme.WaDhakkirTheme
import com.wadhakkir.feature.adhkar.data.TasbihStore
import com.wadhakkir.feature.adhkar.domain.Tasbih
import com.wadhakkir.feature.adhkar.ui.TasbihScreen
import com.wadhakkir.feature.adhkar.ui.TasbihViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The counter on the phone: what is pressed is counted once, kept, and added to the user's own dhikr of the same name. */
@RunWith(AndroidJUnit4::class)
class TasbihPageTest {
    @get:Rule
    val rule = createComposeRule()

    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as WaDhakkirApp
    private val dhikr = "ذكر الاختبار"
    private var before = Tasbih()

    @Before
    fun begin() {
        before = app.container.tasbih.state.value
        runBlocking { app.container.dhikrRepository.add(dhikr, 100) }
        app.container.tasbih.save(Tasbih(name = dhikr))
    }

    @After
    fun end() {
        runBlocking { own()?.let { app.container.dhikrRepository.delete(it.id) } }
        app.container.tasbih.save(before)
    }

    private suspend fun own() = app.container.dhikrRepository.getAll().lastOrNull { it.name == dhikr }

    @Test
    fun everyPressIsCountedOnceAndStays() {
        val vm = TasbihViewModel(app.container.dhikrRepository, app.container.tasbih)
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { WaDhakkirTheme(darkTheme = false) { TasbihScreen(vm, onBack = {}) } }
        }
        rule.waitUntil("the own adhkar are read", 10_000) { dhikr in vm.state.value.names && vm.state.value.names.size > Tasbih.NAMES.size }
        repeat(34) { rule.onNodeWithTag("tasbih_count").performClick() }
        rule.onNodeWithTag("tasbih_count").assertTextContains("٣٤").assertTextContains("الجولة ٢: ١ من ٣٣")
        rule.onNodeWithTag("tasbih_back").performClick()
        rule.onNodeWithTag("tasbih_count").assertTextContains("٣٣").assertTextContains("اكتملت الجولة ١")
        assertEquals("as after a restart", 33, TasbihStore(app).state.value.count)
        rule.waitUntil("the number of today in «أذكاري الخاصة»", 10_000) { runBlocking { own()?.progress } == 33 }
        rule.onNodeWithTag("tasbih_clear").performClick()
        rule.onNodeWithText("إلغاء").performClick()
        rule.onNodeWithTag("tasbih_count").assertTextContains("٣٣")
        rule.onNodeWithTag("tasbih_clear").performClick()
        rule.onNodeWithTag("tasbih_clear_yes").performClick()
        rule.onNodeWithTag("tasbih_count").assertTextContains("٠")
        rule.onNodeWithTag("tasbih_back").assertIsNotEnabled()
        assertEquals("the number of today is not taken away", 33, runBlocking { own()?.progress })
    }
}
