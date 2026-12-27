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
import com.wadhakkir.feature.prayer.domain.AdhanSound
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
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var player: AdhanPlayer
    private var playing: PrayerName? = null
    private var message: NoticeMessage? = null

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
        AdhanNotifier.ensureChannels(this)
        val shown = message?.takeIf { playing != null } ?: from(intent) ?: NoticeMessage(
            "none", PrayerNotice.title(prayer, Moment.AT, 0), "حيّ على الصلاة", listOf("الصلاة" to PrayerNotice.title(prayer, Moment.AT, 0)),
        )
        message = shown
        ServiceCompat.startForeground(
            this,
            AdhanNotifier.NOTIFICATION_ID,
            AdhanNotifier.build(this, playing ?: prayer, AdhanNotifier.CHANNEL_SILENT, stopIntent(), message = shown),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
        )
        if (playing != null) return START_NOT_STICKY // never two at once
        playing = prayer
        scope.launch { play(prayer) }
        return START_NOT_STICKY
    }

    private suspend fun play(prayer: PrayerName) {
        val prefs = (application as? WaDhakkirApp)?.container?.adhanPrefs
        val recording = prefs?.catalog?.recordingFor(prayer, prefs.settings.first().recordingId)
        if (playing != prayer) return // stopped while the settings were being read
        val text = message ?: return end()
        val started = recording != null && player.play(recording) { end(); AdhanNotifier.show(this, prayer, AdhanSound.SILENT, text) }
        if (!started) {
            // Missing or damaged file, or no audio focus: say it with the short tone instead.
            end()
            AdhanNotifier.show(this, prayer, AdhanSound.TONE, text)
        }
    }

    private fun end() {
        playing = null
        player.stop()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        player.stop()
        super.onDestroy()
    }

    private fun stopIntent(): PendingIntent = PendingIntent.getService(
        this, 0, Intent(this, AdhanPlaybackService::class.java).setAction(ACTION_STOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        const val ACTION_PLAY = "com.wadhakkir.adhan.PLAY"
        const val ACTION_STOP = "com.wadhakkir.adhan.STOP"
        const val EXTRA_PRAYER = "prayer_name"

        private fun from(intent: Intent): NoticeMessage? {
            val labels = intent.getStringArrayExtra("labels") ?: return null
            val texts = intent.getStringArrayExtra("texts") ?: return null
            return NoticeMessage(
                intent.getStringExtra("key") ?: return null, intent.getStringExtra("title") ?: return null,
                intent.getStringExtra("body") ?: return null, labels.zip(texts), intent.getStringExtra("share"),
                intent.getBooleanExtra("rows", false),
            )
        }

        /** @return false when Android refuses to start playback from the background right now. */
        fun start(context: Context, prayer: PrayerName, message: NoticeMessage): Boolean = try {
            ContextCompat.startForegroundService(
                context,
                Intent(context, AdhanPlaybackService::class.java).setAction(ACTION_PLAY).putExtra(EXTRA_PRAYER, prayer.name)
                    .putExtra("key", message.key).putExtra("title", message.title).putExtra("body", message.body)
                    .putExtra("share", message.share).putExtra("rows", message.rows)
                    .putExtra("labels", message.sections.map { it.first }.toTypedArray())
                    .putExtra("texts", message.sections.map { it.second }.toTypedArray()),
            )
            true
        } catch (e: IllegalStateException) { // ForegroundServiceStartNotAllowedException on Android 12+
            Log.w("WaAdhan", "playback start refused: ${e.javaClass.simpleName}")
            false
        }
    }
}
