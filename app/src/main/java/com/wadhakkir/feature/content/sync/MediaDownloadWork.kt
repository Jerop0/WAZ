package com.wadhakkir.feature.content.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.wadhakkir.WaDhakkirApp
import java.util.concurrent.TimeUnit

/**
 * Video downloads, separate from text sync so the user can pause or stop them without affecting
 * content updates or reminders. Runs only with a network connection (WorkManager constraint), and
 * MediaCache additionally refuses to start while offline.
 */
class MediaDownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as WaDhakkirApp).container
        val one = inputData.getString(KEY_MEDIA_ID)
        if (one != null) {
            // "Download now" for one post: the user's explicit request (any connected network).
            return when (container.mediaCache.download(one, explicit = true)) {
                is MediaResult.Ready -> Result.success()
                MediaResult.Offline -> Result.retry()
                else -> Result.failure()
            }
        }
        val prefs = container.contentSyncPrefs
        if (!prefs.autoVideoDownloadsOnce() || prefs.downloadControlOnce() != DownloadControl.ACTIVE) return Result.success()
        container.mediaCache.cacheVideos()
        return Result.success()
    }

    companion object {
        const val KEY_MEDIA_ID = "media_id"
    }
}

object MediaDownloadScheduler {
    private const val AUTO = "content_media_download"
    private const val TAG = "content_media"
    private fun oneName(mediaId: String) = "content_media_one_$mediaId"

    /** After a text sync: queue automatic video downloads, if enabled and not paused/stopped. */
    suspend fun enqueueAutoIfAllowed(context: Context, prefs: ContentSyncPrefs) {
        if (!prefs.autoVideoDownloadsOnce() || prefs.downloadControlOnce() != DownloadControl.ACTIVE) return
        val network = if (prefs.wifiOnlyMediaOnce()) NetworkType.UNMETERED else NetworkType.CONNECTED
        val request = OneTimeWorkRequestBuilder<MediaDownloadWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(network).setRequiresStorageNotLow(true).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
            .addTag(TAG)
            .build()
        WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(AUTO, ExistingWorkPolicy.KEEP, request)
    }

    /** "تنزيل الآن" for one video: waits for any connection, never runs offline. */
    fun downloadNow(context: Context, mediaId: String) {
        val request = OneTimeWorkRequestBuilder<MediaDownloadWorker>()
            .setInputData(workDataOf(MediaDownloadWorker.KEY_MEDIA_ID to mediaId))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .addTag(TAG)
            .build()
        WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(oneName(mediaId), ExistingWorkPolicy.KEEP, request)
    }

    /** Cancel every active and queued video transfer (automatic and "download now"). Text sync untouched. */
    fun cancelAll(context: Context) {
        WorkManager.getInstance(context.applicationContext).cancelAllWorkByTag(TAG)
    }

    /** Pause: stop transfers now; resume later. Completed videos stay. */
    suspend fun pause(context: Context, prefs: ContentSyncPrefs, cache: MediaCache) {
        prefs.setDownloadControl(DownloadControl.PAUSED)
        cancelAll(context)
        cache.clearInterrupted(removePartials = false)
    }

    /** Stop: cancel everything, remove partial files. Completed, verified videos stay cached. */
    suspend fun stop(context: Context, prefs: ContentSyncPrefs, cache: MediaCache) {
        prefs.setDownloadControl(DownloadControl.STOPPED)
        cancelAll(context)
        cache.clearInterrupted(removePartials = true)
    }

    suspend fun resume(context: Context, prefs: ContentSyncPrefs) {
        prefs.setDownloadControl(DownloadControl.ACTIVE)
        enqueueAutoIfAllowed(context, prefs)
    }
}
