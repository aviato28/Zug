package app.zug.chess.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.res.stringResource
import app.zug.chess.R
import kotlinx.coroutines.flow.filter
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.navigation
import app.zug.chess.feature.today.session.SessionBetweenScreen
import app.zug.chess.feature.today.session.SessionBlock
import app.zug.chess.feature.today.session.SessionClock
import app.zug.chess.feature.today.session.SessionCompleteScreen
import app.zug.chess.feature.today.session.SessionDest
import app.zug.chess.feature.today.session.SessionStartScreen
import app.zug.chess.feature.today.session.SessionViewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.navArgument
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.zug.chess.feature.learn.LearnScreen
import app.zug.chess.feature.learn.lesson.LessonScreen
import app.zug.chess.feature.me.DesignSystemScreen
import app.zug.chess.feature.me.MeScreen
import app.zug.chess.feature.play.GameScreen
import app.zug.chess.feature.play.PlayArgs
import app.zug.chess.feature.play.PlayLandingScreen
import app.zug.chess.feature.play.TimeControl
import app.zug.chess.feature.review.ReviewScreen
import app.zug.chess.feature.review.ReviewViewModel
import app.zug.chess.feature.play.analysis.AnalysisScreen
import app.zug.chess.feature.play.history.GameHistoryScreen
import app.zug.chess.feature.today.TodayScreen
import app.zug.chess.feature.onboarding.OnboardingScreen
import app.zug.chess.feature.train.TrainScreen
import app.zug.chess.feature.train.puzzle.PuzzleArgs
import app.zug.chess.feature.train.puzzle.PuzzleMode
import app.zug.chess.feature.train.puzzle.PuzzleScreen
import app.zug.chess.feature.train.queue.ReviewQueueScreen
import app.zug.chess.feature.train.themes.ThemeBrowserScreen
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
    val noticeViewModel: AppNoticeViewModel = hiltViewModel()
    val snackbarHost = remember { SnackbarHostState() }
    val wheelsOffMessage = stringResource(R.string.notice_wheels_off)
    val dismissLabel = stringResource(R.string.ok)
    LaunchedEffect(Unit) {
        noticeViewModel.wheelsOffNotice.filter { it }.collect {
            // Indefinite: the result sheet may still be covering the snackbar when the game ends.
            noticeViewModel.wheelsOffNoticeShown()
            snackbarHost.showSnackbar(wheelsOffMessage, actionLabel = dismissLabel, duration = SnackbarDuration.Indefinite)
        }
    }
    val onboardingDone by noticeViewModel.onboardingDone.collectAsStateWithLifecycle()
    // Decided once, when the stored flag is first known; later changes must not rebuild the graph.
    var startRoute by remember { mutableStateOf<String?>(null) }
    if (startRoute == null && onboardingDone != null) {
        startRoute = if (onboardingDone == true) ZugTab.Today.route else ZugRoutes.ONBOARDING
    }
    val start = startRoute
    if (start == null) {
        Box(modifier = Modifier.fillMaxSize().background(ZugTheme.colors.background))
        return
    }
    val openMe = { navController.navigate(ZugRoutes.ME) { launchSingleTop = true } }

    Column(modifier = Modifier.background(ZugTheme.colors.background)) {
        NavHost(
            navController = navController,
            startDestination = start,
            modifier = Modifier.weight(1f),
        ) {
            composable(ZugTab.Today.route) {
                TodayScreen(
                    onOpenMe = openMe,
                    onStartSession = { quick -> navController.navigate(ZugRoutes.sessionStart(quick)) },
                    onOpenPlay = { navController.navigateToTab(ZugTab.Play) },
                )
            }
            composable(ZugRoutes.ONBOARDING) {
                OnboardingScreen(
                    onFinished = {
                        navController.navigate(ZugTab.Today.route) { popUpTo(ZugRoutes.ONBOARDING) { inclusive = true } }
                    },
                )
            }
            sessionGraph(navController)
            composable(ZugTab.Learn.route) {
                LearnScreen(onOpenMe = openMe, onOpenLesson = { id -> navController.navigate(ZugRoutes.lesson(id)) })
            }
            composable(
                route = ZugRoutes.LESSON,
                arguments = listOf(navArgument(ZugRoutes.LESSON_ARG) { type = NavType.StringType }),
            ) { entry ->
                LessonScreen(
                    lessonId = entry.arguments?.getString(ZugRoutes.LESSON_ARG).orEmpty(),
                    onFinish = { navController.popBackStack() },
                    onBack = { navController.popBackStack() },
                )
            }
            composable(ZugTab.Train.route) {
                TrainScreen(
                    onOpenMe = openMe,
                    onOpenPuzzle = { mode -> navController.navigate(ZugRoutes.puzzle(mode.key)) },
                    onOpenThemes = { navController.navigate(ZugRoutes.THEMES) },
                    onOpenReviewQueue = { navController.navigate(ZugRoutes.REVIEW_QUEUE) },
                )
            }
            composable(ZugRoutes.THEMES) {
                ThemeBrowserScreen(
                    onBack = { navController.popBackStack() },
                    onOpenTheme = { key -> navController.navigate(ZugRoutes.puzzle(PuzzleMode.Theme.key, key)) },
                )
            }
            composable(ZugRoutes.REVIEW_QUEUE) {
                ReviewQueueScreen(
                    onBack = { navController.popBackStack() },
                    onStart = { navController.navigate(ZugRoutes.puzzle(PuzzleMode.Review.key)) },
                )
            }
            composable(
                route = ZugRoutes.PUZZLE,
                arguments = listOf(
                    navArgument(PuzzleArgs.MODE) { type = NavType.StringType },
                    navArgument(PuzzleArgs.THEME) {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                ),
            ) { PuzzleScreen(onBack = { navController.popBackStack() }) }
            composable(ZugTab.Play.route) {
                PlayLandingScreen(
                    onOpenMe = openMe,
                    onStart = { cfg ->
                        navController.navigate(ZugRoutes.game(cfg.level, cfg.color.name, cfg.timeControl.name, cfg.rated))
                    },
                    onOpenHistory = { navController.navigate(ZugRoutes.PLAY_HISTORY) },
                    onOpenAnalysis = { navController.navigate(ZugRoutes.PLAY_ANALYSIS) },
                )
            }
            composable(
                route = ZugRoutes.GAME,
                arguments = listOf(
                    navArgument(PlayArgs.LEVEL) { type = NavType.IntType },
                    navArgument(PlayArgs.COLOR) { type = NavType.StringType },
                    navArgument(PlayArgs.TIME_CONTROL) { type = NavType.StringType },
                    navArgument(PlayArgs.RATED) { type = NavType.BoolType },
                    navArgument(PlayArgs.FEN) {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                ),
            ) {
                GameScreen(
                    onBack = { navController.popBackStack() },
                    onReview = { id -> navController.navigate(ZugRoutes.review(id)) },
                )
            }
            composable(ZugRoutes.PLAY_HISTORY) {
                GameHistoryScreen(
                    onOpenGame = { id -> navController.navigate(ZugRoutes.review(id)) },
                    onBack = { navController.popBackStack() },
                )
            }
            composable(ZugRoutes.PLAY_ANALYSIS) { AnalysisScreen(onBack = { navController.popBackStack() }) }
            composable(
                route = ZugRoutes.REVIEW,
                arguments = listOf(navArgument(ZugRoutes.REVIEW_ARG) { type = NavType.LongType }),
            ) { entry ->
                val reviewViewModel: ReviewViewModel = hiltViewModel()
                ReviewScreen(
                    gameId = entry.arguments?.getLong(ZugRoutes.REVIEW_ARG) ?: 0L,
                    onBack = { navController.popBackStack() },
                    onRetryFromPosition = { fen ->
                        val color = if (fen.trim().split(' ').getOrNull(1) == "b") "Black" else "White"
                        navController.navigate(
                            ZugRoutes.game(reviewViewModel.state.value.botLevel, color, TimeControl.None.name, false, fen),
                        )
                    },
                    viewModel = reviewViewModel,
                )
            }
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
        SnackbarHost(snackbarHost)
        UpdateSheetHost(updateViewModel)
        if (selectedTab != null) {
            ZugBottomBar(
                selected = selectedTab,
                onSelect = { tab -> navController.navigateToTab(tab) },
            )
        }
    }
}

/** Today's session: Review, Lesson, Drill with interstitials, all driven by one [SessionViewModel] scoped to the graph. */
private fun NavGraphBuilder.sessionGraph(navController: NavHostController) {
    navigation(startDestination = ZugRoutes.SESSION_START, route = ZugRoutes.SESSION) {
        val go: (SessionDest) -> Unit = { dest ->
            val from = navController.currentBackStackEntry?.destination?.route
            val route = when (dest) {
                is SessionDest.Run -> when (val b = dest.block) {
                    is SessionBlock.Review -> ZugRoutes.sessionPuzzle(PuzzleMode.Review.key, b.count)
                    is SessionBlock.Lesson -> ZugRoutes.sessionLesson(b.lessonId)
                    is SessionBlock.Drill -> ZugRoutes.sessionPuzzle(
                        if (b.themes.isEmpty()) PuzzleMode.Rated.key else PuzzleMode.Theme.key,
                        b.count,
                        b.themes,
                    )
                }
                is SessionDest.Between -> ZugRoutes.SESSION_BETWEEN
                SessionDest.Complete -> ZugRoutes.SESSION_COMPLETE
                SessionDest.Nothing -> null
            }
            if (route == null) {
                navController.popBackStack(ZugRoutes.SESSION, inclusive = true)
            } else {
                navController.navigate(route) { if (from != null) popUpTo(from) { inclusive = true } }
            }
        }
        composable(
            route = ZugRoutes.SESSION_START,
            arguments = listOf(navArgument(ZugRoutes.SESSION_QUICK_ARG) { type = NavType.BoolType }),
        ) { entry ->
            val vm = sessionViewModel(navController, entry)
            SessionStartScreen(vm, quick = entry.arguments?.getBoolean(ZugRoutes.SESSION_QUICK_ARG) ?: false, navigate = go)
        }
        composable(ZugRoutes.SESSION_BETWEEN) { entry ->
            SessionBetweenScreen(sessionViewModel(navController, entry), navigate = go)
        }
        composable(ZugRoutes.SESSION_COMPLETE) { entry ->
            SessionCompleteScreen(
                sessionViewModel(navController, entry),
                onDone = { navController.popBackStack(ZugRoutes.SESSION, inclusive = true) },
            )
        }
        composable(
            route = ZugRoutes.SESSION_LESSON,
            arguments = listOf(navArgument(ZugRoutes.LESSON_ARG) { type = NavType.StringType }),
        ) { entry ->
            val vm = sessionViewModel(navController, entry)
            SessionClock(vm)
            LessonScreen(
                lessonId = entry.arguments?.getString(ZugRoutes.LESSON_ARG).orEmpty(),
                onFinish = { vm.blockDone(go) },
                onBack = { navController.popBackStack(ZugRoutes.SESSION, inclusive = true) },
                allowNextLesson = false,
            )
        }
        composable(
            route = ZugRoutes.SESSION_PUZZLE,
            arguments = listOf(
                navArgument(PuzzleArgs.MODE) { type = NavType.StringType },
                navArgument(PuzzleArgs.THEMES) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument(PuzzleArgs.LIMIT) { type = NavType.IntType; defaultValue = 0 },
            ),
        ) { entry ->
            val vm = sessionViewModel(navController, entry)
            SessionClock(vm)
            PuzzleScreen(
                onBack = { navController.popBackStack(ZugRoutes.SESSION, inclusive = true) },
                onDone = { vm.blockDone(go) },
            )
        }
    }
}

@Composable
private fun sessionViewModel(navController: NavHostController, entry: NavBackStackEntry): SessionViewModel {
    val parent = remember(entry) { navController.getBackStackEntry(ZugRoutes.SESSION) }
    return hiltViewModel(parent)
}

private fun NavHostController.navigateToTab(tab: ZugTab) {
    navigate(tab.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
