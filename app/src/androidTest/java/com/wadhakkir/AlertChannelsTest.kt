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
import com.wadhakkir.core.notifications.AlertTone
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

    @Test
    fun everyAudibleChannelUsesTheAppsToneAndOnlyTheChosenOneSoundsAsAnAlarm() {
        AlertChannels.ensure(context)
        for (channel in AlertChannel.entries.filter { it.tone != AlertTone.NONE }) {
            val saved = manager.getNotificationChannel(channel.id)
            assertEquals(channel.id, AlertChannels.tone(context), saved.sound)
            val usage = if (channel == AlertChannel.PRAYER_LOUD) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_NOTIFICATION
            assertEquals(channel.id, usage, saved.audioAttributes.usage)
        }
        assertEquals(setOf(AlertChannel.ADHAN_SILENT, AlertChannel.DAY), AlertChannel.entries.filter { it.tone == AlertTone.NONE }.toSet())
        assertNull(manager.getNotificationChannel(AlertChannel.ADHAN_SILENT.id).sound)
        assertNull(manager.getNotificationChannel(AlertChannel.DAY.id).sound)
    }

    @Test
    fun theToneOpensByNameAndLastsBetweenOneAndTwoSeconds() {
        val player = MediaPlayer.create(context, AlertChannels.tone(context))
        assertNotNull("the address of the channel resolves", player)
        assertTrue("${player.duration} ms", player.duration in 1_000..2_000)
        player.release()
    }

    @Test
    fun oldChannelsAreReplacedAndDisappear() {
        manager.createNotificationChannel(NotificationChannel("prayer_reminder", "old", NotificationManager.IMPORTANCE_HIGH))
        manager.createNotificationChannel(NotificationChannel("worship_reminders", "old", NotificationManager.IMPORTANCE_DEFAULT))
        AlertChannels.ensure(context)
        assertNull(manager.getNotificationChannel("prayer_reminder"))
        assertNull(manager.getNotificationChannel("worship_reminders"))
        assertNotNull(manager.getNotificationChannel(AlertChannel.PRAYER.id))
    }
}
