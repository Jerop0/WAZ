package com.wadhakkir.feature.prayer.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.media.VolumeProvider
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.util.Log
import androidx.core.content.ContextCompat

/**
 * While the Adhan plays, either volume key ends it, also with the screen off or locked. Some versions of Android hand the keys to the
 * session that plays; others change the volume all the same. Then the change itself ends the Adhan, and the volume is put back.
 */
class StopWithVolumeKeys(private val context: Context, private val onStop: () -> Unit) {
    private var session: MediaSession? = null
    private var volumes: BroadcastReceiver? = null

    private fun listenToVolume() {
        val heard = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                val stream = intent.getIntExtra(STREAM, -1)
                val before = intent.getIntExtra(BEFORE, -1)
                if (volumes !== this || stream < 0 || before < 0 || before == intent.getIntExtra(NOW, before)) return
                // Only the first change: putting the volume back is a change too.
                forgetVolume()
                try {
                    context.getSystemService(AudioManager::class.java).setStreamVolume(stream, before, 0)
                } catch (e: SecurityException) {
                    Log.w("WaAdhan", "the volume stays as the phone set it", e) // عدم الإزعاج
                }
                onStop()
            }
        }
        volumes = heard
        ContextCompat.registerReceiver(context, heard, IntentFilter(CHANGED), ContextCompat.RECEIVER_EXPORTED)
    }

    private fun forgetVolume() {
        volumes?.let(context::unregisterReceiver)
        volumes = null
    }

    fun listen() {
        stop()
        session = MediaSession(context, "adhan").apply {
            setPlaybackState(PlaybackState.Builder().setActions(PlaybackState.ACTION_STOP).setState(PlaybackState.STATE_PLAYING, 0L, 1f).build())
            setCallback(object : MediaSession.Callback() {
                override fun onStop() = onStop.invoke()
                override fun onPause() = onStop.invoke()
            })
            setPlaybackToRemote(object : VolumeProvider(VOLUME_CONTROL_RELATIVE, 2, 1) {
                override fun onAdjustVolume(direction: Int) { if (direction != 0) onStop.invoke() }
            })
            isActive = true
        }
        listenToVolume()
    }

    fun stop() {
        session?.run { isActive = false; release() }
        session = null
        forgetVolume()
    }

    private companion object {
        /** Sent by every version of Android to all apps. */
        const val CHANGED = "android.media.VOLUME_CHANGED_ACTION"
        const val STREAM = "android.media.EXTRA_VOLUME_STREAM_TYPE"
        const val NOW = "android.media.EXTRA_VOLUME_STREAM_VALUE"
        const val BEFORE = "android.media.EXTRA_PREV_VOLUME_STREAM_VALUE"
    }
}
