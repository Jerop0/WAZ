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

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        ReminderNotifier(this).ensureChannels()
        ReminderDependencies.init(
            container.reminderRepository,
            container.reminderAlarmScheduler,
            container.reminderNotifier,
        )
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
        // Posts content (three categories, owner-approved articles & videos).
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching { QuranSeeder(this@WaDhakkirApp, container.quranTextRepository).seedIfNeeded() }
            runCatching {
                com.wadhakkir.feature.hadith.data.HadithSeeder(this@WaDhakkirApp, container.hadithRepository).seedIfNeeded()
            }
            runCatching {
                com.wadhakkir.feature.content.data.ContentSeeder(this@WaDhakkirApp, container.contentLibraryRepository).seedIfNeeded()
            }
        }
    }
}
