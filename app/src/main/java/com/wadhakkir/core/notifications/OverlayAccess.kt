package com.wadhakkir.core.notifications

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings

/**
 * Floating-reminder permission (SYSTEM_ALERT_WINDOW). This is Android "special app access", not a
 * runtime permission: it can only be granted by the user in system settings, and the only truthful
 * way to know the outcome is to re-read [canDrawOverlays] after the user returns.
 */
object OverlayAccess {

    fun canDrawOverlays(context: Context): Boolean = Settings.canDrawOverlays(context)

    /** Opens this app's "Display over other apps" page (Android 11+ lands directly on the app). */
    fun openOverlaySettings(context: Context): Boolean {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.fromParts("package", context.packageName, null),
        )
        return SettingsLauncher.start(context, intent) || BackgroundRestrictions.openAppDetailsSettings(context)
    }
}
