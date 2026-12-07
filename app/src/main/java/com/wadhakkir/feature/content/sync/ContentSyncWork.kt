package com.wadhakkir.feature.content.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.CoroutineWorker
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.wadhakkir.WaDhakkirApp
import java.util.concurrent.TimeUnit

/**
 * Deferrable, network-constrained content sync. WorkManager is correct here because content
 * freshness tolerates delay; it is NEVER used for reminder timing (those are AlarmManager alarms).
 */
class ContentSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as WaDhakkirApp).container
        return when (val r = container.contentSyncEngine.sync()) {
            SyncResult.Disabled -> Result.success()
            SyncResult.UpToDate, is SyncResult.Updated -> {
                // Thumbnails, then each post's uploaded video (Wi-Fi-only preference respected), then
                // an integrity pass. A video that cannot be fetched now stays pending; text is unaffected.
                container.mediaCache.cacheThumbnails()
                container.mediaCache.cacheVideos()
                container.mediaCache.verifyIntegrity()
                Result.success()
            }
            is SyncResult.Failed -> if (r.retryable) Result.retry() else Result.failure()
        }
    }
}

object ContentSyncScheduler {
    private const val PERIODIC = "content_sync_periodic"
    private const val ONCE = "content_sync_once"

    private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    /** Roughly every 6 hours while connected; Android may defer it further under Doze. */
    fun schedulePeriodic(context: Context) {
        val request = PeriodicWorkRequestBuilder<ContentSyncWorker>(6, TimeUnit.HOURS)
            .setConstraints(online)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    /** Manual "check for updates" and the throttled app-open check. */
    fun syncNow(context: Context) {
        val request = OneTimeWorkRequestBuilder<ContentSyncWorker>()
            .setConstraints(online)
            .build()
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork(ONCE, ExistingWorkPolicy.REPLACE, request)
    }
}
