package com.wadhakkir.feature.focus.platform

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.wadhakkir.WaDhakkirApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Receives Pause / Resume / Complete actions from the Focus foreground service notification.
 * Delegates to FocusRepository through the app container so the single source of truth for
 * session state remains the repository (same path as on-screen taps).
 */
class FocusActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val container = (context.applicationContext as? WaDhakkirApp)?.container ?: return
        val repo = container.focusRepository
        val action = intent.action ?: return
        val pending = goAsync()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        scope.launch {
            try {
                val id = repo.currentIdOnce() ?: return@launch
                when (action) {
                    ACTION_PAUSE -> repo.pause(id)
                    ACTION_RESUME -> repo.resume(id)
                    ACTION_COMPLETE -> repo.complete(id)
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_PAUSE = "com.wadhakkir.focus.PAUSE"
        const val ACTION_RESUME = "com.wadhakkir.focus.RESUME"
        const val ACTION_COMPLETE = "com.wadhakkir.focus.COMPLETE"

        fun pendingIntent(context: Context, action: String): PendingIntent {
            val i = Intent(context, FocusActionReceiver::class.java).apply { this.action = action }
            return PendingIntent.getBroadcast(
                context,
                action.hashCode(),
                i,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
    }
}
