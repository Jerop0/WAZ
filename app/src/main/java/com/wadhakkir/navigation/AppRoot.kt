package com.wadhakkir.navigation

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import kotlinx.coroutines.flow.map
import com.wadhakkir.core.data.prefs.AppSettings
import com.wadhakkir.core.designsystem.component.LimitedTextSize
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.di.AppContainer
import com.wadhakkir.core.notifications.keepRunning
import com.wadhakkir.feature.accountability.ui.AccountabilityScreen
import com.wadhakkir.feature.accountability.ui.AccountabilityViewModel
import com.wadhakkir.feature.adhkar.domain.DhikrTapMode
import com.wadhakkir.feature.adhkar.ui.MyWirdScreen
import com.wadhakkir.feature.adhkar.ui.MyWirdViewModel
import com.wadhakkir.feature.adhkar.ui.dhikrtap.DhikrTapEntryScreen
import com.wadhakkir.feature.adhkar.ui.dhikrtap.DhikrTapEntryViewModel
import com.wadhakkir.feature.adhkar.ui.dhikrtap.DhikrTapGameScreen
import com.wadhakkir.feature.adhkar.ui.dhikrtap.DhikrTapGameViewModel
import com.wadhakkir.feature.alerts.AlertSettingsScreen
import com.wadhakkir.feature.alerts.AlertSettingsViewModel
import com.wadhakkir.feature.availability.ui.AvailabilityScreen
import com.wadhakkir.feature.availability.ui.AvailabilityViewModel
import com.wadhakkir.feature.azkar.ui.AzkarHomeViewModel
import com.wadhakkir.feature.azkar.ui.AzkarListScreen
import com.wadhakkir.feature.azkar.ui.AzkarReadScreen
import com.wadhakkir.feature.azkar.ui.AzkarReadViewModel
import com.wadhakkir.feature.content.data.UnifiedFeed
import com.wadhakkir.feature.fasting.ui.FastingLessonsScreen
import com.wadhakkir.feature.fasting.ui.FastingPart
import com.wadhakkir.feature.guide.GuidePictures
import com.wadhakkir.feature.guide.GuideScreen
import com.wadhakkir.feature.hadith.data.HdithApi
import com.wadhakkir.feature.hadith.ui.HadithScreen
import com.wadhakkir.feature.hadith.ui.HadithSearchScreen
import com.wadhakkir.feature.hadith.ui.HadithSearchViewModel
import com.wadhakkir.feature.hadith.ui.HadithTypesScreen
import com.wadhakkir.feature.hadith.ui.HadithViewModel
import com.wadhakkir.feature.hijri.domain.DayContent
import com.wadhakkir.feature.hijri.domain.DayLine
import com.wadhakkir.feature.hijri.ui.HijriCalendarScreen
import com.wadhakkir.feature.hijri.ui.HijriCalendarViewModel
import com.wadhakkir.feature.learning.ui.LearningSessionScreen
import com.wadhakkir.feature.learning.ui.LearningSessionViewModel
import com.wadhakkir.feature.library.ui.ContentDetailScreen
import com.wadhakkir.feature.library.ui.ContentDetailViewModel
import com.wadhakkir.feature.library.ui.ContentSectionScreen
import com.wadhakkir.feature.library.ui.ContentSectionViewModel
import com.wadhakkir.feature.mytime.MyTimeScreen
import com.wadhakkir.feature.mytime.MyTimeViewModel
import com.wadhakkir.feature.prayer.ui.PrayerLearningCategoryScreen
import com.wadhakkir.feature.prayer.ui.PrayerLearningScreen
import com.wadhakkir.feature.prayer.ui.PrayerTrackerScreen
import com.wadhakkir.feature.prayer.ui.PrayerTrackerViewModel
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
import com.wadhakkir.feature.quran.box.PauseSignsScreen
import com.wadhakkir.feature.quran.box.QuranReferencesScreen
import com.wadhakkir.feature.quran.find.QuranFindScreen
import com.wadhakkir.feature.quran.find.QuranFindViewModel
import com.wadhakkir.feature.quran.find.QuranTabActions
import com.wadhakkir.feature.quran.find.QuranTabScreen
import com.wadhakkir.feature.quran.find.QuranTabViewModel
import com.wadhakkir.feature.quran.khatma.KhatmaScreen
import com.wadhakkir.feature.quran.khatma.KhatmaViewModel
import com.wadhakkir.feature.quran.marks.MarkScope
import com.wadhakkir.feature.quran.marks.MarksScreen
import com.wadhakkir.feature.quran.marks.QuranMarksViewModel
import com.wadhakkir.feature.quran.memorise.MemoriseScreen
import com.wadhakkir.feature.quran.memorise.MemoriseViewModel
import com.wadhakkir.feature.quran.mushaf.MushafBook
import com.wadhakkir.feature.quran.mushaf.MushafChoice
import com.wadhakkir.feature.quran.mushaf.MushafDoors
import com.wadhakkir.feature.quran.mushaf.MushafRoute
import com.wadhakkir.feature.quran.mushaf.MushafViewModel
import com.wadhakkir.feature.quran.ui.DailyQuranScreen
import com.wadhakkir.feature.quran.ui.DailyQuranViewModel
import com.wadhakkir.feature.quran.voice.QuranVoice
import com.wadhakkir.feature.quran.voice.VoiceScreen
import com.wadhakkir.feature.ramadan.domain.RamadanCalendar
import com.wadhakkir.feature.ramadan.ui.RamadanActions
import com.wadhakkir.feature.ramadan.ui.RamadanHubScreen
import com.wadhakkir.feature.ramadan.ui.RamadanHubViewModel
import com.wadhakkir.feature.ramadan.ui.RamadanPostsScreen
import com.wadhakkir.feature.ramadan.ui.RamadanPostsViewModel
import com.wadhakkir.feature.settings.SettingsActions
import com.wadhakkir.feature.settings.SettingsScreen
import com.wadhakkir.feature.settings.SettingsViewModel
import com.wadhakkir.feature.setup.SetupScreen
import com.wadhakkir.feature.setup.SetupViewModel
import com.wadhakkir.feature.tasks.ui.ArchivedTasksScreen
import com.wadhakkir.feature.tasks.ui.ArchivedTasksViewModel
import com.wadhakkir.feature.tasks.ui.TaskEditorScreen
import com.wadhakkir.feature.tasks.ui.TaskEditorViewModel
import com.wadhakkir.feature.today.TodayActions
import com.wadhakkir.feature.today.TodayScreen
import com.wadhakkir.feature.today.TodayViewModel
import com.wadhakkir.feature.worship.ui.SavedMarks
import com.wadhakkir.feature.worship.ui.WorshipActions
import com.wadhakkir.feature.worship.ui.WorshipHubScreen
import com.wadhakkir.feature.worship.ui.WorshipViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Creates a ViewModel scoped to the current destination from a plain constructor call. */
@Composable
private inline fun <reified VM : ViewModel> rememberVm(crossinline create: () -> VM): VM =
    viewModel(factory = viewModelFactory { initializer { create() } })

