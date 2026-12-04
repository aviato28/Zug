package app.zug.chess.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.zug.chess.feature.learn.LearnScreen
import app.zug.chess.feature.me.DesignSystemScreen
import app.zug.chess.feature.me.MeScreen
import app.zug.chess.feature.play.PlayScreen
import app.zug.chess.feature.today.TodayScreen
import app.zug.chess.feature.train.TrainScreen
import app.zug.chess.ui.theme.ZugTheme
import app.zug.chess.update.CheckState
import app.zug.chess.update.UpdateSheetHost
import app.zug.chess.update.UpdateViewModel
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun ZugAppRoot(navController: NavHostController = rememberNavController()) {
    val backStack by navController.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val selectedTab = ZugTab.entries.firstOrNull { it.route == route }
    val updateViewModel: UpdateViewModel = hiltViewModel()
    val updateState by updateViewModel.state.collectAsStateWithLifecycle()
    val openMe = { navController.navigate(ZugRoutes.ME) { launchSingleTop = true } }

    Column(modifier = Modifier.background(ZugTheme.colors.background)) {
        NavHost(
            navController = navController,
            startDestination = ZugTab.Today.route,
            modifier = Modifier.weight(1f),
        ) {
            composable(ZugTab.Today.route) { TodayScreen(onOpenMe = openMe) }
            composable(ZugTab.Learn.route) { LearnScreen(onOpenMe = openMe) }
            composable(ZugTab.Train.route) { TrainScreen(onOpenMe = openMe) }
            composable(ZugTab.Play.route) { PlayScreen(onOpenMe = openMe) }
            composable(ZugRoutes.ME) {
                MeScreen(
                    onBack = { navController.popBackStack() },
                    onOpenDesignSystem = { navController.navigate(ZugRoutes.DESIGN_SYSTEM) },
                    updateState = updateState,
                    onCheckForUpdates = {
                        if (updateState.check == CheckState.Available) updateViewModel.showSheet()
                        else updateViewModel.checkManually()
                    },
                )
            }
            composable(ZugRoutes.DESIGN_SYSTEM) {
                DesignSystemScreen(onBack = { navController.popBackStack() })
            }
        }
        UpdateSheetHost(updateViewModel)
        if (selectedTab != null) {
            ZugBottomBar(
                selected = selectedTab,
                onSelect = { tab -> navController.navigateToTab(tab) },
            )
        }
    }
}

private fun NavHostController.navigateToTab(tab: ZugTab) {
    navigate(tab.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
