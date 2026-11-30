package com.wadhakkir.feature.focus.data

/**
 * Small platform hook so [FocusRepository] can start/stop the Focus foreground service
 * without pulling in Android types. The repository stays unit-testable; the Android
 * implementation lives under feature/focus/platform.
 */
interface FocusServiceController {
    fun onSessionStarted()
    fun onSessionEnded()
}
