package com.wadhakkir

import androidx.compose.ui.test.performScrollTo
import com.wadhakkir.feature.notice.domain.NoticeForm
import android.Manifest
import android.content.Context
import android.os.Build
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.wadhakkir.feature.hijri.data.DaySettings
import com.wadhakkir.feature.prayer.data.City
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.setup.SetupStep
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The path of a real first user, which 1.0.0 broke on Android 13 and older: a city is known, the setup is
 * finished with its usual alerts on, and the app is closed and opened again. CI also runs this class on an
 * older Android version, because a call that only newer versions have fails nowhere else.
 */
@RunWith(AndroidJUnit4::class)
class ReopenAfterSetupTest {
    @get:Rule
    val rule = createEmptyComposeRule()

    private val container get() = (ApplicationProvider.getApplicationContext<Context>() as WaDhakkirApp).container

    @Before
    fun firstLaunchWithACity() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val run = InstrumentationRegistry.getInstrumentation()
            run.uiAutomation.grantRuntimePermission(run.targetContext.packageName, Manifest.permission.POST_NOTIFICATIONS)
        }
        reset()
        runBlocking { container.prayerLocationPrefs.setCity(City("القاهرة", "مصر", 30.0444, 31.2357)) }
    }

    /** Leaves the install as a new user has it: the other tests start without a city. */
    @After
    fun reset(): Unit = runBlocking {
        container.appPrefs.setOnboardingCompleted(false)
        container.appPrefs.setNotificationWelcomeSeen(false)
        container.appPrefs.setNoticeForm(NoticeForm.FULL)
        container.prayerLocationPrefs.clear()
        container.adhanPrefs.clear()
        container.dayDisplay.update(DaySettings())
        container.reminderRepository.updateSettings { it.copy(enabled = false) }
    }

    /** What is left until the next time stands on اليوم only when the times are known. */
    private fun waitForToday() = rule.waitUntil(25_000) { rule.onAllNodesWithTag("today_left", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }

    private fun waitForText(text: String) = rule.waitUntil(25_000) { rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    @Test
    fun theAppOpensAgainAfterTheWholeSetup() {
        ActivityScenario.launch(MainActivity::class.java).use {
            SetupStep.entries.forEach { step ->
                waitForText(step.titleAr)
                if (step == SetupStep.ALERTS) {
                    rule.onNodeWithText("القصير").performScrollTo().performClick()
                    rule.waitUntil(10_000) { runBlocking { container.appPrefs.settings.first().noticeForm == NoticeForm.SHORT } }
                }
                rule.onNodeWithTag("setup_next").performClick()
            }
            waitForToday() // with this city's prayer times
        }
        repeat(2) {
            ActivityScenario.launch(MainActivity::class.java).use {
                waitForToday()
                assertTrue(rule.onAllNodesWithTag("setup_next").fetchSemanticsNodes().isEmpty())
            }
        }
    }

    @Test
    fun everyAlarmIsArmedOnThisAndroidVersion(): Unit = runBlocking {
        container.prayerLocationPrefs.setBefore(PrayerName.entries.toSet())
        container.adhanPrefs.setPrayers(PrayerName.entries.toSet())
        container.dayDisplay.update(DaySettings(lockScreen = true))
        assertNotNull(container.prayerReminderScheduler.nextReminderMs(System.currentTimeMillis()))
        assertNotNull(container.adhanScheduler.nextDue(System.currentTimeMillis()))
        container.notificationCoordinator.reconcile()
        assertTrue("sunrise and the night follow «معتاد»", com.wadhakkir.feature.reminder.data.ReminderAlarmScheduler(ApplicationProvider.getApplicationContext()).chosen().size == 2)
    }
}
