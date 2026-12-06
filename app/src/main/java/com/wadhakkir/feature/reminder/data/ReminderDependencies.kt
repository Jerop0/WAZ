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

    /**
     * Optional bridge to the offline content library. When set, the general reminder may
     * occasionally show an opted-in Post/Intention/Good-Character item alongside the 100
     * sentences. Null (e.g. a direct alarm before the app process is ready) simply means the
     * reminder falls back to the sentence catalog — content is never required for a reminder.
     */
    @Volatile
    var contentProvider: ContentNotificationProvider? = null

    /**
     * Optional bridge to the user's preferred Quran ayat ("أولوية التذكير"). When set and the
     * user has marked any ayah, those coherent passages are blended into the reminder pool with a
     * higher chance than ordinary content. Null simply means no ayah is offered.
     */
    @Volatile
    var quranProvider: com.wadhakkir.feature.quran.data.QuranNotificationProvider? = null

    /** The general rotating stream (adhkar / prayer / hereafter / work-rizq / intention + posts). */
    @Volatile
    var generalStream: GeneralStream? = null

    /** Single delivery seam: floating card or ordinary notification. */
    @Volatile
    var presenter: ReminderPresenter? = null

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
