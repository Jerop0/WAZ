package com.wadhakkir.feature.protectedday.platform

import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.wadhakkir.feature.protectedday.data.ProtectedDayRepository
import com.wadhakkir.feature.protectedday.data.ProtectedDaySettings
import com.wadhakkir.feature.protectedday.domain.ProtectedDay
import com.wadhakkir.feature.protectedday.domain.ProtectedDayPlan
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import java.time.LocalTime

/**
 * Coordinates Protected Day app restriction.
 *
 * Observes today's plan and the user's restricted-app selection. When protection is
 * restricting and the current foreground app is on the restricted list, it launches
 * [BlockingActivity] so the user can complete the next commitment or use emergency exit.
 *
 * The default detection path is the UsageStatsManager poll loop. An optional
 * AccessibilityService (opt-in) can provide faster foreground-app events.
 */
class ProtectedDayRestrictionManager(
    private val context: Context,
    private val protectedDayRepository: ProtectedDayRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _currentPlan = MutableStateFlow<ProtectedDayPlan?>(null)
    val currentPlan: StateFlow<ProtectedDayPlan?> = _currentPlan

    private val _currentSettings = MutableStateFlow(ProtectedDaySettings())
    val currentSettings: StateFlow<ProtectedDaySettings> = _currentSettings

    private var detectorJob: kotlinx.coroutines.Job? = null
    private val detector = UsageStatsDetector(context)

    /** Start observing the snapshot and settings. Safe to call multiple times. */
    fun startMonitoring(settingsFlow: kotlinx.coroutines.flow.Flow<ProtectedDaySettings>) {
        scope.launch {
            protectedDayRepository.observeSnapshot(protectedDayRepository.todayEpochDay())
                .collect { _currentPlan.value = it }
        }
        scope.launch {
            settingsFlow.collect { _currentSettings.value = it }
        }
    }

    /** Stop all observation and detection. */
    fun stop() {
        detectorJob?.cancel()
        detectorJob = null
        scope.cancel()
    }

    /**
     * Evaluate [packageName] and launch the blocking screen if it should be restricted.
     * Callers: the UsageStats poll loop or the AccessibilityService event handler.
     */
    fun evaluateForegroundApp(packageName: String) {
        val plan = _currentPlan.value ?: return
        val settings = _currentSettings.value
        if (!shouldRestrict(packageName, plan, settings)) return

        val intent = BlockingActivity.intent(context, plan.epochDay).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        runCatching { context.startActivity(intent) }
    }

    /**
     * Should the given foreground package be blocked right now?
     *
     * Honest about Android limits: this is a best-effort check; it cannot block apps
     * that bypass the foreground-task APIs, and OEM-specific restrictions may delay
     * detection.
     */
    fun shouldRestrict(
        packageName: String,
        plan: ProtectedDayPlan,
        settings: ProtectedDaySettings,
    ): Boolean {
        if (!isProtectedDayRestricting(plan)) return false
        if (isAlwaysAllowed(packageName, settings)) return false
        return packageName in settings.restrictedPackages
    }

    /** True when today's plan says browsing should be restricted at this minute. */
    fun isProtectedDayRestricting(plan: ProtectedDayPlan): Boolean {
        val now = LocalTime.now()
        val nowMinute = now.hour * 60 + now.minute
        return ProtectedDay.isRestricting(plan, nowMinute)
    }

    /** Whether the foreground detection service has anything to do for [plan] right now. */
    fun shouldRunDetector(plan: ProtectedDayPlan?, settings: ProtectedDaySettings): Boolean {
        val now = LocalTime.now()
        return ProtectedDay.shouldRunDetector(
            plan = plan,
            restrictedPackages = settings.restrictedPackages,
            usageAccessGranted = detector.hasAccess(),
            nowMinute = now.hour * 60 + now.minute,
        )
    }

    /** Emergency exit: suspend restriction until [untilMinute]. null disables the exit. */
    fun requestEmergencyExit(untilMinute: Int?) {
        scope.launch {
            protectedDayRepository.setEmergencyExit(protectedDayRepository.todayEpochDay(), untilMinute)
        }
    }

    /** Start the foreground-service backed UsageStats poll loop. */
    fun startUsageStatsPolling() {
        detectorJob?.cancel()
        detectorJob = scope.launch {
            detector.observeForegroundPackage(intervalMs = POLL_INTERVAL_MS)
                .filterNotNull()
                .collect { packageName -> evaluateForegroundApp(packageName) }
        }
    }

    fun stopUsageStatsPolling() {
        detectorJob?.cancel()
        detectorJob = null
    }

    companion object {
        private const val POLL_INTERVAL_MS = 5_000L

        private const val PACKAGE_PHONE = "com.android.dialer"
        private const val PACKAGE_PHONE_GOOGLE = "com.google.android.dialer"
        private const val PACKAGE_CAMERA = "com.android.camera"
        private const val PACKAGE_CAMERA_GOOGLE = "com.google.android.GoogleCamera"
        private const val PACKAGE_SETTINGS = "com.android.settings"
        private const val PACKAGE_SETTINGS_GOOGLE = "com.google.android.apps.wellbeing"
        private const val PACKAGE_WHATSAPP = "com.whatsapp"

        /** Packages that are never blocked, plus optional WhatsApp exception. */
        fun isAlwaysAllowed(packageName: String, settings: ProtectedDaySettings): Boolean {
            if (packageName == PACKAGE_PHONE ||
                packageName == PACKAGE_PHONE_GOOGLE ||
                packageName == PACKAGE_CAMERA ||
                packageName == PACKAGE_CAMERA_GOOGLE ||
                packageName == PACKAGE_SETTINGS ||
                packageName == PACKAGE_SETTINGS_GOOGLE ||
                packageName.startsWith("com.android.emergency")
            ) {
                return true
            }
            if (settings.whatsAppException && packageName == PACKAGE_WHATSAPP) return true
            return false
        }
    }

    /** Route to Android's usage-stats permission screen. */
    fun usageStatsSettingsIntent(): Intent =
        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }

    /** Route to the overlay permission screen for this package (handles debug suffixes). */
    fun overlaySettingsIntent(): Intent =
        Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            android.net.Uri.parse("package:${context.packageName}"),
        ).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
}
