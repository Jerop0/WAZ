package com.wadhakkir.core.di

import kotlinx.coroutines.flow.first
import android.content.Context
import android.net.ConnectivityManager
import java.io.File
import androidx.room.Room
import com.wadhakkir.core.data.db.ALL_MIGRATIONS
import com.wadhakkir.core.data.db.WaDhakkirDatabase
import com.wadhakkir.core.data.prefs.AppPrefs
import com.wadhakkir.core.notifications.NotificationCoordinator
import com.wadhakkir.feature.adhkar.data.DhikrRepository
import com.wadhakkir.feature.availability.data.AvailabilityRepository
import com.wadhakkir.feature.content.data.ContentRepository
import com.wadhakkir.feature.focus.data.FocusRepository
import com.wadhakkir.feature.focus.platform.AndroidFocusServiceController
import com.wadhakkir.feature.learning.data.LearningResourceRepository
import com.wadhakkir.feature.accountability.data.AccountabilityRepository
import com.wadhakkir.feature.azkar.data.AdhkarProgressPrefs
import com.wadhakkir.feature.azkar.data.AdhkarReminderPrefs
import com.wadhakkir.feature.azkar.data.AdhkarReminderScheduler
import com.wadhakkir.feature.azkar.data.AzkarRepository
import com.wadhakkir.feature.content.data.ContentLibraryRepository
import com.wadhakkir.feature.hadith.data.HadithRepository
import com.wadhakkir.feature.prayer.data.CityRepository
import com.wadhakkir.feature.prayer.data.PrayerLearningRepository
import com.wadhakkir.feature.prayer.data.PrayerLocationPrefs
import com.wadhakkir.feature.prayer.data.PrayerRepository
import com.wadhakkir.feature.prayer.data.PrayerReminderScheduler
import com.wadhakkir.feature.quran.data.QuranBookmarkRepository
import com.wadhakkir.feature.quran.data.QuranNotifyPrefs
import com.wadhakkir.feature.quran.data.QuranTextRepository
import com.wadhakkir.feature.protectedday.data.AppSelectionRepository
import com.wadhakkir.feature.protectedday.data.ProtectedDayRepository
import com.wadhakkir.feature.protectedday.platform.ProtectedDayRestrictionManager
import com.wadhakkir.feature.protectedday.platform.UnlockReminderManager
import com.wadhakkir.feature.purpose.data.PurposeRepository
import com.wadhakkir.feature.quran.data.DailyQuranRepository
import com.wadhakkir.feature.content.sync.ContentSyncEngine
import com.wadhakkir.feature.content.sync.ContentSyncPrefs
import com.wadhakkir.feature.content.sync.HttpContentApi
import com.wadhakkir.feature.content.sync.HttpMediaFetcher
import com.wadhakkir.feature.content.sync.MediaCache
import com.wadhakkir.feature.content.sync.RoomMediaIndex
import com.wadhakkir.feature.content.sync.RoomSyncStore
import com.wadhakkir.feature.reminder.data.GeneralStream
import com.wadhakkir.feature.reminder.data.NotificationHistoryStore
import com.wadhakkir.feature.reminder.data.ReminderAlarmScheduler
import com.wadhakkir.feature.reminder.data.ReminderDependencies
import com.wadhakkir.feature.reminder.data.ReminderPresenter
import com.wadhakkir.feature.reminder.data.ReminderNotifier
import com.wadhakkir.feature.reminder.data.ReminderPreferencesRepository
import com.wadhakkir.feature.reminder.data.ReminderRepository
import com.wadhakkir.feature.tasks.data.TaskRepository

/**
 * Manual dependency container (ADR-004). One instance per process, created in
 * WaDhakkirApp. Feature repositories are added here as their sections are built.
 */
class AppContainer(context: Context) {

    private val database: WaDhakkirDatabase = Room.databaseBuilder(
        context.applicationContext,
        WaDhakkirDatabase::class.java,
        WaDhakkirDatabase.NAME,
    )
        // Non-destructive migrations only. We deliberately do NOT call
        // fallbackToDestructiveMigration(): user data must survive every upgrade.
        .addMigrations(*ALL_MIGRATIONS)
        .build()

    val appPrefs: AppPrefs = AppPrefs(context)

    val purposeRepository: PurposeRepository =
        PurposeRepository(database.purposeDao(), database.reflectionDao())

