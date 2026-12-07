package com.movement.trajectory.ui.navigation

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.movement.trajectory.ui.home.HomeScreen
import com.movement.trajectory.ui.home.HomeViewModel
import com.movement.trajectory.ui.settings.SettingsScreen
import com.movement.trajectory.ui.settings.SettingsViewModel
import com.movement.trajectory.ui.track.TrackScreen
import com.movement.trajectory.ui.track.TrackViewModel

object NavRoutes {
    const val HOME = "home"
    const val TRACK = "track"
    const val SETTINGS = "settings"
}

@Composable
fun AppNavigation() {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = NavRoutes.HOME
    ) {
        composable(NavRoutes.HOME) {
            val homeViewModel: HomeViewModel = viewModel()
            HomeScreen(
                viewModel = homeViewModel,
                onNavigateToTrack = { navController.navigate(NavRoutes.TRACK) },
                onNavigateToSettings = { navController.navigate(NavRoutes.SETTINGS) }
            )
        }

        composable(NavRoutes.TRACK) {
            val trackViewModel: TrackViewModel = viewModel()
            TrackScreen(
                viewModel = trackViewModel,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(NavRoutes.SETTINGS) {
            val settingsViewModel: SettingsViewModel = viewModel()
            SettingsScreen(
                viewModel = settingsViewModel,
                onNavigateBack = { navController.popBackStack() }
            )
        }
    }
}
