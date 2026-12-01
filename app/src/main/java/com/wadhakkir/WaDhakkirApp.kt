package com.wadhakkir

import android.app.Application
import com.wadhakkir.core.di.AppContainer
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
    }
}
