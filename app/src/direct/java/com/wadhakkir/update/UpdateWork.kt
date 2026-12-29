package com.wadhakkir.update

import android.content.Context
import android.media.AudioManager
import android.os.Build
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.wadhakkir.BuildConfig
import com.wadhakkir.WaDhakkirApp
import com.wadhakkir.feature.prayer.data.AdhanPlaybackService
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** Looks for a new version, brings it, and checks it. Installing is the work of [InstallWork], at a quiet time. */
class UpdateWork(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val app = applicationContext
        val store = UpdateStore.of(app)
        store.change { it.copy(stage = UpdateStage.LOOKING, refusal = null) }
        try {
            val server = UpdateServer(BuildConfig.UPDATE_BASE, AppUpdates.testBase)
            val info = server.latest(store.state.value.beta)
            store.change { it.copy(lastCheckMs = System.currentTimeMillis()) }
            val installed = ApkFiles.installed(app)
            if (info == null || !UpdateRules.wanted(info, installed.versionCode, Build.VERSION.SDK_INT)) {
                // Also after «أوقف هذه النسخة»: a file that waits here is not installed any more.
                store.ready = null
                store.clean(null)
                store.change { it.copy(stage = UpdateStage.UP_TO_DATE, readyName = null, offer = null, now = false) }
                return@withContext Result.success()
            }
            store.change { it.copy(offer = info) }
            val file = store.file(info)
            store.clean(info)
            val hash = if (file.isFile) UpdateDownload.sha256(file) else {
                store.change { it.copy(stage = UpdateStage.DOWNLOADING, progress = 0f) }
                UpdateDownload.fetch(info, file, server::piece, { p -> if (p - store.state.value.progress > 0.02f) store.change { it.copy(progress = p) } }, { isStopped })
            }
            val refusal = UpdateRules.refusal(info, hash, ApkFiles.read(app, file), installed, AppUpdates.testBase)
            if (refusal != null) {
                file.delete()
                store.ready = null
                store.write("refused ${info.versionName}: $refusal")
                store.change { it.copy(stage = UpdateStage.REFUSED, refusal = refusal.textAr, readyName = null, now = false) }
                return@withContext Result.success()
            }
            store.ready = info
            store.write("ready ${info.versionName}")
            store.change { it.copy(stage = UpdateStage.READY, readyName = info.versionName) }
            UpdateSchedule.install(app)
            Result.success()
        } catch (e: IOException) {
            store.write("not reached: ${e.message}")
            // Whoever waits before the sheet is told, and presses again; the part that came is kept.
            val waited = store.state.value.now
            store.change { it.copy(stage = UpdateStage.OFFLINE, now = false) }
            if (!waited && runAttemptCount < 4) Result.retry() else Result.success()
        }
    }
}

/** Installs what waits, or sets the next time to try. */
class InstallWork(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext
        val store = UpdateStore.of(app)
        val info = store.ready ?: return Result.success()
        val asked = store.state.value.now
        if (!store.state.value.automatic && !store.soon && !asked) return Result.success()
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val prayers = PrayerMoments.of(app, zone)
        val playing = AdhanPlaybackService.active || (app.getSystemService(Context.AUDIO_SERVICE) as AudioManager).isMusicActive
        if (!UpdateRules.mayInstall(now, zone, prayers, AppUpdates.appOpen, playing, store.soon, asked, AdhanPlaybackService.active)) {
            UpdateSchedule.later(app, if (asked) 60_000L else UpdateRules.nextTry(now, zone, prayers, store.soon) - now)
            return Result.success()
        }
        // «أوقف هذه النسخة» may have been pressed since the file came. Without internet the checked file is still good.
        val offered = withContext(Dispatchers.IO) { runCatching { UpdateServer(BuildConfig.UPDATE_BASE, AppUpdates.testBase).latest(store.state.value.beta) } }
        if (offered.isSuccess && offered.getOrNull()?.sha256 != info.sha256) {
            store.write("${info.versionName} is not offered any more")
            store.ready = null
            store.clean(null)
            store.change { it.copy(stage = UpdateStage.IDLE, readyName = null, offer = null, now = false) }
            return Result.success()
        }
        // The file is checked again: it may have waited here for hours.
        val file = store.file(info)
        val refusal = withContext(Dispatchers.IO) {
            UpdateRules.refusal(info, if (file.isFile) UpdateDownload.sha256(file) else "", ApkFiles.read(app, file), ApkFiles.installed(app), AppUpdates.testBase)
        }
        if (refusal != null) {
            file.delete()
            store.ready = null
            store.write("refused before installing: $refusal")
            store.change { it.copy(stage = UpdateStage.REFUSED, refusal = refusal.textAr, readyName = null, now = false) }
            return Result.success()
        }
        if (Installer.allowed(app)) Installer.install(app, file, info) else UpdateNotice.show(app, null)
        return Result.success()
    }

}

