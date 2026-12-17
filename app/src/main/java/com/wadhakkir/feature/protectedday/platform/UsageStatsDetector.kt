package com.wadhakkir.feature.protectedday.platform

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.Process
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.Dispatchers

/**
 * Polls [UsageStatsManager] for the current foreground package.
 *
 * This is the default Protected Day detection mechanism. It does not claim to be
 * instant or immune to OEM background restrictions; it checks every [intervalMs]
 * and emits the most recently used package that is not the system launcher.
 */
class UsageStatsDetector(context: Context) {

    private val appContext = context.applicationContext
    private val usageStatsManager: UsageStatsManager? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP_MR1) {
            appContext.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
        } else {
            null
        }

    /**
     * Infinite flow of foreground package names. Emits null when the permission is missing
     * or no recent usage is available.
     */
    fun observeForegroundPackage(intervalMs: Long): Flow<String?> = flow {
        while (true) {
            emit(currentForegroundPackage())
            delay(intervalMs)
        }
    }.flowOn(Dispatchers.Default)

    /** True when the user granted Usage Access in system settings (revocable there at any time). */
    fun hasAccess(): Boolean {
        val appOps = appContext.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), appContext.packageName)
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), appContext.packageName)
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /** Single snapshot of the current foreground package. */
    fun currentForegroundPackage(): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP_MR1) return null
        val usm = usageStatsManager ?: return null
        val now = System.currentTimeMillis()
        val stats = try {
            usm.queryUsageStats(
                UsageStatsManager.INTERVAL_DAILY,
                now - LOOKBACK_MS,
                now,
            )
        } catch (_: SecurityException) {
            null
        } ?: return null
        return stats.maxByOrNull { it.lastTimeUsed }?.packageName
    }

    companion object {
        private const val LOOKBACK_MS = 60_000L
    }
}
