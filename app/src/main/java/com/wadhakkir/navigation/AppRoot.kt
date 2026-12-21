package com.wadhakkir.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.di.AppContainer
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.adhkar.domain.DhikrTapMode
import com.wadhakkir.feature.adhkar.ui.MyWirdScreen
import com.wadhakkir.feature.adhkar.ui.MyWirdViewModel
import com.wadhakkir.feature.adhkar.ui.dhikrtap.DhikrTapEntryScreen
import com.wadhakkir.feature.adhkar.ui.dhikrtap.DhikrTapEntryViewModel
import com.wadhakkir.feature.adhkar.ui.dhikrtap.DhikrTapGameScreen
import com.wadhakkir.feature.adhkar.ui.dhikrtap.DhikrTapGameViewModel
import com.wadhakkir.feature.availability.ui.AvailabilityScreen
import com.wadhakkir.feature.availability.ui.AvailabilityViewModel
import com.wadhakkir.feature.focus.ui.FocusScreen
import com.wadhakkir.feature.focus.ui.FocusViewModel
import com.wadhakkir.feature.hijri.ui.HijriCalendarScreen
import com.wadhakkir.feature.hijri.ui.HijriCalendarViewModel
import com.wadhakkir.feature.content.data.ContentSection
import com.wadhakkir.feature.content.data.UnifiedFeed
import com.wadhakkir.feature.library.ui.ContentDetailScreen
import com.wadhakkir.feature.library.ui.ContentDetailViewModel
import com.wadhakkir.feature.library.ui.ContentSectionScreen
import com.wadhakkir.feature.library.ui.ContentSectionViewModel
import com.wadhakkir.feature.azkar.ui.AzkarListScreen
import com.wadhakkir.feature.azkar.ui.AzkarRemindersViewModel
import com.wadhakkir.feature.azkar.ui.AzkarSectionScreen
import com.wadhakkir.feature.azkar.ui.AzkarSectionViewModel
import com.wadhakkir.feature.hadith.ui.HadithListScreen
import com.wadhakkir.feature.hadith.ui.HadithListViewModel
import com.wadhakkir.feature.hadith.ui.HadithDetailScreen
import com.wadhakkir.feature.hadith.ui.HadithDetailViewModel
import com.wadhakkir.feature.quran.ui.QuranBookmarksScreen
import com.wadhakkir.feature.quran.ui.QuranBookmarksViewModel
import com.wadhakkir.feature.quran.ui.QuranReaderScreen
import com.wadhakkir.feature.quran.ui.QuranReaderViewModel
import com.wadhakkir.feature.quran.ui.QuranSurahListScreen
import com.wadhakkir.feature.quran.ui.QuranSurahListViewModel
import com.wadhakkir.feature.learning.ui.LearningSessionScreen
import com.wadhakkir.feature.learning.ui.LearningSessionViewModel
import com.wadhakkir.feature.more.MoreScreen
import com.wadhakkir.feature.worship.ui.WorshipHubScreen
import com.wadhakkir.feature.mytime.MyTimeScreen
import com.wadhakkir.feature.mytime.MyTimeViewModel
import com.wadhakkir.feature.intro.IntroScreen
import com.wadhakkir.feature.intro.IntroViewModel
import com.wadhakkir.feature.prayer.ui.PrayerTrackerScreen
import com.wadhakkir.feature.prayer.ui.PrayerTrackerViewModel
import com.wadhakkir.feature.prayer.ui.PrayerLearningScreen
import com.wadhakkir.feature.prayer.ui.PrayerLearningCategoryScreen
import com.wadhakkir.feature.protectedday.ui.CarryForwardScreen
import com.wadhakkir.feature.protectedday.ui.CarryForwardViewModel
import com.wadhakkir.feature.protectedday.ui.TemplateEditorScreen
import com.wadhakkir.feature.protectedday.ui.TemplateEditorViewModel
import com.wadhakkir.feature.protectedday.ui.TodayCommitmentsScreen
import com.wadhakkir.feature.protectedday.ui.TodayCommitmentsViewModel
import com.wadhakkir.feature.purpose.data.PurposeLevel
import com.wadhakkir.feature.purpose.ui.ArchivedGoalsScreen
import com.wadhakkir.feature.purpose.ui.ArchivedGoalsViewModel
import com.wadhakkir.feature.purpose.ui.GoalDetailScreen
import com.wadhakkir.feature.purpose.ui.GoalDetailViewModel
import com.wadhakkir.feature.purpose.ui.GoalEditorScreen
import com.wadhakkir.feature.purpose.ui.GoalEditorViewModel
import com.wadhakkir.feature.purpose.ui.PurposeHubScreen
import com.wadhakkir.feature.purpose.ui.PurposeHubViewModel
import com.wadhakkir.feature.purpose.ui.ReflectionScreen
import com.wadhakkir.feature.purpose.ui.ReflectionViewModel
import com.wadhakkir.feature.quran.ui.DailyQuranScreen
import com.wadhakkir.feature.quran.ui.DailyQuranViewModel
import com.wadhakkir.feature.reminder.ui.ReminderScreen
import com.wadhakkir.feature.reminder.ui.ReminderViewModel
import com.wadhakkir.feature.settings.SettingsScreen
import com.wadhakkir.feature.settings.SettingsViewModel
import com.wadhakkir.feature.tasks.ui.ArchivedTasksScreen
import com.wadhakkir.feature.tasks.ui.ArchivedTasksViewModel
import com.wadhakkir.feature.tasks.ui.TaskEditorScreen
import com.wadhakkir.feature.tasks.ui.TaskEditorViewModel
import com.wadhakkir.feature.today.TodayScreen
import com.wadhakkir.feature.today.TodayViewModel

