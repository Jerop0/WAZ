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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import com.wadhakkir.core.designsystem.component.ComingSoonScreen
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.di.AppContainer
import com.wadhakkir.feature.availability.ui.AvailabilityScreen
import com.wadhakkir.feature.availability.ui.AvailabilityViewModel
import com.wadhakkir.feature.focus.ui.FocusScreen
import com.wadhakkir.feature.focus.ui.FocusViewModel
import com.wadhakkir.feature.more.MoreScreen
import com.wadhakkir.feature.mytime.MyTimeScreen
import com.wadhakkir.feature.mytime.MyTimeViewModel
import com.wadhakkir.feature.onboarding.OnboardingScreen
import com.wadhakkir.feature.onboarding.OnboardingViewModel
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
import com.wadhakkir.feature.settings.SettingsScreen
import com.wadhakkir.feature.settings.SettingsViewModel
import com.wadhakkir.feature.tasks.ui.ArchivedTasksScreen
import com.wadhakkir.feature.tasks.ui.ArchivedTasksViewModel
import com.wadhakkir.feature.tasks.ui.TaskEditorScreen
import com.wadhakkir.feature.tasks.ui.TaskEditorViewModel
import com.wadhakkir.feature.today.TODAY_STEP_LEVEL
import com.wadhakkir.feature.today.TodayScreen
import com.wadhakkir.feature.today.TodayViewModel

/** Creates a ViewModel scoped to the current destination from a plain constructor call. */
@Composable
private inline fun <reified VM : ViewModel> rememberVm(crossinline create: () -> VM): VM =
    viewModel(factory = viewModelFactory { initializer { create() } })

private val tabRoutes = TopDestination.entries.map { it.route }.toSet()

@Composable
fun AppRoot(container: AppContainer, startOnboarding: Boolean) {
    val navController = rememberNavController()
    // Captured once: changing NavHost's start destination later would reset navigation.
    val start = remember { if (startOnboarding) Routes.ONBOARDING else TopDestination.TODAY.route }
    val repo = container.purposeRepository
    val tasks = container.taskRepository
    val content = container.contentRepository
    val focus = container.focusRepository
    val availability = container.availabilityRepository
    val settingsFlow = container.appPrefs.settings
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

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
                            label = { Text(dest.labelAr) },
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
                ) { entry ->
                    val replay = entry.arguments?.getBoolean("replay") ?: false
                    val vm = rememberVm { OnboardingViewModel(repo, container.appPrefs, replay) }
                    OnboardingScreen(vm, onFinished = {
                        navController.navigate(TopDestination.TODAY.route) {
                            popUpTo(navController.graph.id) { inclusive = true }
                        }
                    })
                }

                composable(TopDestination.TODAY.route) {
                    val vm = rememberVm { TodayViewModel(repo, tasks, content, settingsFlow) }
                    TodayScreen(
                        viewModel = vm,
                        onOpenGoal = { navController.navigate(Routes.goalDetail(it)) },
                        onWriteLifePurpose = { navController.navigate(Routes.goalEdit(level = PurposeLevel.LIFE)) },
                        onAddTodaysGoal = { navController.navigate(Routes.goalEdit(level = PurposeLevel.DAILY, today = true)) },
                        onAddStep = { navController.navigate(Routes.goalEdit(level = TODAY_STEP_LEVEL)) },
                        onOpenPurpose = { navController.openTab(TopDestination.PURPOSE) },
                        onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                        onNewTask = { day -> navController.navigate(Routes.taskEdit(day = day)) },
                        onOpenTask = { id, occ -> navController.navigate(Routes.taskEdit(taskId = id, occurrence = occ)) },
                        onOpenMyTime = { navController.openTab(TopDestination.MY_TIME) },
                    )
                }

                composable(TopDestination.PURPOSE.route) {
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

                composable(TopDestination.MY_TIME.route) {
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

                composable(TopDestination.FOCUS.route) {
                    val vm = rememberVm { FocusViewModel(focus, repo) }
                    FocusScreen(viewModel = vm, onOpenSettings = { navController.navigate(Routes.SETTINGS) })
                }

                composable(Routes.WORSHIP) {
                    ComingSoonScreen(
                        title = "عبادتي",
                        description = "متابعة الصلاة وخطط القرآن والأذكار لم تُبنَ بعد.",
                        plannedTask = "WAZ-017",
                        onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                        onBack = { navController.popBackStack() },
                    )
                }

                composable(TopDestination.MORE.route) {
                    MoreScreen(
                        onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                        onOpenWorship = { navController.navigate(Routes.WORSHIP) },
                    )
                }

                composable(Routes.SETTINGS) {
                    val vm = rememberVm { SettingsViewModel(container.appPrefs) }
                    SettingsScreen(
                        viewModel = vm,
                        onBack = { navController.popBackStack() },
                        onReplayIntro = { navController.navigate(Routes.onboarding(replay = true)) },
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
