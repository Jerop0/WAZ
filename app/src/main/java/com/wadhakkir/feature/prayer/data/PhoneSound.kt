package com.wadhakkir.feature.prayer.data

import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.wadhakkir.core.notifications.AlertChannels
import com.wadhakkir.core.notifications.NotificationAccess
import com.wadhakkir.feature.prayer.domain.AlertSound
import com.wadhakkir.feature.prayer.domain.PhoneAlert
import com.wadhakkir.feature.prayer.domain.PrayerChannels
import com.wadhakkir.feature.prayer.domain.QuietAlert
import com.wadhakkir.feature.prayer.domain.QuietAlertPolicy
import com.wadhakkir.feature.prayer.domain.RingMode
import com.wadhakkir.feature.prayer.domain.SoundChoice
import com.wadhakkir.feature.prayer.domain.SoundMoment

/** Reads the phone's own sound mode and picks the channel of one prayer alert from it. Never changes that mode. */
object PhoneSound {
    private fun ringMode(context: Context): RingMode = when (context.getSystemService(AudioManager::class.java)?.ringerMode) {
        AudioManager.RINGER_MODE_SILENT -> RingMode.SILENT
        AudioManager.RINGER_MODE_VIBRATE -> RingMode.VIBRATE
        else -> RingMode.NORMAL
    }

    private fun doNotDisturb(context: Context): Boolean =
        when (context.getSystemService(NotificationManager::class.java)?.currentInterruptionFilter) {
            null, NotificationManager.INTERRUPTION_FILTER_ALL, NotificationManager.INTERRUPTION_FILTER_UNKNOWN -> false
            else -> true
        }

    fun isAudible(context: Context): Boolean = ringMode(context) == RingMode.NORMAL && !doNotDisturb(context)

    fun alert(context: Context, quiet: QuietAlert, sound: SoundChoice): PhoneAlert =
        QuietAlertPolicy.choose(quiet, ringMode(context), doNotDisturb(context), channelVibrates = sound.sound == AlertSound.VIBRATE)

    /** The loud channel can be switched off on its own in the phone's settings: the ordinary one is used then. */
    fun channel(context: Context, moment: SoundMoment, sound: SoundChoice, alert: PhoneAlert): String =
        PrayerChannels.id(moment, PrayerChannels.loudTone(sound), asAlarm = true)
            .takeIf { alert == PhoneAlert.ALARM_TONE && NotificationAccess.isChannelEnabled(context, it) }
            ?: PrayerChannels.id(moment, sound)

    /** Two short pulses, sent as an alarm: Android drops a notification's own vibration while the phone is silent. */
    fun vibrate(context: Context) {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        } ?: return
        val pulses = VibrationEffect.createWaveform(AlertChannels.PULSES, -1)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            vibrator.vibrate(pulses, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(pulses, AlertChannels.attributes(asAlarm = true))
        }
    }
}