/** Creates a ViewModel scoped to the current destination from a plain constructor call. */
@Composable
private inline fun <reified VM : ViewModel> rememberVm(crossinline create: () -> VM): VM =
    viewModel(factory = viewModelFactory { initializer { create() } })

private val tabRoutes = TopDestination.entries.map { it.route }.toSet()

@Composable
fun AppRoot(
    container: AppContainer,
    startOnboarding: Boolean,
    initialRoute: String? = null,
    initialRouteNonce: Int = 0,
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()

    // Deep-link from a notification tap. On a COLD start the NavHost graph is not set yet when this
    // first composes, so navigating immediately throws "no graph set" and the runCatching below
    // would silently drop the deep link — the tap would land on the default screen instead of the
    // intended item. Hold the requested route and consume it only once the graph is ready (the back
    // stack has a current entry). The nonce re-arms it so the same route can be reopened on a later
    // tap, and warm starts (onNewIntent bumps the nonce) navigate at once because the graph is set.
    val pendingDeepLink = remember { mutableStateOf(initialRoute) }
    LaunchedEffect(initialRoute, initialRouteNonce) { pendingDeepLink.value = initialRoute }
    LaunchedEffect(backStackEntry, pendingDeepLink.value) {
        val route = pendingDeepLink.value ?: return@LaunchedEffect
        if (backStackEntry != null) {
            runCatching { navController.navigate(route) }
            pendingDeepLink.value = null
        }
    }
    // Captured once: changing NavHost's start destination later would reset navigation.
    val start = remember { if (startOnboarding) Routes.ONBOARDING else TopDestination.TODAY.route }
    val repo = container.purposeRepository
    val tasks = container.taskRepository
    val content = container.contentRepository
    val focus = container.focusRepository
    val availability = container.availabilityRepository
    val protectedDay = container.protectedDayRepository
    val prayer = container.prayerRepository
    val dailyQuran = container.dailyQuranRepository
    val dhikr = container.dhikrRepository
    val learning = container.learningResourceRepository
    val reminder = container.reminderRepository
    val reminderScheduler = container.reminderAlarmScheduler
    val reminderNotifier = container.reminderNotifier
    val settingsFlow = container.appPrefs.settings
    val scope = rememberCoroutineScope()
    val currentRoute = backStackEntry?.destination?.route
    // The seasonal tab's label follows the local Ramadan phase of the user's chosen region.
    val ramadanDates by container.ramadanRepository.dates.collectAsStateWithLifecycle()
    val ramadanRegionId by container.ramadanRepository.regionId.collectAsStateWithLifecycle()
    val ramadanTitle = ramadanDates.region(ramadanRegionId).let { region ->
        val calendar = com.wadhakkir.feature.ramadan.domain.RamadanCalendar
        calendar.title(calendar.phase(region, region?.let { calendar.today(it, System.currentTimeMillis()) } ?: java.time.LocalDate.now()))
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (currentRoute in tabRoutes) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    TopDestination.entries.forEach { dest ->
                        NavigationBarItem(
                            selected = currentRoute == dest.route,
                            onClick = { navController.openTab(dest) },
                            icon = { Icon(dest.icon, contentDescription = null) },
                            label = { Text(if (dest == TopDestination.RAMADAN) ramadanTitle else dest.labelAr) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = WaTheme.colors.surfaceSecondary,
                            ),
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        // Screens draw their own top bar (status-bar inset); only the bottom is padded here.
        Box(Modifier.fillMaxSize().padding(bottom = innerPadding.calculateBottomPadding())) {
            NavHost(navController = navController, startDestination = start) {

                composable(
                    Routes.ONBOARDING,
                    arguments = listOf(navArgument("replay") { type = NavType.BoolType; defaultValue = false }),
                ) {
                    val vm = rememberVm { IntroViewModel(container.appPrefs) }
                    IntroScreen(vm, onEnter = {
                        navController.navigate(TopDestination.TODAY.route) {
                            popUpTo(navController.graph.id) { inclusive = true }
                        }
                    })
                }

                composable(TopDestination.TODAY.route) {
                    val vm = rememberVm {
                        TodayViewModel(
                            content, prayer,
                            container.accountabilityRepository, container.hadithRepository,
                            settingsFlow,
                            appPrefs = container.appPrefs,
                            notificationCoordinator = container.notificationCoordinator,
                        )
                    }
                    val worshipVm = rememberVm {
                        com.wadhakkir.feature.today.TodayWorshipViewModel(
                            prayers = prayer,
                            location = container.prayerLocationPrefs.location,
                            settings = settingsFlow,
                            quran = dailyQuran,
                            dhikr = dhikr,
                            progress = container.adhkarProgressPrefs,
                            azkar = container.azkarRepository,
                            content = container.contentLibraryRepository,
                        )
                    }
                    val fastingVm = rememberVm {
                        com.wadhakkir.feature.fasting.ui.FastingCardViewModel(
                            container.fastingRepository, container.fastingScheduler, container.ramadanRepository,
                        )
                    }
                    TodayScreen(
                        viewModel = vm,
                        worshipViewModel = worshipVm,
                        fastingViewModel = fastingVm,
                        onOpenFasting = { navController.navigate(Routes.FASTING) },
                        onOpenItem = { navController.navigate(Routes.contentDetail(it)) },
                        onReadQuran = { navController.navigate(Routes.QURAN_SURAHS) },
                        onOpenQuranPlan = { navController.navigate(Routes.DAILY_QURAN) },
                        onOpenAdhkar = { navController.navigate(Routes.adhkarSection(it)) },
                        onOpenMyWird = { navController.navigate(Routes.MY_WIRD) },
                        prayerLocation = container.prayerLocationPrefs.location,
                        onOpenPrayer = { navController.navigate(Routes.PRAYER_TRACKER) },
                        onOpenAlerts = { navController.navigate(Routes.NOTIFICATIONS) },
                        onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                        onOpenMore = { navController.navigate(Routes.MORE) },
                        onOpenHijriCalendar = { navController.navigate(Routes.HIJRI_CALENDAR) },
                        onOpenQuranAt = { surah, ayah -> navController.navigate(Routes.quranReader(surah, ayah)) },
                        onOpenHadith = { navController.navigate(Routes.HADITH_LIST) },
                    )
                }

                composable(TopDestination.WORSHIP.route) {
                    WorshipHubScreen(
                        onOpenQuran = { navController.navigate(Routes.QURAN_SURAHS) },
                        onOpenHadith = { navController.navigate(Routes.HADITH_LIST) },
                        onOpenNames = { navController.navigate("worship/names") },
                        onOpenIntentions = { navController.navigate("worship/intentions") },
                        onOpenFasting = { navController.navigate(Routes.FASTING) },
                        onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                        onOpenPrayer = { navController.navigate(Routes.PRAYER_TRACKER) },
                        onOpenAdhkar = { navController.navigate(Routes.ADHKAR) },
                        onOpenMore = { navController.navigate(Routes.MORE) },
                        onOpenWorshipGroup = { navController.navigate("worship/group/$it") },
                        onOpenWorshipReminders = { navController.navigate("worship/reminders") },
                    )
                }

                composable("worship/reminders") {
                    val scope = androidx.compose.runtime.rememberCoroutineScope()
                    val location by container.prayerLocationPrefs.location.collectAsState(initial = null)
                    com.wadhakkir.feature.worship.ui.WorshipRemindersScreen(
                        prefs = container.worshipReminderPrefs,
                        cityConfigured = location?.isConfigured == true,
                        onChanged = {
                            scope.launch(kotlinx.coroutines.Dispatchers.IO) { runCatching { container.worshipReminderScheduler.scheduleNext() } }
                        },
                        onBack = { navController.popBackStack() },
                    )
                }

                composable("worship/group/{index}") { entry ->
                    com.wadhakkir.feature.worship.ui.WorshipGroupScreen(
                        index = entry.arguments?.getString("index")?.toIntOrNull() ?: 0,
                        onOpenItem = { navController.navigate("worship/item/$it") },
                        onBack = { navController.popBackStack() },
                    )
                }
                composable("worship/item/{id}") { entry ->
                    com.wadhakkir.feature.worship.ui.WorshipItemsScreen(
                        ids = listOfNotNull(entry.arguments?.getString("id")),
                        onOpenItem = { navController.navigate("worship/item/$it") },
                        onBack = { navController.popBackStack() },
                    )
                }
                composable("worship/bundle/{ids}") { entry ->
                    com.wadhakkir.feature.worship.ui.WorshipItemsScreen(
                        ids = entry.arguments?.getString("ids").orEmpty().split(",").filter { it.isNotBlank() },
                        onOpenItem = { navController.navigate("worship/item/$it") },
                        onBack = { navController.popBackStack() },
                    )
                }

                composable("worship/names") {
                    com.wadhakkir.feature.worship.ui.WorshipReadingScreen(true) { navController.popBackStack() }
                }
                composable("worship/intentions") {
                    com.wadhakkir.feature.worship.ui.WorshipReadingScreen(false) { navController.popBackStack() }
                }
                composable(TopDestination.POSTS.route) {
                    // One Posts feed: every published post of every topic (حسن الخلق and النية included), with
                    // search, topic filters and favorites on the same page.
                    val vm = rememberVm { ContentSectionViewModel(container.contentLibraryRepository, UnifiedFeed.POSTS_FEED) }
                    ContentSectionScreen(
                        title = "المنشورات", viewModel = vm,
                        onOpenItem = { navController.navigate(Routes.contentDetail(it)) },
                        onOpenMore = { navController.navigate(Routes.MORE) },
                    )
                }

                composable(TopDestination.RAMADAN.route) {
                    val vm = rememberVm { com.wadhakkir.feature.ramadan.ui.RamadanHubViewModel(container.ramadanRepository) }
                    com.wadhakkir.feature.ramadan.ui.RamadanHubScreen(
                        viewModel = vm,
                        onOpenQuran = { navController.navigate(Routes.QURAN_SURAHS) },
                        onOpenAdhkar = { navController.navigate(Routes.ADHKAR) },
                        onOpenPrayer = { navController.navigate(Routes.PRAYER_TRACKER) },
                        onOpenPosts = { navController.openTab(TopDestination.POSTS) },
                        onOpenMore = { navController.navigate(Routes.MORE) },
                    )
                }

                composable(
                    Routes.CONTENT_DETAIL,
                    arguments = listOf(navArgument("id") { type = NavType.LongType }),
                ) { entry ->
                    val id = entry.arguments?.getLong("id") ?: 0L
                    val appCtx = navController.context.applicationContext
                    val vm = rememberVm {
                        ContentDetailViewModel(container.contentLibraryRepository, id, container.generalStream) { mediaId ->
                            com.wadhakkir.feature.content.sync.MediaDownloadScheduler.downloadNow(appCtx, mediaId)
                        }
                    }
                    ContentDetailScreen(
                        viewModel = vm,
                        onBack = { navController.popBackStack() },
                        onOpenItem = { navController.navigate(Routes.contentDetail(it)) },
                    )
                }

                composable(Routes.MORE) {
                    MoreScreen(
                        onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                        onOpenQuran = { navController.navigate(Routes.QURAN_SURAHS) },
                        onOpenHadith = { navController.navigate(Routes.HADITH_LIST) },
                        onOpenFocus = { navController.navigate(Routes.FOCUS) },
                    )
                }

                composable(Routes.ADHKAR) {
                    val rvm = rememberVm { AzkarRemindersViewModel(container.adhkarReminderPrefs, container.adhkarReminderScheduler) }
                    AzkarListScreen(
                        repository = container.azkarRepository,
                        remindersViewModel = rvm,
                        onBack = { navController.popBackStack() },
                        onOpenSection = { navController.navigate(Routes.adhkarSection(it)) },
                        favorites = container.adhkarFavorites,
                    )
                }

                composable(
                    Routes.ADHKAR_SECTION,
                    arguments = listOf(navArgument("id") { type = NavType.StringType }),
                ) { entry ->
                    val id = entry.arguments?.getString("id") ?: ""
                    val vm = rememberVm { AzkarSectionViewModel(container.adhkarProgressPrefs, id) }
                    AzkarSectionScreen(
                        container.azkarRepository, viewModel = vm, sectionId = id, onBack = { navController.popBackStack() },
                        favorites = container.adhkarFavorites,
                        onReadSurah = { navController.navigate(Routes.quranReader(it)) },
                        // Previous/next chapter replaces this chapter, so «back» still returns to the library.
                        onOpenSection = { next -> navController.popBackStack(); navController.navigate(Routes.adhkarSection(next)) },
                    )
                }

                composable(Routes.PURPOSE) {
                    val vm = rememberVm { PurposeHubViewModel(repo, tasks) }
                    PurposeHubScreen(
                        viewModel = vm,
                        onOpenGoal = { navController.navigate(Routes.goalDetail(it)) },
                        onAddGoal = { parent, level -> navController.navigate(Routes.goalEdit(parentId = parent, level = level)) },
                        onEditGoal = { navController.navigate(Routes.goalEdit(goalId = it)) },
                        onOpenReflections = { navController.navigate(Routes.REFLECTIONS) },
                        onOpenArchive = { navController.navigate(Routes.ARCHIVED) },
                        onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                    )
                }

                composable(Routes.MY_TIME) {
                    val vm = rememberVm { MyTimeViewModel(tasks, repo, availability, settingsFlow) }
                    MyTimeScreen(
                        viewModel = vm,
                        onNewTask = { day -> navController.navigate(Routes.taskEdit(day = day)) },
                        onNewTaskAt = { day, minute -> navController.navigate(Routes.taskEdit(day = day, start = minute)) },
                        onOpenTask = { id, occ -> navController.navigate(Routes.taskEdit(taskId = id, occurrence = occ)) },
                        onOpenArchive = { navController.navigate(Routes.ARCHIVED_TASKS) },
                        onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                        onEditAvailability = { navController.navigate(Routes.AVAILABILITY) },
                    )
                }

                composable(Routes.AVAILABILITY) {
                    val vm = rememberVm { AvailabilityViewModel(availability, settingsFlow) }
                    AvailabilityScreen(viewModel = vm, onBack = { navController.popBackStack() })
                }

                composable(Routes.FOCUS) {
                    val vm = rememberVm { FocusViewModel(focus, repo, protectedDay, tasks) }
                    FocusScreen(viewModel = vm, onOpenSettings = { navController.navigate(Routes.SETTINGS) })
                }

                composable(Routes.SETTINGS) {
                    val vm = rememberVm { SettingsViewModel(container.appPrefs) }
                    SettingsScreen(
                        viewModel = vm,
                        onBack = { navController.popBackStack() },
                        onReplayIntro = { navController.navigate(Routes.onboarding(replay = true)) },
                        onOpenNotifications = { navController.navigate(Routes.NOTIFICATIONS) },
                    )
                }

                composable(Routes.NOTIFICATIONS) {
                    val application = navController.context.applicationContext as android.app.Application
                    val vm = rememberVm {
                        com.wadhakkir.feature.reminder.ui.NotificationsViewModel(
                            application = application,
                            appPrefs = container.appPrefs,
                            reminderRepository = reminder,
                            reminderScheduler = reminderScheduler,
                            prayerPrefs = container.prayerLocationPrefs,
                            prayerScheduler = container.prayerReminderScheduler,
                            adhkarPrefs = container.adhkarReminderPrefs,
                            adhkarScheduler = container.adhkarReminderScheduler,
                            notificationCoordinator = container.notificationCoordinator,
                            reminderPrefs = container.reminderPrefs,
                            historyStore = container.notificationHistoryStore,
                            generalStream = container.generalStream,
                            contentRepository = container.contentLibraryRepository,
                            syncPrefs = container.contentSyncPrefs,
                            mediaCache = container.mediaCache,
                            adhanScheduler = container.adhanScheduler,
                        )
                    }
                    com.wadhakkir.feature.reminder.ui.NotificationsScreen(
                        viewModel = vm,
                        onBack = { navController.popBackStack() },
                        onOpenReminderTiming = { navController.navigate(Routes.REMINDER) },
                        onOpenContentSettings = { navController.navigate(Routes.CONTENT_NOTIF_SETTINGS) },
                        onOpenAdhkar = { navController.navigate(Routes.ADHKAR) },
                        onOpenPrayer = { navController.navigate(Routes.PRAYER_TRACKER) },
                        onOpenFasting = { navController.navigate(Routes.FASTING) },
                    )
                }

                composable(
                    Routes.GOAL_DETAIL,
                    arguments = listOf(navArgument("goalId") { type = NavType.LongType }),
                ) { entry ->
                    val goalId = entry.arguments?.getLong("goalId") ?: 0L
                    val vm = rememberVm { GoalDetailViewModel(repo, tasks, settingsFlow, goalId) }
                    GoalDetailScreen(
                        viewModel = vm,
                        onBack = { navController.popBackStack() },
                        onOpenGoal = { navController.navigate(Routes.goalDetail(it)) },
                        onEdit = { navController.navigate(Routes.goalEdit(goalId = it)) },
                        onAddStep = { parent, level -> navController.navigate(Routes.goalEdit(parentId = parent, level = level)) },
                        onNewTask = { purposeId -> navController.navigate(Routes.taskEdit(purposeId = purposeId)) },
                        onOpenTask = { navController.navigate(Routes.taskEdit(taskId = it)) },
                    )
                }

                composable(
                    Routes.GOAL_EDIT,
                    arguments = listOf(
                        navArgument("goalId") { type = NavType.LongType; defaultValue = 0L },
                        navArgument("parentId") { type = NavType.LongType; defaultValue = -1L },
                        navArgument("level") { type = NavType.StringType; nullable = true; defaultValue = null },
                        navArgument("today") { type = NavType.BoolType; defaultValue = false },
                    ),
                ) { entry ->
                    val args = entry.arguments
                    val goalId = args?.getLong("goalId") ?: 0L
                    val parentId = args?.getLong("parentId")?.takeIf { it > 0L }
                    val level = args?.getString("level")?.let { name -> PurposeLevel.entries.firstOrNull { it.name == name } }
                    val today = args?.getBoolean("today") ?: false
                    val vm = rememberVm { GoalEditorViewModel(repo, goalId, parentId, level, today) }
                    GoalEditorScreen(viewModel = vm, onDone = { navController.popBackStack() })
                }

                composable(
                    Routes.TASK_EDIT,
                    arguments = listOf(
                        navArgument("taskId") { type = NavType.LongType; defaultValue = 0L },
                        navArgument("day") { type = NavType.LongType; defaultValue = -1L },
                        navArgument("start") { type = NavType.IntType; defaultValue = -1 },
                        navArgument("purposeId") { type = NavType.LongType; defaultValue = -1L },
                        navArgument("occ") { type = NavType.LongType; defaultValue = -1L },
                    ),
                ) { entry ->
                    val args = entry.arguments
                    val taskId = args?.getLong("taskId") ?: 0L
                    val day = args?.getLong("day")?.takeIf { it >= 0L }
                    val start = args?.getInt("start")?.takeIf { it >= 0 }
                    val purposeId = args?.getLong("purposeId")?.takeIf { it > 0L }
                    val occurrence = args?.getLong("occ")?.takeIf { it >= 0L }
                    val vm = rememberVm { TaskEditorViewModel(tasks, repo, settingsFlow, taskId, day, start, purposeId, occurrence) }
                    TaskEditorScreen(viewModel = vm, onDone = { navController.popBackStack() })
                }

                composable(Routes.ARCHIVED_TASKS) {
                    val vm = rememberVm { ArchivedTasksViewModel(tasks) }
                    ArchivedTasksScreen(viewModel = vm, onBack = { navController.popBackStack() })
                }

                composable(Routes.REFLECTIONS) {
                    val vm = rememberVm { ReflectionViewModel(repo) }
                    ReflectionScreen(viewModel = vm, onDone = { navController.popBackStack() })
                }

                composable(Routes.ARCHIVED) {
                    val vm = rememberVm { ArchivedGoalsViewModel(repo) }
                    ArchivedGoalsScreen(viewModel = vm, onBack = { navController.popBackStack() })
                }

                composable(Routes.PROTECTED_DAY) {
                    val vm = rememberVm { TodayCommitmentsViewModel(protectedDay) }
                    TodayCommitmentsScreen(
                        viewModel = vm,
                        onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                        onEditTemplate = { navController.navigate(Routes.PROTECTED_DAY_TEMPLATE) },
                        onCarryForward = { navController.navigate(Routes.carryForward(WaDates.todayEpochDay() - 1, WaDates.todayEpochDay())) },
                    )
                }

                composable(Routes.PROTECTED_DAY_TEMPLATE) {
                    val vm = rememberVm { TemplateEditorViewModel(protectedDay) }
                    TemplateEditorScreen(viewModel = vm, onBack = { navController.popBackStack() })
                }

                composable(
                    Routes.CARRY_FORWARD,
                    arguments = listOf(
                        navArgument("from") { type = NavType.LongType },
                        navArgument("to") { type = NavType.LongType },
                    ),
                ) { entry ->
                    val from = entry.arguments?.getLong("from") ?: 0L
                    val to = entry.arguments?.getLong("to") ?: 0L
                    val vm = rememberVm { CarryForwardViewModel(protectedDay, from, to) }
                    CarryForwardScreen(viewModel = vm, onBack = { navController.popBackStack() })
                }

                composable(Routes.REMINDER) {
                    val application = navController.context.applicationContext as android.app.Application
                    val vm = rememberVm {
                        ReminderViewModel(
                            application = application,
                            repository = reminder,
                            scheduler = reminderScheduler,
                            notifier = reminderNotifier,
                            stream = container.generalStream,
                            presenter = container.reminderPresenter,
                        )
                    }
                    ReminderScreen(
                        viewModel = vm,
                        onBack = { navController.popBackStack() },
                        onOpenContentSettings = { navController.navigate(Routes.CONTENT_NOTIF_SETTINGS) },
                    )
                }

                composable(Routes.CONTENT_NOTIF_SETTINGS) {
                    val application = navController.context.applicationContext as android.app.Application
                    val vm = rememberVm {
                        com.wadhakkir.feature.reminder.ui.NotificationContentSettingsViewModel(
                            prefs = com.wadhakkir.feature.reminder.data.ReminderPreferencesRepository(application),
                            content = container.contentLibraryRepository,
                        )
                    }
                    com.wadhakkir.feature.reminder.ui.NotificationContentSettingsScreen(
                        viewModel = vm,
                        onBack = { navController.popBackStack() },
                    )
                }

                composable(Routes.PRAYER_TRACKER) {
                    val vm = rememberVm {
                        PrayerTrackerViewModel(
                            prayer, container.cityRepository, container.prayerLocationPrefs, container.prayerReminderScheduler,
                            container.adhanScheduler, container.fastingScheduler,
                        )
                    }
                    PrayerTrackerScreen(
                        viewModel = vm,
                        onBack = { navController.popBackStack() },
                        onOpenLearning = { navController.navigate(Routes.PRAYER_LEARNING) },
                        onOpenAdhan = { navController.navigate(Routes.ADHAN_SETTINGS) },
                    )
                }

                composable(Routes.FASTING) {
                    val vm = rememberVm {
                        com.wadhakkir.feature.fasting.ui.FastingGuideViewModel(container.fastingRepository, container.fastingScheduler)
                    }
                    com.wadhakkir.feature.fasting.ui.FastingGuideScreen(
                        viewModel = vm,
                        onBack = { navController.popBackStack() },
                        onOpenRamadan = { navController.openTab(TopDestination.RAMADAN) },
                    )
                }

                composable(Routes.ADHAN_SETTINGS) {
                    val vm = rememberVm {
                        com.wadhakkir.feature.prayer.ui.AdhanSettingsViewModel(container.adhanPrefs, container.adhanScheduler)
                    }
                    com.wadhakkir.feature.prayer.ui.AdhanSettingsScreen(viewModel = vm, onBack = { navController.popBackStack() })
                }

                composable(Routes.PRAYER_LEARNING) {
                    PrayerLearningScreen(
                        onBack = { navController.popBackStack() },
                        onOpenCategory = { navController.navigate(Routes.prayerLearningCategory(it)) },
                    )
                }

                composable(
                    Routes.PRAYER_LEARNING_CATEGORY,
                    arguments = listOf(navArgument("id") { type = NavType.StringType }),
                ) { entry ->
                    val id = entry.arguments?.getString("id") ?: ""
                    PrayerLearningCategoryScreen(
                        repository = container.prayerLearningRepository,
                        categoryId = id,
                        onBack = { navController.popBackStack() },
                    )
                }

                composable(Routes.DAILY_QURAN) {
                    val vm = rememberVm { DailyQuranViewModel(dailyQuran) }
                    DailyQuranScreen(viewModel = vm, onBack = { navController.popBackStack() })
                }

                composable(Routes.HADITH_LIST) {
                    val vm = rememberVm { HadithListViewModel(container.hadithRepository) }
                    HadithListScreen(
                        viewModel = vm,
                        onBack = { navController.popBackStack() },
                        onOpen = { navController.navigate(Routes.hadithDetail(it)) },
                    )
                }

                composable(
                    Routes.HADITH_DETAIL,
                    arguments = listOf(navArgument("id") { type = NavType.LongType }),
                ) { entry ->
                    val id = entry.arguments?.getLong("id") ?: 0L
                    val vm = rememberVm { HadithDetailViewModel(container.hadithRepository, id) }
                    HadithDetailScreen(viewModel = vm, onBack = { navController.popBackStack() })
                }

                composable(Routes.QURAN_SURAHS) {
                    val vm = rememberVm {
                        QuranSurahListViewModel(container.quranTextRepository, container.appPrefs, { container.madinahIndex }, container.mushafPrefs)
                    }
                    QuranSurahListScreen(
                        viewModel = vm,
                        onBack = { navController.popBackStack() },
                        onOpenSurah = { navController.navigate(Routes.quranReader(it)) },
                        onOpenAt = { surah, ayah -> navController.navigate(Routes.quranReader(surah, ayah)) },
                        onOpenBookmarks = { navController.navigate(Routes.QURAN_BOOKMARKS) },
                    )
                }

                composable(Routes.QURAN_BOOKMARKS) {
                    val vm = rememberVm { QuranBookmarksViewModel(container.quranBookmarkRepository, container.mushafPrefs) }
                    QuranBookmarksScreen(
                        viewModel = vm,
                        onBack = { navController.popBackStack() },
                        onOpenAt = { surah, ayah -> navController.navigate(Routes.quranReader(surah, ayah)) },
                        index = remember { runCatching { container.madinahIndex }.getOrNull() },
                    )
                }

                composable(
                    Routes.QURAN_READER,
                    arguments = listOf(
                        navArgument("surah") { type = NavType.IntType },
                        navArgument("ayah") { type = NavType.IntType; defaultValue = -1 },
                    ),
                ) { entry ->
                    val surah = (entry.arguments?.getInt("surah") ?: 1).coerceIn(1, 114)
                    val ayah = entry.arguments?.getInt("ayah")?.takeIf { it > 0 }
                    QuranReaderRoute(container, surah, ayah, onBack = { navController.popBackStack() })
                }

                composable(
                    Routes.MUSHAF,
                    arguments = listOf(
                        navArgument("page") { type = NavType.IntType; defaultValue = -1 },
                        navArgument("surah") { type = NavType.IntType; defaultValue = -1 },
                        navArgument("ayah") { type = NavType.IntType; defaultValue = 1 },
                    ),
                ) { entry ->
                    val page = entry.arguments?.getInt("page")?.takeIf { it > 0 }
                    val surah = entry.arguments?.getInt("surah")?.takeIf { it in 1..114 }
                    val ayah = entry.arguments?.getInt("ayah")?.takeIf { it > 0 } ?: 1
                    val target = when {
                        surah != null -> surah to ayah
                        page != null -> runCatching { container.madinahIndex.firstAyahOf(page) }.getOrNull()
                        else -> null
                    }
                    if (target != null) QuranReaderRoute(container, target.first, target.second, onBack = { navController.popBackStack() })
                    else LaunchedEffect(Unit) { navController.navigate(Routes.QURAN_SURAHS) { popUpTo(Routes.MUSHAF) { inclusive = true } } }
                }

                composable(Routes.HIJRI_CALENDAR) {
                    val vm = rememberVm { HijriCalendarViewModel(settingsFlow) }
                    HijriCalendarScreen(viewModel = vm, onBack = { navController.popBackStack() })
                }

                composable(Routes.MY_WIRD) {
                    val vm = rememberVm { MyWirdViewModel(dhikr) }
                    MyWirdScreen(
                        viewModel = vm,
                        onBack = { navController.popBackStack() },
                        onOpenDhikrTap = { navController.navigate(Routes.DHIKR_TAP) },
                    )
                }

                composable(Routes.DHIKR_TAP) {
                    val vm = rememberVm { DhikrTapEntryViewModel(dhikr) }
                    DhikrTapEntryScreen(
                        viewModel = vm,
                        onBack = { navController.popBackStack() },
                        onStart = { id, modeKey, customTarget ->
                            navController.navigate(Routes.dhikrTapGame(id, modeKey, customTarget))
                        },
                    )
                }

                composable(
                    Routes.DHIKR_TAP_GAME,
                    arguments = listOf(
                        navArgument("dhikrId") { type = NavType.LongType },
                        navArgument("mode") { type = NavType.StringType; defaultValue = "free" },
                        navArgument("target") { type = NavType.IntType; defaultValue = -1 },
                    ),
                ) { entry ->
                    val args = entry.arguments
                    val dhikrId = args?.getLong("dhikrId") ?: 0L
                    val modeKey = args?.getString("mode") ?: "free"
                    val target = args?.getInt("target")?.takeIf { it > 0 }
                    val mode: DhikrTapMode = when (modeKey) {
                        "t33" -> DhikrTapMode.Target(33)
                        "t100" -> DhikrTapMode.Target(100)
                        "t500" -> DhikrTapMode.Target(500)
                        "custom" -> target?.let { DhikrTapMode.Target(it) } ?: DhikrTapMode.Free
                        else -> DhikrTapMode.Free
                    }
                    val vm = rememberVm { DhikrTapGameViewModel(dhikr, dhikrId, mode) }
                    DhikrTapGameScreen(viewModel = vm, onExit = { navController.popBackStack() })
                }

                composable(
                    Routes.LEARNING_SESSION,
                    arguments = listOf(navArgument("goalId") { type = NavType.LongType; defaultValue = -1L }),
                ) { entry ->
                    val goalId = entry.arguments?.getLong("goalId")?.takeIf { it > 0L }
                    val vm = rememberVm { LearningSessionViewModel(learning, goalId) }
                    LearningSessionScreen(
                        viewModel = vm,
                        onBack = { navController.popBackStack() },
                        onStartFocus = { resourceId, title, minutes ->
                            scope.launch { focus.start(title, minutes, purposeId = null, taskId = null) }
                            navController.navigate(Routes.FOCUS)
                        },
                    )
                }
            }
        }
    }
}

/** Switch tabs, keeping one copy of each tab and restoring its state. */
private fun NavHostController.openTab(dest: TopDestination) {
    navigate(dest.route) {
        popUpTo(TopDestination.TODAY.route) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/** The text reader for one sura, opened at [ayah] (or the sura start). */
@Composable
private fun QuranReaderRoute(container: AppContainer, surah: Int, ayah: Int?, onBack: () -> Unit) {
    val vm = rememberVm {
        QuranReaderViewModel(
            container.quranTextRepository, container.quranBookmarkRepository, container.appPrefs,
            { container.madinahIndex }, surah, ayah,
        )
    }
    QuranReaderScreen(viewModel = vm, onBack = onBack)
}
