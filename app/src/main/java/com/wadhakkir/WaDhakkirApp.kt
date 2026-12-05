package com.wadhakkir

import android.app.Application
import com.wadhakkir.core.di.AppContainer
import com.wadhakkir.feature.quran.data.QuranSeeder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import com.wadhakkir.feature.azkar.data.AdhkarDependencies
import com.wadhakkir.feature.azkar.data.AdhkarReminderNotifier
import com.wadhakkir.feature.prayer.data.PrayerDependencies
import com.wadhakkir.feature.prayer.data.PrayerNotifier
import com.wadhakkir.feature.protectedday.platform.ProtectedDayRestrictionManager
import com.wadhakkir.feature.reminder.data.ReminderDependencies
import com.wadhakkir.feature.reminder.data.ReminderNotifier

class WaDhakkirApp : Application() {
    lateinit var container: AppContainer
        private set

    private companion object { const val SEED_TAG = "WaSeed" }

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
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
        ProtectedDayRestrictionManager(this, container.protectedDayRepository)
            .startMonitoring(container.appSelectionRepository.settings)

        PrayerNotifier(this).ensureChannel()
        PrayerDependencies.init(
            container.prayerRepository,
            container.prayerLocationPrefs,
            container.prayerReminderScheduler,
        )
        container.prayerReminderScheduler.scheduleNext()

        AdhkarReminderNotifier.ensureChannel(this)
        AdhkarDependencies.init(
            container.prayerRepository,
            container.prayerLocationPrefs,
            container.adhkarReminderPrefs,
            container.adhkarReminderScheduler,
        )
        container.adhkarReminderScheduler.scheduleNext()

        // One-time offline seed of bundled content (idempotent): Quran text + hadith library +
        // Posts/Intention content. Each seeder is isolated so one failure cannot block the others,
        // but failures are LOGGED (never silently swallowed) so a bad seed is observable in logcat
        // without leaking any user data.
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching { QuranSeeder(this@WaDhakkirApp, container.quranTextRepository).seedIfNeeded() }
                .onFailure { android.util.Log.e(SEED_TAG, "Quran seed failed: ${it.javaClass.simpleName}", it) }
            runCatching {
                com.wadhakkir.feature.hadith.data.HadithSeeder(this@WaDhakkirApp, container.hadithRepository).seedIfNeeded()
            }.onFailure { android.util.Log.e(SEED_TAG, "Hadith seed failed: ${it.javaClass.simpleName}", it) }
            runCatching {
                com.wadhakkir.feature.content.data.ContentSeeder(this@WaDhakkirApp, container.contentLibraryRepository).seedIfNeeded()
            }.onFailure { android.util.Log.e(SEED_TAG, "Content seed failed: ${it.javaClass.simpleName}", it) }
        }
    }
}
