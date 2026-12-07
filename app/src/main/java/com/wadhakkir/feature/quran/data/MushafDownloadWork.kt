package com.wadhakkir.feature.quran.data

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
 * One-time download of the offline page Mushaf. Started only by an explicit user action. Resumable:
 * WorkManager may stop it (time limit, network loss) and the next run keeps every verified page. Runs
 * entirely off the main thread; an already verified install returns immediately without network.
 */
class MushafDownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val installer = (applicationContext as WaDhakkirApp).container.mushafInstaller
        val result = installer.install { p ->
            setProgress(
                workDataOf(KEY_DONE to p.verifiedPages, KEY_TOTAL to p.totalPages, KEY_BYTES_DONE to p.verifiedBytes, KEY_BYTES_TOTAL to p.totalBytes),
            )
        }
        return when (result) {
            is MushafInstallResult.Installed -> Result.success()
            is MushafInstallResult.Failed -> when {
                // Retrying cannot free space: stop and tell the user how much is needed.
                result.reason == MushafFailure.STORAGE ->
                    Result.failure(workDataOf(KEY_ERROR to result.reason.name, KEY_NEEDED_BYTES to result.missingBytes))
                runAttemptCount < 5 -> Result.retry()
                else -> Result.failure(workDataOf(KEY_ERROR to result.reason.name))
            }
        }
    }

    companion object {
        const val UNIQUE = "mushaf_package_download"
        const val KEY_DONE = "done"
        const val KEY_TOTAL = "total"
        const val KEY_BYTES_DONE = "bytes_done"
        const val KEY_BYTES_TOTAL = "bytes_total"
        const val KEY_ERROR = "error"
        const val KEY_NEEDED_BYTES = "needed_bytes"

        fun start(context: Context, unmeteredOnly: Boolean) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (unmeteredOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .setRequiresStorageNotLow(true)
                .build()
            val request = OneTimeWorkRequestBuilder<MushafDownloadWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(UNIQUE, ExistingWorkPolicy.KEEP, request)
        }
    }
}
