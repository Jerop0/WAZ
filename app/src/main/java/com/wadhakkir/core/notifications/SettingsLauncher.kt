package com.wadhakkir.core.notifications

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent

/**
 * Starts a system settings screen. Only the two failures that genuinely happen are handled:
 * the screen does not exist on this device (some OEM builds) or the platform refuses the intent.
 * Anything else is a programming error and is allowed to surface.
 */
internal object SettingsLauncher {
    fun start(context: Context, intent: Intent): Boolean {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            true
        } catch (e: ActivityNotFoundException) {
            false
        } catch (e: SecurityException) {
            false
        }
    }
}
