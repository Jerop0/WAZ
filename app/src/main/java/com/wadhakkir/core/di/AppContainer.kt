package com.wadhakkir.core.di

import android.content.Context
import android.net.ConnectivityManager
import androidx.room.Room
import com.wadhakkir.core.data.db.ALL_MIGRATIONS
import com.wadhakkir.core.data.db.WaDhakkirDatabase
import com.wadhakkir.core.data.prefs.AppPrefs
import com.wadhakkir.core.notifications.NotificationCoordinator
import com.wadhakkir.core.notifications.keepRunning
import com.wadhakkir.feature.accountability.data.AccountabilityRepository
import com.wadhakkir.feature.adhkar.data.DhikrRepository
import com.wadhakkir.feature.availability.data.AvailabilityRepository
import com.wadhakkir.feature.azkar.data.AdhkarProgressPrefs
import com.wadhakkir.feature.azkar.data.AzkarRepository
import com.wadhakkir.feature.content.data.ContentLibraryRepository
import com.wadhakkir.feature.content.data.ContentRepository
import com.wadhakkir.feature.content.sync.ContentSyncEngine
import com.wadhakkir.feature.content.sync.ContentSyncPrefs
import com.wadhakkir.feature.content.sync.HttpContentApi
import com.wadhakkir.feature.content.sync.HttpMediaFetcher
import com.wadhakkir.feature.content.sync.MediaCache
import com.wadhakkir.feature.content.sync.RoomMediaIndex
import com.wadhakkir.feature.content.sync.RoomSyncStore
import com.wadhakkir.feature.hadith.data.HadithRepository
import com.wadhakkir.feature.learning.data.LearningResourceRepository
import com.wadhakkir.feature.prayer.data.CityRepository
import com.wadhakkir.feature.prayer.data.PrayerLearningRepository
import com.wadhakkir.feature.prayer.data.PrayerLocationPrefs
import com.wadhakkir.feature.prayer.data.PrayerReminderScheduler
import com.wadhakkir.feature.prayer.data.PrayerRepository
import com.wadhakkir.feature.protectedday.data.AppSelectionRepository
import com.wadhakkir.feature.protectedday.data.ProtectedDayRepository
import com.wadhakkir.feature.protectedday.platform.ProtectedDayRestrictionManager
import com.wadhakkir.feature.protectedday.platform.UnlockReminderManager
import com.wadhakkir.feature.purpose.data.PurposeRepository
import com.wadhakkir.feature.quran.data.DailyQuranRepository
import com.wadhakkir.feature.quran.data.QuranBookmarkRepository
import com.wadhakkir.feature.quran.data.QuranNotifyPrefs
import com.wadhakkir.feature.quran.data.QuranTextRepository
import com.wadhakkir.feature.reminder.data.GeneralStream
import com.wadhakkir.feature.reminder.data.NotificationHistoryStore
import com.wadhakkir.feature.reminder.data.ReminderAlarmScheduler
import com.wadhakkir.feature.reminder.data.ReminderNotifier
import com.wadhakkir.feature.reminder.data.ReminderPreferencesRepository
import com.wadhakkir.feature.reminder.data.ReminderRepository
import com.wadhakkir.feature.tasks.data.TaskRepository
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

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

    /** Reads the approximate position again when the app opens, for a place that was chosen automatically. */
    val autoPlace: com.wadhakkir.feature.prayer.data.AutoPlace =
        com.wadhakkir.feature.prayer.data.AutoPlace(context, prayerLocationPrefs, cityRepository)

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

    val adhkarProgressPrefs: AdhkarProgressPrefs = AdhkarProgressPrefs(context)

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

    // --- the Mushaf (1.2.0): the user's marks, the plan of the wird, and what was learned by heart. All of it stays on the phone. ---
    val quranMarks = com.wadhakkir.feature.quran.marks.QuranMarksRepository(database.quranMarkDao())
    val memorisePrefs = com.wadhakkir.feature.quran.memorise.MemorisePrefs(context)
    val khatmaReminder = com.wadhakkir.feature.quran.khatma.KhatmaReminder(context)
    private val khatmaScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO + com.wadhakkir.core.notifications.keepRunningHandler("WaQuran"))
    val khatmaRepository = com.wadhakkir.feature.quran.khatma.KhatmaRepository(
        com.wadhakkir.feature.quran.khatma.KhatmaPrefs(context), dailyQuranRepository, database.quranTotalsDao(), memorisePrefs.pages, { madinahIndex },
    ) { khatmaScope.launch { com.wadhakkir.core.notifications.keepRunning("WaQuran", "reminder") { khatmaReminder.schedule() } } }

    val dhikrRepository: DhikrRepository = DhikrRepository(database.dhikrDao())

    /** The numbers of the counter. */
    val tasbih = com.wadhakkir.feature.adhkar.data.TasbihStore(context)

    val learningResourceRepository: LearningResourceRepository = LearningResourceRepository(database.learningResourceDao())

    val reminderSentenceDao: com.wadhakkir.feature.reminder.data.ReminderSentenceDao = database.reminderSentenceDao()

    val reminderPrefs: ReminderPreferencesRepository = ReminderPreferencesRepository(context)

    val reminderRepository: ReminderRepository = ReminderRepository(
        reminderPrefs,
        reminderSentenceDao,
    )

    val reminderAlarmScheduler: ReminderAlarmScheduler = ReminderAlarmScheduler(context)

    val reminderNotifier: ReminderNotifier = ReminderNotifier(context)

    /** Local-only delivery history, deferred queue and category switches of the general stream. */
    val notificationHistoryStore: NotificationHistoryStore = NotificationHistoryStore(context, database.deliveryHistoryDao())

    val generalStream: GeneralStream = GeneralStream(
        history = notificationHistoryStore,
        content = contentLibraryRepository,
    )

    /** Starred adhkar (by Hisn number). */
    val adhkarFavorites: com.wadhakkir.feature.azkar.data.AdhkarFavorites = com.wadhakkir.feature.azkar.data.AdhkarFavorites(context)

    /** Ramadan dates (cached server copy, else bundled) and the user's private preparation plan. */
    val ramadanRepository: com.wadhakkir.feature.ramadan.data.RamadanRepository =
        com.wadhakkir.feature.ramadan.data.RamadanRepository(context, database.ramadanDao())

    // --- versioned content platform (offline-first; the network is only touched by sync) ---------
    val contentSyncPrefs: ContentSyncPrefs = ContentSyncPrefs(context)

    val contentSyncEngine: ContentSyncEngine = ContentSyncEngine(
        store = RoomSyncStore(contentLibraryRepository),
        api = HttpContentApi(),
        etags = contentSyncPrefs,
        onFreshContent = { keys -> generalStream.enqueueFresh(keys, System.currentTimeMillis()) },
        onRemovedContent = { ids -> generalStream.forget(ids) },
        // Fresh posts wait for the next morning or evening post, resends included.
    )

    val mediaCache: MediaCache = MediaCache(
        root = File(context.applicationContext.filesDir, "content_media"),
        index = RoomMediaIndex(contentLibraryRepository),
        fetcher = HttpMediaFetcher(),
        isUnmetered = { isUnmeteredNetwork(context.applicationContext) },
        wifiOnly = { contentSyncPrefs.wifiOnlyMediaOnce() },
        isConnected = { isConnectedNetwork(context.applicationContext) },
    )

    private val fastingPrefs = com.wadhakkir.feature.fasting.data.FastingPrefs(context)

    /** Every choice about the alerts goes through here, from the settings and from the first opening. */
    val alertChoices: com.wadhakkir.feature.alerts.AlertChoices =
        com.wadhakkir.feature.alerts.AlertChoices(appPrefs, adhanPrefs, prayerLocationPrefs, fastingPrefs)

    val fastingRepository: com.wadhakkir.feature.fasting.data.FastingRepository =
        com.wadhakkir.feature.fasting.data.FastingRepository(
            context, fastingPrefs, ramadanRepository,
        ) { appPrefs.settings.first().hijriAdjustment }

    val fastingScheduler: com.wadhakkir.feature.fasting.data.FastingReminderScheduler =
        com.wadhakkir.feature.fasting.data.FastingReminderScheduler(context, fastingRepository, prayerLocationPrefs)

    /** The Hijri date and the Ramadan countdown, where the user chose to see them. */
    val dayDisplay = com.wadhakkir.feature.hijri.data.DayDisplay(
        context, ramadanRepository,
        com.wadhakkir.feature.hijri.data.PhoneSources(
            { prayerLocationPrefs.location.first() }, { appPrefs.settings.first().use24hTime }, prayerRepository,
            { azkarRepository.fullChapters().flatMap { it.items } },
        ),
    ) { appPrefs.settings.first().hijriAdjustment }

    val notificationCoordinator: NotificationCoordinator = NotificationCoordinator(
        context = context,
        appPrefs = appPrefs,
        reminderScheduler = reminderAlarmScheduler,
        adhanPrefs = adhanPrefs,
        locationPrefs = prayerLocationPrefs,
        prayerScheduler = prayerReminderScheduler,
        adhanScheduler = adhanScheduler,
        fastingScheduler = fastingScheduler,
        khatmaReminder = khatmaReminder,
        dayDisplay = dayDisplay,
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
