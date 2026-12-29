package com.wadhakkir

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.wadhakkir.core.notifications.AlertChannel
import com.wadhakkir.core.notifications.AlertChannels
import com.wadhakkir.feature.prayer.domain.AdhanSettings
import com.wadhakkir.feature.prayer.domain.AlertSound
import com.wadhakkir.feature.prayer.domain.PrayerChannels
import com.wadhakkir.feature.prayer.domain.QuietAlert
import com.wadhakkir.feature.prayer.domain.SoundChoice
import com.wadhakkir.feature.prayer.domain.SoundMoment
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The channels as Android stores them, and the tone they point to. Nothing here is audible. */
@RunWith(AndroidJUnit4::class)
class AlertChannelsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val manager = context.getSystemService(NotificationManager::class.java)

    @After
    fun back() = AlertChannels.ensurePrayer(context, AdhanSettings(), QuietAlert.NONE)

    private fun prayerChannels() = manager.notificationChannels.map { it.id }.filter { it.startsWith(PrayerChannels.PREFIX_AT) || it.startsWith(PrayerChannels.PREFIX_BEFORE) }.toSet()

    @Test
    fun atTheStartThePrayersHaveTwoChannelsAndNeitherMakesASound() {
        AlertChannels.ensurePrayer(context, AdhanSettings(), QuietAlert.NONE)
        assertEquals(SoundMoment.entries.map { PrayerChannels.id(it, SoundChoice.SILENT) }.toSet(), prayerChannels())
        prayerChannels().forEach { assertNull(it, manager.getNotificationChannel(it).sound) }
    }

    /** Android keeps the sound of a channel for ever, so a new choice is a new channel and the old one goes. */
    @Test
    fun anotherSoundIsAnotherChannelAndTheOldOneIsDeleted() {
        for (sound in listOf(AlertSound.HUDOO, AlertSound.QATRA, AlertSound.NASEEM, AlertSound.NOOR, AlertSound.TAKBIR)) {
            val choice = SoundChoice(sound)
            AlertChannels.ensurePrayer(context, AdhanSettings(at = choice), QuietAlert.NONE)
            val at = PrayerChannels.id(SoundMoment.AT, choice)
            assertEquals(setOf(at, PrayerChannels.id(SoundMoment.BEFORE, SoundChoice.SILENT)), prayerChannels())
            assertEquals(AlertChannels.rawUri(context, choice.raw!!), manager.getNotificationChannel(at).sound)
            assertEquals(AudioAttributes.USAGE_NOTIFICATION, manager.getNotificationChannel(at).audioAttributes.usage)
        }
    }

    @Test
    fun onlyTheChoiceForASilentPhoneSoundsAsAnAlarm() {
        AlertChannels.ensurePrayer(context, AdhanSettings(at = SoundChoice(AlertSound.NOOR)), QuietAlert.TONE)
        val loud = manager.getNotificationChannel(PrayerChannels.id(SoundMoment.AT, SoundChoice(AlertSound.NOOR), asAlarm = true))
        assertEquals(AudioAttributes.USAGE_ALARM, loud.audioAttributes.usage)
    }

    @Test
    fun everyToneOpensByNameAndIsShort() {
        for (sound in AlertSound.CALM + AlertSound.TAKBIR) {
            val player = MediaPlayer.create(context, AlertChannels.rawUri(context, SoundChoice(sound).raw!!))
            assertNotNull("the address of ${sound.name} resolves", player)
            assertTrue("${sound.name}: ${player.duration} ms", player.duration in 500..15_000)
            player.release()
        }
    }

    @Test
    fun oldChannelsAreReplacedAndDisappear() {
        for (old in listOf("prayer_reminder", "worship_reminders", "focus_session", "daily_posts")) {
            manager.createNotificationChannel(NotificationChannel(old, "old", NotificationManager.IMPORTANCE_DEFAULT))
        }
        AlertChannels.ensure(context)
        AlertChannels.ensurePrayer(context, AdhanSettings(), QuietAlert.NONE)
        for (old in listOf("prayer_reminder", "worship_reminders", "focus_session", "daily_posts")) assertNull(old, manager.getNotificationChannel(old))
        AlertChannel.entries.forEach { assertNotNull(it.id, manager.getNotificationChannel(it.id)) }
    }
}