    val taskRepository: TaskRepository = TaskRepository(database.taskDao())

    val contentRepository: ContentRepository = ContentRepository(database.contentDao())

    val focusRepository: FocusRepository = FocusRepository(
        dao = database.focusDao(),
        serviceController = AndroidFocusServiceController(context.applicationContext),
    )

    val availabilityRepository: AvailabilityRepository = AvailabilityRepository(database.availabilityDao())

    val protectedDayRepository: ProtectedDayRepository = ProtectedDayRepository(database.protectedDayDao())

    val protectedDayRestrictionManager: ProtectedDayRestrictionManager =
        ProtectedDayRestrictionManager(context, protectedDayRepository)

    val unlockReminderManager: UnlockReminderManager = UnlockReminderManager(context, protectedDayRepository)

    val appSelectionRepository: AppSelectionRepository = AppSelectionRepository(context)

    val prayerRepository: PrayerRepository = PrayerRepository(database.prayerDao())

    val cityRepository: CityRepository = CityRepository(context)

    val prayerLearningRepository: PrayerLearningRepository = PrayerLearningRepository(context)

    val prayerLocationPrefs: PrayerLocationPrefs = PrayerLocationPrefs(context)

    val adhanPrefs: com.wadhakkir.feature.prayer.data.AdhanPrefs = com.wadhakkir.feature.prayer.data.AdhanPrefs(context)

    val prayerReminderScheduler: PrayerReminderScheduler =
        PrayerReminderScheduler(context, prayerRepository, prayerLocationPrefs) { adhanPrefs.settings.first() }

    val adhanScheduler: com.wadhakkir.feature.prayer.data.AdhanScheduler =
        com.wadhakkir.feature.prayer.data.AdhanScheduler(context, prayerRepository, prayerLocationPrefs, adhanPrefs)

    val contentLibraryRepository: ContentLibraryRepository =
        ContentLibraryRepository(database.contentLibraryDao())

    val accountabilityRepository: AccountabilityRepository =
        AccountabilityRepository(database.accountabilityDao())

    val hadithRepository: HadithRepository = HadithRepository(database.hadithDao())

    val azkarRepository: AzkarRepository = AzkarRepository(context)

    val adhkarReminderPrefs: AdhkarReminderPrefs = AdhkarReminderPrefs(context)
    val adhkarProgressPrefs: AdhkarProgressPrefs = AdhkarProgressPrefs(context)

    val adhkarReminderScheduler: AdhkarReminderScheduler =
        AdhkarReminderScheduler(context, prayerRepository, prayerLocationPrefs, adhkarReminderPrefs)

    val quranTextRepository: QuranTextRepository = QuranTextRepository(database.quranTextDao())

    val quranBookmarkRepository: QuranBookmarkRepository = QuranBookmarkRepository(database.quranBookmarkDao())
    val quranNotifyPrefs: QuranNotifyPrefs = QuranNotifyPrefs(context)
    val mushafPrefs: com.wadhakkir.feature.quran.data.MushafPrefs = com.wadhakkir.feature.quran.data.MushafPrefs(context)
    /**
     * Madinah Mushaf page references (604 pages) for the text reader: page numbers and page/juz navigation.
     * About 6 KB, parsed lazily on first use (off the main thread by its callers).
     */
    val madinahIndex: com.wadhakkir.feature.quran.domain.MadinahPageIndex by lazy {
        context.applicationContext.assets.open(com.wadhakkir.feature.quran.domain.MadinahPageIndex.ASSET_PATH)
            .bufferedReader().use { com.wadhakkir.feature.quran.domain.MadinahPageIndex.parse(it.readText()) }
    }

    val dailyQuranRepository: DailyQuranRepository = DailyQuranRepository(database.dailyQuranDao())

    val dhikrRepository: DhikrRepository = DhikrRepository(database.dhikrDao())

    val learningResourceRepository: LearningResourceRepository = LearningResourceRepository(database.learningResourceDao())

    val reminderSentenceDao: com.wadhakkir.feature.reminder.data.ReminderSentenceDao = database.reminderSentenceDao()

    val reminderPrefs: ReminderPreferencesRepository = ReminderPreferencesRepository(context)

    val reminderRepository: ReminderRepository = ReminderRepository(
        reminderPrefs,
        reminderSentenceDao,
    )

    val reminderAlarmScheduler: ReminderAlarmScheduler = ReminderAlarmScheduler(context, reminderRepository)

