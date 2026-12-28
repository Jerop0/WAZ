package com.wadhakkir.feature.quran.voice

import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

/** Keeps the recitation alive with the screen off, with its buttons on the lock screen. Media3 shows and removes the notification. */
@OptIn(UnstableApi::class)
class QuranVoiceService : MediaSessionService() {
    override fun onCreate() {
        super.onCreate()
        QuranVoice.running()?.session()?.let(::addSession)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        QuranVoice.running()?.session()?.let { if (!isSessionAdded(it)) addSession(it) }
        super.onStartCommand(intent, flags, startId)
        // After the system ended the app nothing starts by itself.
        return START_NOT_STICKY
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = QuranVoice.running()?.session()

    /** The app was swiped away: what plays goes on, what is paused ends. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = QuranVoice.running()?.session()?.player
        if (player == null || !player.playWhenReady) stopSelf()
    }

    override fun onDestroy() {
        // The session belongs to the app's player and is used again by the next service.
        QuranVoice.running()?.session()?.let(::removeSession)
        super.onDestroy()
    }
}
