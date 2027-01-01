package com.wadhakkir.feature.prayer.data

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.wadhakkir.WaDhakkirApp
import com.wadhakkir.feature.notice.data.NoticeMessage
import com.wadhakkir.feature.worship.domain.Moment
import com.wadhakkir.core.notifications.AlertChannel
import com.wadhakkir.core.notifications.AlertChannels
import com.wadhakkir.core.notifications.keepRunning
import com.wadhakkir.core.notifications.keepRunningHandler
import com.wadhakkir.feature.prayer.domain.AdhanSettings
import com.wadhakkir.feature.prayer.domain.AlertSound
import com.wadhakkir.feature.prayer.domain.PrayerChannels
import com.wadhakkir.feature.prayer.domain.SoundChoice
import com.wadhakkir.feature.prayer.domain.SoundMoment
import com.wadhakkir.feature.prayer.domain.PrayerName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Plays one licensed Adhan recording as a `mediaPlayback` foreground service with a visible stop
 * action. Runs only for the length of the recording, only for a prayer the user enabled, and is never
 * restarted by Android. Started from the exact prayer-time alarm, never from a boot receiver.
 */
class AdhanPlaybackService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + keepRunningHandler("WaAdhan"))
    private lateinit var player: AdhanPlayer
    private val keys by lazy { StopWithVolumeKeys(this, ::end) }
    private var playing: PrayerName? = null
    private var message: NoticeMessage? = null
    private var moment = SoundMoment.AT

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        player = AdhanPlayer(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val prayer = PrayerName.entries.firstOrNull { it.name == intent?.getStringExtra(EXTRA_PRAYER) }
        if (intent?.action != ACTION_PLAY || prayer == null) { // the stop action, or a dismissed notification
            end()
            return START_NOT_STICKY
        }
        AlertChannels.ensure(this)
        moment = SoundMoment.entries.firstOrNull { it.name == intent.getStringExtra(EXTRA_MOMENT) } ?: SoundMoment.AT
        val shown = message?.takeIf { playing != null } ?: from(intent) ?: NoticeMessage.plain(PrayerNotice.title(prayer, Moment.AT, 0), "حيّ على الصلاة")
        message = shown
        val isShown = keepRunning("WaAdhan", "the notification that plays") {
            ServiceCompat.startForeground(
                this,
                AdhanNotifier.NOTIFICATION_ID,
                AdhanNotifier.build(this, playing ?: prayer, AlertChannel.ADHAN_PLAYING.id, stopIntent(), message = shown),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
            )
        }
        if (!isShown) {
            // Android refused it at the last moment: the prayer is announced without the recording.
            endWithAlert(prayer, shown)
            return START_NOT_STICKY
        }
        if (playing != null) return START_NOT_STICKY // never two at once
        playing = prayer
        active = true
        scope.launch { if (!keepRunning("WaAdhan", "playing") { play(prayer) }) endWithAlert(prayer, shown) }
        return START_NOT_STICKY
    }

    private suspend fun play(prayer: PrayerName) {
        val prefs = (application as? WaDhakkirApp)?.container?.adhanPrefs
        val settings = prefs?.settings?.first() ?: AdhanSettings()
        val choice = settings.soundOf(moment, prayer)
        val recording = prefs?.catalog?.recordingFor(prayer, choice)
        if (playing != prayer) return // stopped while the settings were being read
        val text = message ?: return end()
        val at = moment
        val started = recording != null && player.play(Playable.Asset(recording.assetPath, choice.untilMs), settings.adhanVolume, settings.rise) {
            end()
            AdhanNotifier.show(this, prayer, PrayerChannels.id(at, choice), text, at)
        }
        if (started) keys.listen() else {
            // Missing or damaged file, or no audio focus: the first words of the Adhan come with the notification instead.
            end()
            AdhanNotifier.show(this, prayer, PrayerChannels.id(at, PrayerChannels.fallback(choice)), text, at)
        }
    }

    /** The prayer is announced also when its recording cannot be played. */
    private fun endWithAlert(prayer: PrayerName, text: NoticeMessage) {
        val at = moment
        end()
        keepRunning("WaAdhan", "the alert instead") { AdhanNotifier.show(this, prayer, PrayerChannels.id(at, SoundChoice(AlertSound.TAKBIR)), text, at) }
    }

    private fun end() {
        keys.stop()
        playing = null
        active = false
        player.stop()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        active = false
        keys.stop()
        scope.cancel()
        player.stop()
        super.onDestroy()
    }

    private fun stopIntent(): PendingIntent = PendingIntent.getService(
        this, 0, Intent(this, AdhanPlaybackService::class.java).setAction(ACTION_STOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        /** An Adhan is playing now: nothing else may start or replace the app. */
        @Volatile var active: Boolean = false
            private set

        const val ACTION_PLAY = "com.wadhakkir.adhan.PLAY"
        const val ACTION_STOP = "com.wadhakkir.adhan.STOP"
        const val EXTRA_PRAYER = "prayer_name"
        private const val EXTRA_MOMENT = "moment"
        private const val EXTRA_MESSAGE = "message"

        private fun from(intent: Intent): NoticeMessage? =
            intent.getStringExtra(EXTRA_MESSAGE)?.let { raw -> runCatching { NoticeMessage.parse(raw) }.getOrNull() }

        /** @return false when Android refuses to start playback from the background right now. */
        fun start(context: Context, prayer: PrayerName, moment: SoundMoment, message: NoticeMessage): Boolean = try {
            ContextCompat.startForegroundService(
                context,
                Intent(context, AdhanPlaybackService::class.java).setAction(ACTION_PLAY).putExtra(EXTRA_PRAYER, prayer.name).putExtra(EXTRA_MOMENT, moment.name)
                    .putExtra(EXTRA_MESSAGE, message.toJson()),
            )
            true
        } catch (e: IllegalStateException) { // ForegroundServiceStartNotAllowedException on Android 12+
            Log.w("WaAdhan", "playback start refused: ${e.javaClass.simpleName}")
            false
        }
    }
}