    val reminderNotifier: ReminderNotifier = ReminderNotifier(context)

    /** Local-only delivery history, deferred queue and category switches of the general stream. */
    val notificationHistoryStore: NotificationHistoryStore = NotificationHistoryStore(context, database.deliveryHistoryDao())

    val generalStream: GeneralStream = GeneralStream(
        history = notificationHistoryStore,
        content = contentLibraryRepository,
        prefs = reminderPrefs,
    )

    val reminderPresenter: ReminderPresenter = ReminderPresenter(context, appPrefs, reminderNotifier)

    /** Starred adhkar (by Hisn number). */
    val adhkarFavorites: com.wadhakkir.feature.azkar.data.AdhkarFavorites = com.wadhakkir.feature.azkar.data.AdhkarFavorites(context)

    /** Ramadan dates (cached server copy, else bundled) and the user's private preparation plan. */
    val ramadanRepository: com.wadhakkir.feature.ramadan.data.RamadanRepository =
        com.wadhakkir.feature.ramadan.data.RamadanRepository(context, database.ramadanDao())

    /** Explicit resend events are shown right after the sync that brings them, one notification each. */
    val resendDelivery: com.wadhakkir.feature.reminder.data.ResendDelivery =
        com.wadhakkir.feature.reminder.data.ResendDelivery(generalStream, reminderPresenter, reminderRepository)

    // --- versioned content platform (offline-first; the network is only touched by sync) ---------
    val contentSyncPrefs: ContentSyncPrefs = ContentSyncPrefs(context)

    val contentSyncEngine: ContentSyncEngine = ContentSyncEngine(
        store = RoomSyncStore(contentLibraryRepository),
        api = HttpContentApi(),
        etags = contentSyncPrefs,
        onFreshContent = { keys -> generalStream.enqueueFresh(keys, System.currentTimeMillis()) },
        onRemovedContent = { ids -> generalStream.forget(ids) },
        // Fresh posts wait for the scheduled evening slot, including resends.
    )

    val mediaCache: MediaCache = MediaCache(
        root = File(context.applicationContext.filesDir, "content_media"),
        index = RoomMediaIndex(contentLibraryRepository),
        fetcher = HttpMediaFetcher(),
        isUnmetered = { isUnmeteredNetwork(context.applicationContext) },
        wifiOnly = { contentSyncPrefs.wifiOnlyMediaOnce() },
        isConnected = { isConnectedNetwork(context.applicationContext) },
    )

    val fastingRepository: com.wadhakkir.feature.fasting.data.FastingRepository =
        com.wadhakkir.feature.fasting.data.FastingRepository(
            context, com.wadhakkir.feature.fasting.data.FastingPrefs(context), ramadanRepository,
        ) { appPrefs.settings.first().hijriAdjustment }

    val fastingScheduler: com.wadhakkir.feature.fasting.data.FastingReminderScheduler =
        com.wadhakkir.feature.fasting.data.FastingReminderScheduler(context, fastingRepository, prayerLocationPrefs)

    val worshipReminderPrefs = com.wadhakkir.feature.worship.data.WorshipReminderPrefs(context)
    val worshipReminderScheduler = com.wadhakkir.feature.worship.data.WorshipReminderScheduler(
        context, worshipReminderPrefs, prayerRepository, prayerLocationPrefs,
    ) { runCatching { reminderRepository.settings.first() }.getOrNull() }

    val notificationCoordinator: NotificationCoordinator = NotificationCoordinator(
        context = context,
        appPrefs = appPrefs,
        reminderRepository = reminderRepository,
        reminderScheduler = reminderAlarmScheduler,
        reminderNotifier = reminderNotifier,
        prayerScheduler = prayerReminderScheduler,
        adhkarScheduler = adhkarReminderScheduler,
        adhanScheduler = adhanScheduler,
        fastingScheduler = fastingScheduler,
        worshipScheduler = worshipReminderScheduler,
    )

    /** True only with a validated internet connection: no transfer is ever attempted offline. */
    private fun isConnectedNetwork(appContext: Context): Boolean {
        val connectivity = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = connectivity.getNetworkCapabilities(connectivity.activeNetwork) ?: return false
        return caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    private fun isUnmeteredNetwork(appContext: Context): Boolean {
        val connectivity = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        return !connectivity.isActiveNetworkMetered
    }
}
