package com.wadhakkir.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.wadhakkir.core.designsystem.component.ComingSoonScreen
import com.wadhakkir.feature.purpose.data.PurposeRepository
import com.wadhakkir.feature.purpose.ui.PurposeSetupScreen
import com.wadhakkir.feature.purpose.ui.PurposeViewModel
import com.wadhakkir.feature.today.TodayScreen

@Composable
fun AppRoot(purposeRepository: PurposeRepository) {
    val navController = rememberNavController()
    val purposeViewModel: PurposeViewModel = viewModel(
        factory = PurposeViewModel.Factory(purposeRepository),
    )

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.hierarchy?.firstOrNull()?.route

    Scaffold(
        bottomBar = {
            // Hide bottom bar on the full-screen purpose setup route.
            if (currentRoute != Routes.PURPOSE_SETUP) {
                NavigationBar {
                    val current = backStackEntry?.destination
                    TopDestination.entries.forEach { dest ->
                        val selected = current?.hierarchy?.any { it.route == dest.route } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(dest.route) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(dest.icon, contentDescription = dest.labelAr) },
                            label = { Text(dest.labelAr) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        Box(Modifier.fillMaxSize().padding(innerPadding)) {
            NavHost(
                navController = navController,
                startDestination = TopDestination.TODAY.route,
            ) {
                composable(TopDestination.TODAY.route) {
                    TodayScreen(
                        viewModel = purposeViewModel,
                        onEditPurpose = { navController.navigate(Routes.PURPOSE_SETUP) },
                    )
                }
                composable(TopDestination.WORSHIP.route) { ComingSoonScreen("عبادتي") }
                composable(TopDestination.MY_TIME.route) { ComingSoonScreen("وقتي") }
                composable(TopDestination.ZAD.route) { ComingSoonScreen("زاد") }
                composable(TopDestination.LIBRARY.route) { ComingSoonScreen("مكتبتي") }
                composable(Routes.PURPOSE_SETUP) {
                    PurposeSetupScreen(
                        viewModel = purposeViewModel,
                        onDone = { navController.popBackStack() },
                    )
                }
            }
        }
    }
}
