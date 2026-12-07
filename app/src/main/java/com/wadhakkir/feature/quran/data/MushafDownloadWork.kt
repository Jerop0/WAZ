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
 * WorkManager may stop it (time limit, network loss) and the next run keeps every verified page.
 */
class MushafDownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val installer = (applicationContext as WaDhakkirApp).container.mushafInstaller
        return when (val r = installer.install { done, total -> setProgress(workDataOf(KEY_DONE to done, KEY_TOTAL to total)) }) {
            is MushafInstallResult.Installed -> Result.success()
            is MushafInstallResult.Failed -> if (runAttemptCount < 5) Result.retry() else Result.failure(workDataOf(KEY_ERROR to r.reason))
        }
    }

    companion object {
        const val UNIQUE = "mushaf_package_download"
        const val KEY_DONE = "done"
        const val KEY_TOTAL = "total"
        const val KEY_ERROR = "error"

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
