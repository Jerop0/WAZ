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
                // Text is stored. Small thumbnails follow, then an integrity pass. Videos are a SEPARATE
                // job the user can pause or stop (MediaDownloadScheduler); stopping it never stops this.
                com.wadhakkir.feature.worship.data.WorshipCatalog.refresh(applicationContext)
                if (com.wadhakkir.feature.worship.data.WorshipLibraryStore.refresh(applicationContext)) {
                    // The names, intentions and quotes are posts in المنشورات too: one edit changes both.
                    com.wadhakkir.feature.content.data.ContentSeeder(applicationContext, container.contentLibraryRepository).refreshLibrary()
                }
                container.mediaCache.cacheThumbnails()
                // Ramadan dates ride along on the same connected, deferrable job; failure keeps the cache.
                container.ramadanRepository.refresh()
                container.mediaCache.verifyIntegrity()
                MediaDownloadScheduler.enqueueAutoIfAllowed(applicationContext, container.contentSyncPrefs)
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

    /**
     * Every 15 minutes while connected (WorkManager's minimum), so a deletion or edit reaches a
     * connected phone soon. Each run is one conditional manifest request (ETag / 304) unless content
     * changed. Android may still defer it under Doze; offline phones catch up on reconnection.
     */
    fun schedulePeriodic(context: Context) {
        val request = PeriodicWorkRequestBuilder<ContentSyncWorker>(15, TimeUnit.MINUTES)
            .setConstraints(online)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
            .build()
        // UPDATE replaces the previous 6-hour period on upgraded installs.
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    /**
     * Non-blocking freshness check from background events (the reminder alarm): queues a sync at most
     * once per [minGapMs]; it runs when a connection exists. The caller never waits on the network.
     */
    suspend fun refreshIfStale(context: Context, prefs: ContentSyncPrefs, nowMs: Long, minGapMs: Long = 10 * 60 * 1000L) {
        if (prefs.shouldRefreshStale(nowMs, minGapMs)) {
            val request = OneTimeWorkRequestBuilder<ContentSyncWorker>().setConstraints(online).build()
            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(ONCE, ExistingWorkPolicy.KEEP, request)
        }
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
