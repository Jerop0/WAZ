package com.wadhakkir

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.wadhakkir.core.designsystem.theme.WaDhakkirTheme
import com.wadhakkir.feature.prayer.data.AdhanPlayer
import com.wadhakkir.feature.prayer.data.AdhanPrefs
import com.wadhakkir.feature.prayer.domain.AdhanCatalog
import com.wadhakkir.feature.prayer.domain.AdhanRecording
import com.wadhakkir.feature.prayer.domain.AdhanSettings
import com.wadhakkir.feature.prayer.domain.AdhanSound
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.prayer.ui.AdhanSettingsContent
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Adhan choices, player cleanup and scheduling on the real platform. Nothing here is audible. */
@RunWith(AndroidJUnit4::class)
class AdhanTest {
    @get:Rule
    val rule = createComposeRule()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val prefs get() = (context as WaDhakkirApp).container.adhanPrefs

    @After
    fun restoreDefaults() = runBlocking {
        prefs.setEnabled(false)
        prefs.setSound(AdhanSound.TONE)
        PrayerName.entries.forEach { prefs.setPrayer(it, true) }
    }

    @Test
    fun choicesPersistAndStayIndependentOfOtherReminders() = runBlocking {
        val container = (context as WaDhakkirApp).container
        val before = container.prayerLocationPrefs.location.first() to container.adhkarReminderPrefs.settings.first()
        prefs.setEnabled(true)
        prefs.setSound(AdhanSound.SILENT)
        prefs.setPrayer(PrayerName.ASR, false)
        val reread = AdhanPrefs(context).settings.first()
        assertTrue(reread.enabled)
        assertEquals(AdhanSound.SILENT, reread.sound)
        assertEquals(PrayerName.entries.toSet() - PrayerName.ASR, reread.prayers)
        assertEquals(before, container.prayerLocationPrefs.location.first() to container.adhkarReminderPrefs.settings.first())
    }

    @Test
    fun nothingIsScheduledWithoutConfiguredPrayerTimes() = runBlocking {
        val container = (context as WaDhakkirApp).container
        prefs.setEnabled(true)
        if (!container.prayerLocationPrefs.location.first().isConfigured) {
            assertNull(container.adhanScheduler.nextDue(System.currentTimeMillis()))
        }
        container.adhanScheduler.scheduleNext() // must be safe in every state
    }

    private fun recording(file: String) = AdhanRecording("t", "t", "adhan/$file", false, "test", "generated", "test only")

    private fun <T> onMain(block: () -> T): T {
        var result: Result<T>? = null
        instrumentation.runOnMainSync { result = runCatching(block) }
        return result!!.getOrThrow()
    }

    @Test
    fun missingAndDamagedFilesAreReportedInsteadOfCrashing() {
        val player = onMain { AdhanPlayer(context, instrumentation.context.assets) }
        assertFalse(onMain { player.play(recording("not_there.wav")) {} })
        assertFalse(onMain { player.play(recording("damaged.wav")) {} })
        onMain { player.stop() }
    }

    @Test
    fun stopEndsPlaybackWithoutACallbackAndACompletedRecordingCallsBackOnce() {
        val player = onMain { AdhanPlayer(context, instrumentation.context.assets) }
        val afterStop = CountDownLatch(1)
        assertTrue(onMain { player.play(recording("silence.wav")) { afterStop.countDown() } })
        onMain { player.stop(); player.stop() }
        assertFalse("stopped playback must not report completion", afterStop.await(2, TimeUnit.SECONDS))

        val completed = CountDownLatch(1)
        assertTrue(onMain { player.play(recording("silence.wav")) { completed.countDown() } })
        assertTrue("the one-second file completes", completed.await(15, TimeUnit.SECONDS))
        onMain { player.stop() }
    }

    /** The bundled Fajr recording decodes and starts on a real Android media stack, and stop releases it. */
    @Test
    fun theBundledFajrRecordingPlaysAndStops() {
        checkBundledPlayback(PrayerName.FAJR)
    }

    @Test
    fun generalAdhanPlaysAndStops() {
        checkBundledPlayback(PrayerName.DHUHR)
    }

    private fun checkBundledPlayback(prayer: PrayerName) {
        val recording = prefs.catalog.recordingFor(prayer, null)!!
        val player = onMain { AdhanPlayer(context) }
        val finished = CountDownLatch(1)
        assertTrue(onMain { player.play(recording) { finished.countDown() } })
        Thread.sleep(1_500)
        onMain { player.stop() }
        assertFalse("stopping is not a completion", finished.await(1, TimeUnit.SECONDS))
    }

    @Test
    fun settingsScreenIsHonestWhenNoRecordingOrAccessIsAvailable() {
        var settings by mutableStateOf(AdhanSettings())
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                WaDhakkirTheme(darkTheme = false) {
                    AdhanSettingsContent(
                        settings = settings,
                        catalog = AdhanCatalog(emptyList()),
                        notificationsAllowed = false,
                        exactAllowed = false,
                        previewing = null,
                        onEnabled = { settings = settings.copy(enabled = it) },
                        onPrayer = { p, on -> settings = settings.copy(prayers = if (on) settings.prayers + p else settings.prayers - p) },
                        onSound = { settings = settings.copy(sound = it) },
                        onRecording = {},
                        onPreviewTone = {},
                        onPreviewRecording = {},
                        onStopPreview = {},
                        onOpenNotificationSettings = {},
                        onOpenExactSettings = {},
                    )
                }
            }
        }
        rule.onAllNodesWithText("الصوت").fetchSemanticsNodes().let { assertTrue("hidden while off", it.isEmpty()) }
        rule.onNodeWithTag("adhan_enabled").performClick()
        rule.onNodeWithText("فتح إعدادات الإشعارات").assertExists()
        rule.onNodeWithText("فتح إعدادات التنبيهات الدقيقة").assertExists()
        rule.onNodeWithTag("adhan_FAJR").performScrollTo().performClick()
        rule.runOnIdle { assertFalse(PrayerName.FAJR in settings.prayers) }
        rule.onNodeWithText("أذان كامل").performScrollTo().assertIsNotEnabled()
        rule.onNodeWithText("لا يتوفر تسجيل أذان مرخّص في هذا الإصدار بعد.").assertExists()
        rule.onNodeWithText("إشعار صامت").performScrollTo().performClick()
        rule.runOnIdle { assertEquals(AdhanSound.SILENT, settings.sound) }
    }
}
