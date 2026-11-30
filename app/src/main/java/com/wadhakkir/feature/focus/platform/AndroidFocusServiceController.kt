package com.wadhakkir.feature.focus.platform

import android.content.Context
import com.wadhakkir.feature.focus.data.FocusServiceController

/**
 * Android wiring for [FocusServiceController]. Starts the Focus foreground service when a
 * session begins so Android keeps the process alive and the user has a persistent
 * notification with Pause / Resume / Complete controls. Stopping is a no-op: the service
 * observes the repository itself and self-stops when the live session clears.
 */
class AndroidFocusServiceController(private val context: Context) : FocusServiceController {
    override fun onSessionStarted() {
        FocusForegroundService.start(context.applicationContext)
    }

    override fun onSessionEnded() {
        // The service collects the repository's current-session Flow and tears itself down
        // when the live row disappears or moves to a terminal state; no explicit stop needed.
    }
}
