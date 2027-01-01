package com.wadhakkir

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.wadhakkir.core.designsystem.theme.WaDhakkirTheme
import com.wadhakkir.feature.alerts.SoundActions
import com.wadhakkir.feature.alerts.SoundPicker
import com.wadhakkir.feature.alerts.rememberSoundPreview
import com.wadhakkir.feature.prayer.data.AdhanPlayer
import com.wadhakkir.feature.prayer.data.AdhanPrefs
import com.wadhakkir.feature.prayer.data.Playable
import com.wadhakkir.feature.prayer.domain.AdhanSettings
import com.wadhakkir.feature.prayer.domain.AlertSound
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.prayer.domain.SoundChoice
import com.wadhakkir.feature.prayer.domain.SoundMoment
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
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
        prefs.clear()
    }

    @Test
    fun choicesPersistAndStayIndependentOfOtherReminders() = runBlocking {
        val container = (context as WaDhakkirApp).container
        val before = container.prayerLocationPrefs.location.first() to container.fastingRepository.settings()
        prefs.setEnabled(true)
        prefs.setSound(SoundMoment.AT, SoundChoice(AlertSound.QATRA))
        prefs.setPrayer(PrayerName.ASR, false)
        val reread = AdhanPrefs(context).settings.first()
        assertTrue(reread.enabled)
        assertEquals(AlertSound.QATRA, reread.at.sound)
        assertEquals("the other alert keeps its own", SoundChoice.SILENT, reread.before)
        assertEquals(PrayerName.entries.toSet() - PrayerName.ASR, reread.prayers)
        assertEquals(before, container.prayerLocationPrefs.location.first() to container.fastingRepository.settings())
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

    private fun <T> onMain(block: () -> T): T {
        var result: Result<T>? = null
        instrumentation.runOnMainSync { result = runCatching(block) }
        return result!!.getOrThrow()
    }

    @Test
    fun missingAndDamagedFilesAreReportedInsteadOfCrashing() {
        val player = onMain { AdhanPlayer(context, instrumentation.context.assets) }
        assertFalse(onMain { player.play(Playable.Asset("adhan/not_there.wav")) {} })
        assertFalse(onMain { player.play(Playable.Asset("adhan/damaged.wav")) {} })
        onMain { player.stop() }
    }

    @Test
    fun stopEndsPlaybackWithoutACallbackAndACompletedRecordingCallsBackOnce() {
        val player = onMain { AdhanPlayer(context, instrumentation.context.assets) }
        val afterStop = CountDownLatch(1)
        assertTrue(onMain { player.play(Playable.Asset("adhan/silence.wav")) { afterStop.countDown() } })
        onMain { player.stop(); player.stop() }
        assertFalse("stopped playback must not report completion", afterStop.await(2, TimeUnit.SECONDS))

        val completed = CountDownLatch(1)
        assertTrue(onMain { player.play(Playable.Asset("adhan/silence.wav")) { completed.countDown() } })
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
        val recording = prefs.catalog.recordingFor(prayer, SoundChoice(AlertSound.ADHAN))!!
        val player = onMain { AdhanPlayer(context) }
        val finished = CountDownLatch(1)
        assertTrue(onMain { player.play(Playable.Asset(recording.assetPath), 0.1f, rise = true) { finished.countDown() } })
        Thread.sleep(1_500)
        onMain { player.stop() }
        assertFalse("stopping is not a completion", finished.await(1, TimeUnit.SECONDS))
    }

    /** A shorter choice ends by itself in the pause, and tells it once. */
    @Test
    fun aShorterChoiceEndsAtItsPause() {
        val player = onMain { AdhanPlayer(context) }
        val finished = CountDownLatch(1)
        val from = System.currentTimeMillis()
        assertTrue(onMain { player.play(Playable.Asset("adhan/general_malmo.ogg", untilMs = 3_000), 0.1f) { finished.countDown() } })
        assertTrue("it ends", finished.await(30, TimeUnit.SECONDS))
        assertTrue("and not before its time", System.currentTimeMillis() - from >= 2_800)
        onMain { player.stop() }
    }

    @Test
    fun aVolumeKeyEndsTheAdhan() {
        val stopped = CountDownLatch(1)
        val keys = com.wadhakkir.feature.prayer.data.StopWithVolumeKeys(context) { stopped.countDown() }
        onMain { keys.listen() }
        val audio = context.getSystemService(android.media.AudioManager::class.java)
        val before = audio.getStreamVolume(android.media.AudioManager.STREAM_NOTIFICATION)
        // The phone needs a moment to know the new session, and the command is read to its end: a closed pipe may end it too early.
        var heard = false
        for (i in 1..5) {
            Thread.sleep(1_000)
            android.os.ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand("input keyevent KEYCODE_VOLUME_DOWN")).use { it.readBytes() }
            heard = stopped.await(3, TimeUnit.SECONDS)
            if (heard) break
        }
        onMain { keys.stop() }
        assertTrue("the key reaches the app", heard)
        assertEquals("and changes no volume", before, audio.getStreamVolume(android.media.AudioManager.STREAM_NOTIFICATION))
    }

    /** What is under the choice: «بدون صوت» first, and what a sound from the phone says before one is picked. */
    @Test
    fun theSoundListStartsSilentAndSaysWhenAPhoneSoundIsMissing() {
        var settings by mutableStateOf(AdhanSettings())
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                WaDhakkirTheme(darkTheme = false) {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        SoundPicker(settings.at, SoundMoment.AT, settings, prefs.catalog, rememberSoundPreview(), SoundActions({ settings = settings.copy(at = it) }))
                    }
                }
            }
        }
        rule.onNodeWithText("بدون صوت").assertIsSelected()
        rule.onNodeWithText("صوت من هاتفي").performScrollTo().performClick()
        rule.runOnIdle { assertEquals(AlertSound.DEVICE, settings.at.sound) }
        rule.onNodeWithTag("sound_problem").performScrollTo().assertExists()
        rule.onNodeWithText("نغمة هادئة").performScrollTo().performClick()
        rule.onNodeWithTag("tone_NOOR").performScrollTo().performClick()
        rule.runOnIdle { assertEquals(SoundChoice(AlertSound.NOOR), settings.at) }
    }
}
