package com.wadhakkir.feature.prayer.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.AssetManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.wadhakkir.feature.prayer.domain.AdhanRecording
import java.io.IOException

/**
 * Plays one bundled recording once. Main thread only. Uses the notification volume and never changes
 * any volume or Do Not Disturb setting, so silent mode and DND stay in charge. Another app taking the
 * audio focus (a call, for example) or an unplugged headset stops it; it never resumes by itself.
 */
class AdhanPlayer(context: Context, private val assets: AssetManager = context.assets) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    private var player: MediaPlayer? = null
    private var onFinished: (() -> Unit)? = null

    private val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        .setAudioAttributes(attributes)
        .setOnAudioFocusChangeListener { change -> if (change < 0) finish() }
        .build()

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent?) = finish()
    }

    /**
     * @return false when nothing will sound (missing or damaged file, or no audio focus). [onFinished]
     * runs once when playback that did start ends for any reason except [stop].
     */
    fun play(recording: AdhanRecording, onFinished: () -> Unit): Boolean {
        stop()
        val created = prepare(recording) ?: return false
        if (audioManager.requestAudioFocus(focusRequest) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            created.release()
            return false
        }
        ContextCompat.registerReceiver(
            appContext, noisyReceiver, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        player = created
        this.onFinished = onFinished
        created.setOnCompletionListener { finish() }
        created.setOnErrorListener { _, _, _ -> finish(); true }
        created.start()
        return true
    }

    private fun prepare(recording: AdhanRecording): MediaPlayer? {
        val media = MediaPlayer()
        return try {
            media.setAudioAttributes(attributes)
            media.setWakeMode(appContext, PowerManager.PARTIAL_WAKE_LOCK)
            assets.openFd(recording.assetPath).use { media.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            media.prepare()
            media
        } catch (_: IOException) {
            media.release()
            null
        } catch (_: RuntimeException) { // MediaPlayer reports a damaged file as an unchecked state error
            media.release()
            null
        }
    }

    /** Stops without calling back. Safe to call at any time. */
    fun stop() {
        val active = player ?: return
        player = null
        onFinished = null
        active.release()
        audioManager.abandonAudioFocusRequest(focusRequest)
        appContext.unregisterReceiver(noisyReceiver)
    }

    private fun finish() {
        val callback = onFinished
        stop()
        callback?.invoke()
    }
}
