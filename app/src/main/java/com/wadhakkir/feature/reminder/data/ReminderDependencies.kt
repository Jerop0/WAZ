package com.wadhakkir.feature.reminder.data

/**
 * Holds the reminder feature's runtime dependencies so receivers (which have no
 * constructor injection) can reach them without touching [com.wadhakkir.core.di.AppContainer].
 *
 * The integration agent initialises this object from the app process (typically
 * [com.wadhakkir.WaDhakkirApp.onCreate]) after wiring the Room DAO and DataStore.
 */
object ReminderDependencies {

    @Volatile
    var repository: ReminderRepository? = null

    @Volatile
    var scheduler: ReminderAlarmScheduler? = null

    @Volatile
    var notifier: ReminderNotifier? = null

    /** The general rotating stream: published posts only in this release. */
    @Volatile
    var generalStream: GeneralStream? = null

    /**
     * Initialise once per process. Called by the integration layer; safe to call
     * multiple times because the first call wins.
     */
    fun init(repository: ReminderRepository, scheduler: ReminderAlarmScheduler, notifier: ReminderNotifier) {
        if (this.repository == null) {
            this.repository = repository
            this.scheduler = scheduler
            this.notifier = notifier
        }
    }

    fun requireRepository(): ReminderRepository = repository
        ?: throw IllegalStateException("ReminderDependencies not initialised")

    fun requireScheduler(): ReminderAlarmScheduler = scheduler
        ?: throw IllegalStateException("ReminderDependencies not initialised")

    fun requireNotifier(): ReminderNotifier = notifier
        ?: throw IllegalStateException("ReminderDependencies not initialised")
}
