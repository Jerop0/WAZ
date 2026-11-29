package com.wadhakkir.feature.protectedday.platform

import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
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