private val tabRoutes = TopDestination.entries.map { it.route }.toSet()

private val mushafPages = setOf(Routes.QURAN_READER, Routes.MUSHAF, Routes.QURAN_HIDDEN)

/** The first pages of «عبادتي» keep the bar, with its tab chosen. A page that is read or counted has the whole screen. */
private val worshipPages = setOf(Routes.ADHKAR, Routes.HADITH_LIST, Routes.HADITH_DETAIL, Routes.FASTING, Routes.PRAYER_TRACKER, Routes.WORSHIP_GROUP, Routes.MY_WIRD, Routes.HIJRI_CALENDAR, Routes.ACCOUNTABILITY)

@Composable
fun AppRoot(
    container: AppContainer,
    startOnboarding: Boolean,
    /** After the update to 1.1.0: the two steps about the alerts, once. */
    alertStepsPending: Boolean = false,
    initialRoute: String? = null,
    initialRouteNonce: Int = 0,
    /** The app was opened from a notification, and nothing may stand before what it leads to. */
    fromNotice: Boolean = false,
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
    val start = remember { if (startOnboarding || alertStepsPending) Routes.ONBOARDING else TopDestination.TODAY.route }
    val onlyAlerts = remember { alertStepsPending && !startOnboarding }
    fun open(route: String) = navController.navigate(route)
    val repo = container.purposeRepository
    val tasks = container.taskRepository
    val availability = container.availabilityRepository
    val prayer = container.prayerRepository
    val dailyQuran = container.dailyQuranRepository
    val dhikr = container.dhikrRepository
    val learning = container.learningResourceRepository
    val settingsFlow = container.appPrefs.settings
    val currentRoute = backStackEntry?.destination?.route
    val ramadanDates by container.ramadanRepository.dates.collectAsStateWithLifecycle()
    val ramadanRegionId by container.ramadanRepository.regionId.collectAsStateWithLifecycle()

    if (!startOnboarding) com.wadhakkir.update.AppUpdates.News(inMushaf = currentRoute in mushafPages, fromNotice = fromNotice)
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (currentRoute in tabRoutes || currentRoute in worshipPages) {
                BottomBar(TopDestination.entries.firstOrNull { it.route == currentRoute } ?: TopDestination.WORSHIP) { dest ->
                    // From a page inside a tab the bar first goes back to what is already open.
                    if (currentRoute in tabRoutes || !navController.popBackStack(dest.route, inclusive = false)) navController.openTab(dest)
                }
            }
        },
    ) { innerPadding ->
        // Screens draw their own top bar (status-bar inset); only the bottom is padded here.
        // The Mushaf draws its paper to the very edge and keeps its own bar above the phone's.
        Box(Modifier.fillMaxSize().padding(bottom = if (currentRoute in mushafPages) 0.dp else innerPadding.calculateBottomPadding())) {
            NavHost(navController = navController, startDestination = start) {

                composable(
                    Routes.ONBOARDING,
                    arguments = listOf(navArgument("only") { type = NavType.BoolType; defaultValue = onlyAlerts }),
                ) { entry ->
                    val vm = rememberVm {
                        SetupViewModel(
                            container.appPrefs, container.prayerLocationPrefs, container.alertChoices, container.adhanPrefs.catalog,
                            container.cityRepository, container.notificationCoordinator,
                        )
                    }
                    SetupScreen(vm, onlyAlerts = entry.arguments?.getBoolean("only") == true, onAddWidget = if (container.dayDisplay.canAdd()) ({ container.dayDisplay.add(com.wadhakkir.feature.hijri.data.PhoneWidget.NEXT); Unit }) else null, onDone = {
                        navController.navigate(TopDestination.TODAY.route) {
                            popUpTo(navController.graph.id) { inclusive = true }
                        }
                    })
                }

                composable(TopDestination.TODAY.route) {
                    val vm = rememberVm {
                        TodayViewModel(
                            prayers = prayer,
                            location = container.prayerLocationPrefs.location,
                            prefs = container.appPrefs,
                            quran = dailyQuran,
                            progress = container.adhkarProgressPrefs,
                            azkar = container.azkarRepository,
                            content = container.contentLibraryRepository,
                            savedAyat = container.contentRepository,
                            quranText = container.quranTextRepository,
                            pages = { container.madinahIndex },
                            hadith = container.hadithRepository,
                            accountability = container.accountabilityRepository,
                        )
                    }
                    val fastingVm = rememberVm {
                        com.wadhakkir.feature.fasting.ui.FastingCardViewModel(
                            container.fastingRepository, container.fastingScheduler, container.ramadanRepository,
                        )
                    }
                    val day by container.dayDisplay.settings.collectAsStateWithLifecycle()
                    val countdown = remember(day, ramadanDates, ramadanRegionId) {
                        val region = ramadanDates.region(ramadanRegionId)
                        val today = region?.let { RamadanCalendar.today(it, System.currentTimeMillis()) } ?: java.time.LocalDate.now()
                        if (day.firstPage && day.content != DayContent.HIJRI) DayLine.ramadan(RamadanCalendar.phase(region, today)) else null
                    }
                    TodayScreen(
                        viewModel = vm,
                        fastingViewModel = fastingVm,
                        actions = TodayActions(
                            onSettings = { open(Routes.SETTINGS) },
                            onCalendar = { open(Routes.HIJRI_CALENDAR) },
                            onPrayer = { open(Routes.PRAYER_TRACKER) },
                            onAlerts = { open(Routes.notifications(late = true)) },
                            onWidgets = { open(Routes.WIDGETS) },
                            onNoWidgets = { container.dayDisplay.offerDeclined = true },
                            onProvision = { open(Routes.ACCOUNTABILITY) },
                            onRamadan = { navController.openTab(TopDestination.RAMADAN) },
                            onIntention = { open(Routes.contentDetail(it)) },
                            onWird = { part -> open(part.sectionId?.let(Routes::adhkarSection) ?: vm.state.value.let { Routes.quranReader(it.quranSurah, it.quranAyah) }) },
                            onQuranPlan = { open(Routes.DAILY_QURAN) },
                            onAyah = { surah, ayah -> open(Routes.quranReader(surah, ayah)) },
                            onHadith = { open(Routes.hadithDetail(it)) },
                        ),
                        onOpenFasting = { open(Routes.FASTING) },
                        showHijri = day.firstPage && day.content != DayContent.RAMADAN,
                        countdown = countdown,
                        offersWidgets = { !container.dayDisplay.offerDeclined && container.dayDisplay.placed().isEmpty() },
                    )
                }

                composable(TopDestination.WORSHIP.route) {
                    val vm = rememberVm {
                        WorshipViewModel(
                            prayer, container.prayerLocationPrefs.location, settingsFlow, container.accountabilityRepository, container.adhkarProgressPrefs,
                            container.azkarRepository, dhikr, container.fastingRepository, container.hadithRepository,
                        )
                    }
                    WorshipHubScreen(
                        vm,
                        WorshipActions(
                            onPrayer = { open(Routes.PRAYER_TRACKER) },
                            onAdhkar = { open(Routes.ADHKAR) },
                            onOwnAdhkar = { open(Routes.MY_WIRD) },
                            onHadith = { open(Routes.HADITH_LIST) },
                            onFasting = { open(Routes.FASTING) },
                            onCalendar = { open(Routes.HIJRI_CALENDAR) },
                            onProvision = { open(Routes.ACCOUNTABILITY) },
                            onGroup = { open("worship/group/$it") },
                            onNow = ::open,
                            onSettings = { open(Routes.SETTINGS) },
                        ),
                    )
                }

                composable("worship/group/{index}") { entry ->
                    com.wadhakkir.feature.worship.ui.WorshipGroupScreen(
                        index = entry.arguments?.getString("index")?.toIntOrNull() ?: 0,
                        onOpenItem = { navController.navigate("worship/item/$it") },
                        onBack = { navController.popBackStack() }, saved = savedMarks(container),
                    )
                }
                composable("worship/item/{id}") { entry ->
                    com.wadhakkir.feature.worship.ui.WorshipItemsScreen(
                        ids = listOfNotNull(entry.arguments?.getString("id")),
                        onOpenItem = { navController.navigate("worship/item/$it") },
                        onBack = { navController.popBackStack() }, saved = savedMarks(container),
                    )
                }
                composable("worship/bundle/{ids}") { entry ->
                    com.wadhakkir.feature.worship.ui.WorshipItemsScreen(
                        ids = entry.arguments?.getString("ids").orEmpty().split(",").filter { it.isNotBlank() },
                        onOpenItem = { navController.navigate("worship/item/$it") },
                        onBack = { navController.popBackStack() }, saved = savedMarks(container),
                    )
                }

                composable("worship/names") {
                    com.wadhakkir.feature.worship.ui.WorshipGroupScreen(
                        index = com.wadhakkir.feature.worship.ui.NAMES_GROUP,
                        onOpenItem = { navController.navigate("worship/item/$it") },
                        onBack = { navController.popBackStack() }, saved = savedMarks(container),
                    )
                }
                composable("worship/intentions") {
                    com.wadhakkir.feature.worship.ui.WorshipGroupScreen(
                        index = com.wadhakkir.feature.worship.ui.INTENTIONS_GROUP,
                        onOpenItem = { navController.navigate("worship/item/$it") },
                        onBack = { navController.popBackStack() }, saved = savedMarks(container),
                    )
                }
                composable(TopDestination.POSTS.route) {
                    // One Posts feed: every published post of every topic (حسن الخلق and النية included), with
                    // search, topic filters and favorites on the same page.
                    val vm = rememberVm { ContentSectionViewModel(container.contentLibraryRepository, UnifiedFeed.POSTS_FEED) }
                    ContentSectionScreen(
                        title = "المنشورات", viewModel = vm,
                        onOpenItem = { navController.navigate(Routes.contentDetail(it)) },
                        onOpenSettings = { open(Routes.SETTINGS) },
                    )
                }

                composable(TopDestination.RAMADAN.route) {
                    val vm = rememberVm {
                        RamadanHubViewModel(
                            container.ramadanRepository, container.contentLibraryRepository, prayer,
                            container.prayerLocationPrefs.location, settingsFlow,
                        ) { container.fastingRepository.guide }
                    }
                    RamadanHubScreen(
                        vm,
                        RamadanActions(
                            onSecrets = { open(Routes.fastingLessons(FastingPart.SECRETS.key)) },
                            onRules = { open(Routes.fastingLessons(FastingPart.RULES.key)) },
                            onPosts = { open(Routes.RAMADAN_POSTS) },
                            onCity = { open(Routes.PRAYER_TRACKER) },
                            onSettings = { open(Routes.SETTINGS) },
                            onIntention = { open(Routes.contentDetail(it)) },
                        ),
                    )
                }
                composable(Routes.RAMADAN_POSTS) {
                    val vm = rememberVm { RamadanPostsViewModel(container.contentLibraryRepository) }
                    RamadanPostsScreen(vm, onBack = { navController.popBackStack() }, onOpen = { open(Routes.contentDetail(it)) })
                }

                composable(
                    Routes.CONTENT_DETAIL,
                    arguments = listOf(navArgument("id") { type = NavType.LongType }),
                ) { entry ->
                    val id = entry.arguments?.getLong("id") ?: 0L
                    val appCtx = navController.context.applicationContext
                    val vm = rememberVm {
                        ContentDetailViewModel(container.contentLibraryRepository, id) { mediaId ->
                            com.wadhakkir.feature.content.sync.MediaDownloadScheduler.downloadNow(appCtx, mediaId)
                        }
                    }
                    ContentDetailScreen(
                        viewModel = vm,
                        onBack = { navController.popBackStack() },
                        onOpenItem = { navController.navigate(Routes.contentDetail(it)) },
                    )
                }

                composable(Routes.WIDGETS) { com.wadhakkir.feature.widget.WidgetsScreen(container.dayDisplay, onBack = { navController.popBackStack() }) }

                composable(Routes.GUIDE) {
                    val pictures = remember {
                        GuidePictures({ prayerVm(container) }, { alertsVm(container) }, { adhkarVm(container, "morning") }, container.adhanPrefs.catalog)
                    }
                    GuideScreen(pictures, onBack = { navController.popBackStack() }, onOpen = ::open)
                }

                composable(Routes.ACCOUNTABILITY) {
                    val vm = rememberVm { AccountabilityViewModel(container.accountabilityRepository, prayer) }
                    AccountabilityScreen(vm, onBack = { navController.popBackStack() })
                }

                composable(Routes.ADHKAR) {
                    val vm = rememberVm { AzkarHomeViewModel(container.azkarRepository, container.adhkarProgressPrefs, prayer, container.adhkarFavorites) }
                    AzkarListScreen(vm, onBack = { navController.popBackStack() }, onOpenSection = { open(Routes.adhkarSection(it)) })
                }

                composable(
                    Routes.ADHKAR_SECTION,
                    arguments = listOf(navArgument("id") { type = NavType.StringType }),
                ) { entry ->
                    val id = entry.arguments?.getString("id") ?: ""
                    val vm = adhkarVm(container, id)
                    AzkarReadScreen(vm, onBack = { navController.popBackStack() }, onReadSurah = { open(Routes.quranReader(it)) }, onOpenSection = {
                        navController.navigate(Routes.adhkarSection(it)) { popUpTo(Routes.ADHKAR_SECTION) { inclusive = true } }
                    })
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

                composable(Routes.SETTINGS) {
                    val context = LocalContext.current.applicationContext
                    val vm = rememberVm { SettingsViewModel(container.appPrefs, container.dayDisplay, container.adhkarProgressPrefs) { MushafBook.open(context).quran[0][0] } }
                    SettingsScreen(
                        viewModel = vm,
                        alerts = alertsVm(container),
                        actions = SettingsActions(
                            onPlace = { open(Routes.PRAYER_TRACKER) },
                            onAlerts = { open(Routes.notifications()) },
                            onLate = { open(Routes.notifications(late = true)) },
                            onFasting = { open(Routes.FASTING) },
                            onGuide = { open(Routes.GUIDE) },
                            onSetup = { open(Routes.onboarding(onlyAlerts = false)) },
                            onWidgets = { open(Routes.WIDGETS) },
                            onUpdates = if (com.wadhakkir.update.AppUpdates.HAS_PAGE) ({ open(Routes.UPDATES) }) else null,
                        ),
                        onBack = { navController.popBackStack() },
                    )
                }

                composable(Routes.UPDATES) { com.wadhakkir.update.AppUpdates.Page(onBack = { navController.popBackStack() }) }

                composable(Routes.NOTIFICATIONS, arguments = listOf(navArgument("late") { type = NavType.BoolType; defaultValue = false })) { entry ->
                    val vm = alertsVm(container)
                    AlertSettingsScreen(vm, showLate = entry.arguments?.getBoolean("late") == true, onBack = { navController.popBackStack() }, onOpenFasting = { open(Routes.FASTING) })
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

                composable(Routes.PRAYER_TRACKER) {
                    val vm = prayerVm(container)
                    PrayerTrackerScreen(
                        viewModel = vm,
                        onBack = { navController.popBackStack() },
                        onOpenLearning = { navController.navigate(Routes.PRAYER_LEARNING) },
                        onOpenAdhan = { open(Routes.notifications()) },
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
                        onOpenLessons = { open(Routes.fastingLessons(it.key)) },
                    )
                }
                composable(Routes.FASTING_LESSONS, arguments = listOf(navArgument("part") { type = NavType.StringType })) { entry ->
                    val key = entry.arguments?.getString("part")
                    FastingLessonsScreen(container.fastingRepository.guide, FastingPart.entries.firstOrNull { it.key == key } ?: FastingPart.SECRETS, onBack = { navController.popBackStack() })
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

                composable(Routes.HADITH_LIST) { HadithRoute(container, openAt = null, onBack = { navController.popBackStack() }, open = ::open) }
                composable(
                    Routes.HADITH_DETAIL,
                    arguments = listOf(navArgument("id") { type = NavType.LongType }),
                ) { entry -> HadithRoute(container, entry.arguments?.getLong("id"), onBack = { navController.popBackStack() }, open = ::open) }
                composable(
                    Routes.HADITH_SEARCH,
                    arguments = listOf(navArgument("words") { type = NavType.StringType; nullable = true; defaultValue = null }),
                ) { entry ->
                    val vm = rememberVm { HadithSearchViewModel(HdithApi()) }
                    val own by remember { container.hadithRepository.observeAll() }.collectAsStateWithLifecycle(emptyList())
                    HadithSearchScreen(
                        vm, onBack = { navController.popBackStack() }, checkWords = entry.arguments?.getString("words"),
                        own = own, onOpenOwn = { open(Routes.hadithDetail(it)) },
                    )
                }
                composable(Routes.HADITH_TYPES) { HadithTypesScreen(onBack = { navController.popBackStack() }) }

                composable(TopDestination.QURAN.route) { QuranRoute(container, ::open) }
                // A notification that was sent by an older version opens it here.
                composable(Routes.QURAN_SURAHS) { QuranRoute(container, ::open, onBack = { navController.popBackStack() }) }
                composable(Routes.QURAN_SEARCH) {
                    val context = LocalContext.current.applicationContext
                    val vm = rememberVm { QuranFindViewModel({ QuranFindViewModel.toolsOf(context) }) }
                    QuranFindScreen(vm, onBack = { navController.popBackStack() }, onOpenAt = { surah, ayah -> open(Routes.quranReader(surah, ayah)) }, onOpenPage = { openPage(container, it, ::open) })
                }
                // The bookmarks of 1.1.0 are among the marks now.
                composable(Routes.QURAN_BOOKMARKS) { MarksRoute(container, ::open) { navController.popBackStack() } }
                composable(Routes.QURAN_MARKS) { MarksRoute(container, ::open) { navController.popBackStack() } }
                composable(Routes.QURAN_VOICES, arguments = listOf(navArgument("page") { type = NavType.IntType })) { entry ->
                    VoiceScreen(
                        QuranVoice.of(LocalContext.current.applicationContext), (entry.arguments?.getInt("page") ?: 1).coerceIn(1, 604),
                        onBack = { navController.popBackStack() }, onStarted = { navController.popBackStack() },
                    )
                }
                composable(Routes.QURAN_PAUSE) { PauseSignsScreen(onBack = { navController.popBackStack() }, onReferences = { open(Routes.QURAN_REFERENCES) }) }
                composable(Routes.QURAN_REFERENCES) { QuranReferencesScreen(onBack = { navController.popBackStack() }) }
                composable(Routes.QURAN_KHATMA) {
                    val vm = rememberVm { KhatmaViewModel(container.khatmaRepository, dailyQuran, container.appPrefs, container.quranTextRepository.surahs().map { all -> all.associate { it.number to it.nameAr } }) { container.madinahIndex } }
                    KhatmaScreen(vm, onBack = { navController.popBackStack() }, onRead = { page, khatma -> container.madinahIndex.firstAyahOf(page).let { (surah, ayah) -> open(Routes.quranReader(surah, ayah, khatma)) } }, onDaily = { open(Routes.DAILY_QURAN) })
                }
                composable(Routes.QURAN_MEMORISE) {
                    val context = LocalContext.current.applicationContext
                    val vm = rememberVm { MemoriseViewModel(container.memorisePrefs) { MushafBook.open(context) } }
                    val settings by settingsFlow.collectAsStateWithLifecycle(AppSettings())
                    val last = remember(settings.lastQuranSurah, settings.lastQuranAyah) {
                        container.madinahIndex.pageForAyah(settings.lastQuranSurah.coerceAtLeast(1), settings.lastQuranAyah.coerceAtLeast(1)) ?: 1
                    }
                    MemoriseScreen(vm, last, onBack = { navController.popBackStack() }, onHide = { open(Routes.quranHidden(it)) }, onOpenAt = { surah, ayah -> open(Routes.quranReader(surah, ayah)) })
                }
                composable(Routes.QURAN_HIDDEN, arguments = listOf(navArgument("page") { type = NavType.IntType })) { entry ->
                    val (surah, ayah) = remember { container.madinahIndex.firstAyahOf((entry.arguments?.getInt("page") ?: 1).coerceIn(1, 604)) }
                    QuranReaderRoute(container, surah, ayah, navController, hidden = true)
                }

                composable(
                    Routes.QURAN_READER,
                    arguments = listOf(
                        navArgument("surah") { type = NavType.IntType },
                        navArgument("ayah") { type = NavType.IntType; defaultValue = -1 },
                        navArgument("khatma") { type = NavType.BoolType; defaultValue = false },
                    ),
                ) { entry ->
                    val surah = (entry.arguments?.getInt("surah") ?: 1).coerceIn(1, 114)
                    val ayah = entry.arguments?.getInt("ayah")?.takeIf { it > 0 }
                    QuranReaderRoute(container, surah, ayah, navController, inKhatma = entry.arguments?.getBoolean("khatma") == true)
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
                    if (target != null) QuranReaderRoute(container, target.first, target.second, navController)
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

@Composable
private fun prayerVm(container: AppContainer): PrayerTrackerViewModel = rememberVm {
    PrayerTrackerViewModel(
        container.prayerRepository, container.cityRepository, container.prayerLocationPrefs, container.prayerReminderScheduler,
        container.adhanScheduler, container.fastingScheduler, container.appPrefs.settings,
    )
}

@Composable
private fun alertsVm(container: AppContainer): AlertSettingsViewModel {
    val application = LocalContext.current.applicationContext as Application
    return rememberVm {
        AlertSettingsViewModel(
            application, container.appPrefs, container.alertChoices, container.adhanPrefs.catalog, container.prayerLocationPrefs, container.prayerRepository,
            container.notificationCoordinator, container.contentSyncPrefs, container.contentLibraryRepository,
        )
    }
}

@Composable
private fun adhkarVm(container: AppContainer, id: String): AzkarReadViewModel = rememberVm {
    AzkarReadViewModel(id, container.azkarRepository, container.adhkarProgressPrefs, container.adhkarFavorites, container.quranTextRepository)
}

/** The bookmarks of the library: a name, an intention or a benefit is also a post of المنشورات. */
@Composable
private fun savedMarks(container: AppContainer): SavedMarks {
    val scope = rememberCoroutineScope()
    val keys by remember { container.contentLibraryRepository.favoriteKeys() }.collectAsStateWithLifecycle(emptySet())
    return SavedMarks(keys) { key -> scope.launch { container.contentLibraryRepository.toggleFavorite(key) } }
}

@Composable
private fun HadithRoute(container: AppContainer, openAt: Long?, onBack: () -> Unit, open: (String) -> Unit) {
    val vm = rememberVm { HadithViewModel(container.hadithRepository, container.contentLibraryRepository) }
    HadithScreen(vm, openAt, onBack = onBack, onSearch = { open(Routes.hadithSearch()) }, onTypes = { open(Routes.HADITH_TYPES) }, onCheck = { open(Routes.hadithSearch(it)) })
}

@Composable
private fun QuranRoute(container: AppContainer, open: (String) -> Unit, onBack: (() -> Unit)? = null) {
    val context = LocalContext.current.applicationContext
    val vm = rememberVm {
        QuranTabViewModel(container.quranTextRepository, container.dailyQuranRepository, container.khatmaRepository, container.appPrefs, { container.madinahIndex }) { MushafBook.open(context).quran }
    }
    // The bookmarks of the oldest reader, which kept pages, join the marks once.
    LaunchedEffect(Unit) {
        keepRunning("WaQuran", "page bookmarks") {
            if (!container.mushafPrefs.pagesCarried()) {
                container.quranMarks.carryOverPages(container.mushafPrefs.bookmarks.first())
                container.mushafPrefs.markPagesCarried()
            }
        }
    }
    QuranTabScreen(
        vm,
        QuranTabActions(
            onOpenAt = { surah, ayah -> open(Routes.quranReader(surah, ayah)) },
            onOpenPage = { openPage(container, it, open) },
            onKhatma = { open(Routes.QURAN_KHATMA) },
            onWird = { open(Routes.DAILY_QURAN) },
            onMemorise = { open(Routes.QURAN_MEMORISE) },
            onMarks = { open(Routes.QURAN_MARKS) },
            onSearch = { open(Routes.QURAN_SEARCH) },
            onSettings = { open(Routes.SETTINGS) },
            onListen = { open(Routes.quranVoices(1)) },
            onListenSurah = { surah -> QuranVoice.of(context).surah(surah); open(Routes.quranReader(surah, 1)) },
        ),
        onBack = onBack,
    )
}

private fun openPage(container: AppContainer, page: Int, open: (String) -> Unit) {
    val (surah, ayah) = container.madinahIndex.firstAyahOf(page)
    open(Routes.quranReader(surah, ayah))
}

@Composable
private fun MarksRoute(container: AppContainer, open: (String) -> Unit, onBack: () -> Unit) {
    val vm = rememberVm { QuranMarksViewModel(container.quranMarks, container.quranTextRepository, container.contentRepository) }
    MarksScreen(vm, onBack) { place ->
        if (place.scope == MarkScope.PAGE) openPage(container, place.page, open) else open(Routes.quranReader(place.surah, place.ayah.coerceAtLeast(1)))
    }
}

/** Five names on the colour of the cards; the open one has the accent, and its icon a soft pill. */
@Composable
private fun BottomBar(selected: TopDestination?, onOpen: (TopDestination) -> Unit) {
    Column(Modifier.fillMaxWidth().background(WaTheme.colors.card).navigationBarsPadding()) {
        HorizontalDivider(color = WaTheme.colors.border)
        LimitedTextSize(1.15f) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp).selectableGroup()) {
                TopDestination.entries.forEach { dest ->
                    val on = dest == selected
                    val color = if (on) WaTheme.colors.accent else WaTheme.colors.textSecondary
                    Column(
                        Modifier.weight(1f).selectable(selected = on, role = Role.Tab) { onOpen(dest) }.padding(top = 7.dp, bottom = 8.dp).testTag("tab_${dest.route}"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            Modifier.size(52.dp, 30.dp).background(if (on) WaTheme.colors.soft else Color.Transparent, RoundedCornerShape(15.dp)),
                            contentAlignment = Alignment.Center,
                        ) { Icon(dest.icon, contentDescription = null, tint = color, modifier = Modifier.size(23.dp)) }
                        Text(dest.labelAr, style = MaterialTheme.typography.labelSmall, color = color, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

/** The Mushaf, opened at the page of [ayah] (or of the start of the sura). */
@Composable
private fun QuranReaderRoute(container: AppContainer, surah: Int, ayah: Int?, nav: NavHostController, hidden: Boolean = false, inKhatma: Boolean = false) {
    val application = LocalContext.current.applicationContext as Application
    val vm = rememberVm { MushafViewModel(application, container.appPrefs, container.quranBookmarkRepository, MushafChoice(surah, ayah ?: 1)) }
    fun open(route: String) = nav.navigate(route)
    LaunchedEffect(Unit) { keepRunning("WaQuran", "plan") { container.khatmaRepository.startDay(com.wadhakkir.core.time.WaDates.todayEpochDay()) } }
    MushafRoute(
        vm, container.quranMarks, container.khatmaRepository,
        MushafDoors(
            onBack = { nav.popBackStack() },
            onIndex = { if (!nav.popBackStack(TopDestination.QURAN.route, inclusive = false)) nav.openTab(TopDestination.QURAN) },
            onSearch = { open(Routes.QURAN_SEARCH) },
            onVoices = { open(Routes.quranVoices(it)) },
            onPauseSigns = { open(Routes.QURAN_PAUSE) },
            onReferences = { open(Routes.QURAN_REFERENCES) },
            onPlan = { open(Routes.QURAN_KHATMA) },
            onMarks = { open(Routes.QURAN_MARKS) },
            onTest = { open(Routes.QURAN_MEMORISE) },
        ),
        hideAtStart = hidden,
    )
}
