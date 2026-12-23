package com.wadhakkir

import android.app.Application
import com.wadhakkir.core.di.AppContainer
import com.wadhakkir.core.notifications.NotificationGate
import com.wadhakkir.feature.quran.data.QuranSeeder
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import com.wadhakkir.feature.azkar.data.AdhkarDependencies
import com.wadhakkir.feature.azkar.data.AdhkarReminderNotifier
import com.wadhakkir.feature.prayer.data.PrayerDependencies
import com.wadhakkir.feature.prayer.data.PrayerNotifier
import com.wadhakkir.feature.reminder.data.ReminderDependencies
import com.wadhakkir.feature.reminder.data.ReminderNotifier

class WaDhakkirApp : Application() {
    lateinit var container: AppContainer
        private set

    // Background preparation only: a failure here is logged and must never keep the app from opening.
    private val applicationScope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO +
            CoroutineExceptionHandler { _, e -> android.util.Log.e("WaApp", "startup work failed", e) },
    )

    private companion object {
        const val TEXT_CLEANUP_KEY = "stored_text_cleanup_v1"
        const val SEED_TAG = "WaSeed"
    }

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        applicationScope.launch { com.wadhakkir.feature.worship.data.WorshipCatalog.restore(this@WaDhakkirApp) }
        applicationScope.launch { com.wadhakkir.feature.worship.data.WorshipLibraryStore.restore(this@WaDhakkirApp) }

        // Master notification switch (الإشعارات العامة). Seed the process-wide gate synchronously
        // BEFORE scheduling any alarm so a reboot / cold start honours "off" immediately; the
        // schedulers below all consult this gate.
        NotificationGate.masterEnabled = runBlocking { container.appPrefs.settings.first().notificationsEnabled }

        ReminderNotifier(this).ensureChannels()
        ReminderDependencies.init(
            container.reminderRepository,
            container.reminderAlarmScheduler,
            container.reminderNotifier,
        )
        // Let the general reminder optionally surface opted-in Posts/Intention/Good-Character
        // items (in addition to the 100 sentences). Content is never required: a null provider
        // simply keeps the sentence-only behaviour.
        ReminderDependencies.contentProvider =
            com.wadhakkir.feature.reminder.data.ContentNotificationProvider(container.contentLibraryRepository)
        // Preferred ayat are NOT a general reminder source in this release (posts only); the user's
        // choices stay saved in QuranNotifyPrefs.
        // One-time on upgrade to the posts-only release: remove a sentence/ayah reminder that an older
        // version may still have in the tray (same notification id). The cadence alarm is kept; from
        // now on it can only deliver posts.
        getSharedPreferences("release_migrations", MODE_PRIVATE).let { p ->
            if (!p.getBoolean("posts_only_general_stream", false)) {
                runCatching { container.reminderNotifier.cancelReminder() }
                p.edit().putBoolean("posts_only_general_stream", true).apply()
            }
        }
        // The Mushaf now ships inside the APK: remove a copy an earlier build may have downloaded, and its job.
        getSharedPreferences("release_migrations", MODE_PRIVATE).let { p ->
            if (!p.getBoolean("mushaf_bundled", false)) {
                runCatching {
                    androidx.work.WorkManager.getInstance(this).cancelUniqueWork("mushaf_package_download")
                    java.io.File(filesDir, "mushaf").deleteRecursively()
                }
                p.edit().putBoolean("mushaf_bundled", true).apply()
            }
        }
        ReminderDependencies.generalStream = container.generalStream
        ReminderDependencies.presenter = container.reminderPresenter
        // Deferrable, network-constrained content sync. Alarms (not WorkManager) drive reminder timing.
        com.wadhakkir.feature.content.sync.ContentSyncScheduler.schedulePeriodic(this)

        PrayerNotifier(this).ensureChannel()
        PrayerDependencies.init(
            container.prayerRepository,
            container.prayerLocationPrefs,
            container.prayerReminderScheduler,
        )

        com.wadhakkir.feature.worship.data.WorshipReminderNotifier.ensureChannel(this)
        com.wadhakkir.feature.worship.data.WorshipReminderDependencies.scheduler = container.worshipReminderScheduler

        AdhkarReminderNotifier.ensureChannel(this)
        AdhkarDependencies.init(
            container.prayerRepository,
            container.prayerLocationPrefs,
            container.adhkarReminderPrefs,
            container.adhkarReminderScheduler,
        )

        // Restore every enabled family on cold start, including the general reminder engine.
        applicationScope.launch { runCatching { container.notificationCoordinator.reconcile() } }

        // Keep the master gate in step with the stored preference, and re-apply every family
        // whenever it flips. Each scheduler respects both the gate and its own saved on/off state,
        // so turning the master off cancels all alarms and turning it back on restores them.
        applicationScope.launch {
            container.appPrefs.settings
                .map { it.notificationsEnabled }
                .distinctUntilChanged()
                .collect { enabled ->
                    NotificationGate.masterEnabled = enabled
                    runCatching { container.notificationCoordinator.reconcile() }
                }
        }

        // One-time offline seed of bundled content (idempotent): sura names + hadith library +
        // Posts/Intention content. Each seeder is isolated so one failure cannot block the others,
        // but failures are LOGGED (never silently swallowed) so a bad seed is observable in logcat
        // without leaking any user data.
        applicationScope.launch {
            runCatching { QuranSeeder(this@WaDhakkirApp, container.quranTextRepository).seedIfNeeded() }
                .onFailure { android.util.Log.e(SEED_TAG, "Sura names seed failed: ${it.javaClass.simpleName}", it) }
            runCatching {
                com.wadhakkir.feature.hadith.data.HadithSeeder(this@WaDhakkirApp, container.hadithRepository).seedIfNeeded()
            }.onFailure { android.util.Log.e(SEED_TAG, "Hadith seed failed: ${it.javaClass.simpleName}", it) }
            runCatching {
                com.wadhakkir.feature.content.data.ContentSeeder(this@WaDhakkirApp, container.contentLibraryRepository).seedIfNeeded()
            }.onFailure { android.util.Log.e(SEED_TAG, "Content seed failed: ${it.javaClass.simpleName}", it) }
            // One-time cleanup of text stored by earlier versions (literal "<br>" etc. in hadith and
            // content). Idempotent; the marker is written only after both passes succeed.
            val marker = getSharedPreferences("release_migrations", MODE_PRIVATE)
            if (!marker.getBoolean(TEXT_CLEANUP_KEY, false)) {
                runCatching {
                    container.hadithRepository.normalizeStoredText()
                    container.contentLibraryRepository.normalizeStoredText()
                    marker.edit().putBoolean(TEXT_CLEANUP_KEY, true).apply()
                }.onFailure { android.util.Log.e(SEED_TAG, "Text cleanup failed: ${it.javaClass.simpleName}", it) }
            }
        }
    }
}
