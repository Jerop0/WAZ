package com.wadhakkir.feature.prayer.data

import android.content.Context
import android.media.VolumeProvider
import android.media.session.MediaSession
import android.media.session.PlaybackState

/**
 * While the Adhan plays, either volume key ends it, also with the screen off or locked. Android hands the keys to the session that
 * plays; nothing changes the volume of the phone.
 */
class StopWithVolumeKeys(private val context: Context, private val onStop: () -> Unit) {
    private var session: MediaSession? = null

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
    }

    fun stop() {
        session?.run { isActive = false; release() }
        session = null
    }
}
