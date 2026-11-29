package com.wadhakkir.feature.protectedday.platform

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.wadhakkir.WaDhakkirApp

/**
 * Optional **enhanced** detector for Protected Day.
 *
 * This service is opt-in only (ADR-006 / HANDOFF_OPENCODE §6). The default detection
 * path is the UsageStatsManager poll loop; enabling this service provides faster
 * foreground-app events for users who explicitly choose it after an in-app disclosure.
 *
 * The service reads only the package name of the currently focused window. It does
 * NOT read screen contents, keystrokes, browser history, or any personal data.
 */
class ProtectedDayAccessibilityService : AccessibilityService() {

    private var manager: ProtectedDayRestrictionManager? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        manager = (application as? WaDhakkirApp)?.container?.protectedDayRestrictionManager
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val packageName = event.packageName?.toString() ?: return
        manager?.evaluateForegroundApp(packageName)
    }

    override fun onInterrupt() {
        // Nothing to clean up beyond the service lifecycle.
    }

    override fun onUnbind(intent: Intent?): Boolean {
        manager = null
        return super.onUnbind(intent)
    }

    companion object {
        /** System action that opens Accessibility settings for this service. */
        fun settingsIntent(): Intent = Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
    }
}