/** The five prayers of yesterday, today and tomorrow; empty while no city is chosen. */
internal object PrayerMoments {
    suspend fun of(app: Context, zone: ZoneId): List<Long> {
        val place = (app.applicationContext as WaDhakkirApp).container.prayerLocationPrefs.location.first()
        if (!place.isConfigured) return emptyList()
        return (-1L..1L).flatMap { offset ->
            val day = LocalDate.now(zone).plusDays(offset)
            place.timesOn(day, day.atTime(12, 0).atZone(zone).offset.totalSeconds / 3600.0).values.map { minute ->
                day.atStartOfDay(zone).plusMinutes(minute.toLong()).toInstant().toEpochMilli()
            }
        }
    }
}

object UpdateSchedule {
    private const val DAILY = "app_update_daily"
    private const val NOW = "app_update_now"
    private const val INSTALL = "app_update_install"

    private fun net(wifiOnly: Boolean) = Constraints.Builder().setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED).build()

    /** Once a day; a change of the settings replaces it. */
    fun daily(context: Context, state: UpdateState) {
        val work = WorkManager.getInstance(context)
        if (!state.automatic) {
            work.cancelUniqueWork(DAILY)
            return
        }
        work.enqueueUniquePeriodicWork(
            DAILY, ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<UpdateWork>(24, TimeUnit.HOURS, 6, TimeUnit.HOURS).setConstraints(net(state.wifiOnly)).build(),
        )
    }

    /** The person asked, so any network will do. */
    fun now(context: Context) {
        UpdateStore.of(context).soon = true
        WorkManager.getInstance(context).enqueueUniqueWork(NOW, ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<UpdateWork>().setConstraints(net(false)).build())
    }

    /** «حدّث الآن»: brings the version on any network and installs it as soon as it is checked. */
    fun rightNow(context: Context) {
        UpdateStore.of(context).change { it.copy(now = true, stage = UpdateStage.LOOKING, refusal = null) }
        WorkManager.getInstance(context).enqueueUniqueWork(NOW, ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<UpdateWork>().setConstraints(net(false)).build())
    }

    private fun installer(afterMs: Long) =
        OneTimeWorkRequestBuilder<InstallWork>().setInitialDelay(afterMs.coerceAtLeast(0), TimeUnit.MILLISECONDS).build()

    fun install(context: Context, afterMs: Long = 0) {
        WorkManager.getInstance(context).enqueueUniqueWork(INSTALL, ExistingWorkPolicy.REPLACE, installer(afterMs))
    }

    /** From [InstallWork] itself: replacing would cancel the work that is just ending. */
    fun later(context: Context, afterMs: Long) {
        WorkManager.getInstance(context).enqueueUniqueWork(INSTALL, ExistingWorkPolicy.APPEND_OR_REPLACE, installer(afterMs))
    }

    /** The app was just left: do not wait for the night when the person asked for the update. */
    fun appClosed(context: Context) {
        val store = UpdateStore.of(context)
        if (store.soon && store.ready != null) install(context, afterMs = 5_000)
    }
}
