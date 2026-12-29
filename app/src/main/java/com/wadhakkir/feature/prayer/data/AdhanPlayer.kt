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
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.wadhakkir.core.notifications.AlertChannels
import com.wadhakkir.feature.prayer.domain.SoftStart
import java.io.File
import java.io.IOException

/** What [AdhanPlayer] can play. */
sealed interface Playable {
    /** [untilMs]: it ends there, in a pause of the recording. */
    data class Asset(val path: String, val untilMs: Int? = null) : Playable
    data class Raw(val name: String) : Playable
    data class Local(val file: File) : Playable
}

/**
 * Plays one sound once. Main thread only. Uses the notification volume and never changes any volume or Do Not Disturb setting,
 * so silent mode and DND stay in charge; its own volume and its slow start lie on top. Another app taking the audio focus (a
 * call, for example) or an unplugged headset stops it; it never resumes by itself.
 */
class AdhanPlayer(context: Context, private val assets: AssetManager = context.assets) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()
    private val clock = Handler(Looper.getMainLooper())
    private val ends = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var onFinished: (() -> Unit)? = null
    private var volume = 1f

    private val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        .setAudioAttributes(attributes)
        .setOnAudioFocusChangeListener { change -> if (change < 0) finish() }
        .build()

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent?) = finish()
    }

    /**
     * @return false when nothing will sound (missing or damaged file, or no audio focus). [onFinished] runs once when
     * playback that did start ends for any reason except [stop]. With [rise] the sound starts soft and reaches [volume] slowly.
     */
    fun play(sound: Playable, volume: Float = 1f, rise: Boolean = false, onFinished: () -> Unit): Boolean {
        stop()
        val created = prepare(sound) ?: return false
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
        this.volume = volume
        created.setOnCompletionListener { finish() }
        created.setOnErrorListener { _, _, _ -> finish(); true }
        if (rise) step(0) else set(created, volume)
        created.start()
        (sound as? Playable.Asset)?.untilMs?.let(::endAt)
        return true
    }

    /** Changes the volume of what is playing now, for the slider in the settings. */
    fun setVolume(volume: Float) {
        this.volume = volume
        clock.removeCallbacksAndMessages(null)
        player?.let { set(it, volume) }
    }

    private fun set(player: MediaPlayer, level: Float) = level.coerceIn(0f, 1f).let { player.setVolume(it, it) }

    private fun step(n: Int) {
        val active = player ?: return
        set(active, volume * SoftStart.level(n))
        if (n < SoftStart.STEPS) clock.postDelayed({ step(n + 1) }, SoftStart.STEP_MS)
    }

    /** Looks at the place in the recording itself and not at the clock, so a slow start cuts no word. */
    private fun endAt(ms: Int) {
        val active = player ?: return
        val left = ms - active.currentPosition
        if (left <= 0) finish() else ends.postDelayed({ if (player === active) endAt(ms) }, left.coerceIn(20, 1_000).toLong())
    }

    private fun prepare(sound: Playable): MediaPlayer? {
        val media = MediaPlayer()
        return try {
            media.setAudioAttributes(attributes)
            media.setWakeMode(appContext, PowerManager.PARTIAL_WAKE_LOCK)
            when (sound) {
                is Playable.Asset -> assets.openFd(sound.path).use { media.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
                is Playable.Raw -> media.setDataSource(appContext, AlertChannels.rawUri(appContext, sound.name))
                is Playable.Local -> media.setDataSource(sound.file.path)
            }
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
        clock.removeCallbacksAndMessages(null)
        ends.removeCallbacksAndMessages(null)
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
