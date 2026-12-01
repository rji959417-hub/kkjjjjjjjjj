package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.local.LocalStrideRepository
import com.example.data.model.GameLevels
import com.example.data.model.RunnerSkins
import com.example.data.model.UiState
import com.example.ui.StrideViewModel
import com.example.ui.screens.GameScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LeaderboardScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.theme.StrideRushTheme

object Routes {
    const val COURSES = "courses"
    const val LEADERBOARD = "leaderboard"
    const val PROFILE = "profile"
    const val GAME = "game/{levelId}"

    fun gameRoute(levelId: String): String = "game/$levelId"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            StrideRushTheme(darkTheme = true) {
                StrideAppShell()
            }
        }
    }
}

@Composable
fun StrideAppShell() {
    val viewModel: StrideViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                StrideViewModel(repository = LocalStrideRepository(app))
            }
        }
    )

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val progressMapState by viewModel.progressMapState.collectAsStateWithLifecycle()
    val selectedBoardId by viewModel.selectedBoardId.collectAsStateWithLifecycle()
    val leaderboardState by viewModel.leaderboardState.collectAsStateWithLifecycle()
    val isSubmittingRun by viewModel.isSubmittingRun.collectAsStateWithLifecycle()
    val lastRunOutcome by viewModel.lastRunOutcome.collectAsStateWithLifecycle()
    val isSavingSettings by viewModel.isSavingSettings.collectAsStateWithLifecycle()
    val settingsFeedback by viewModel.settingsFeedback.collectAsStateWithLifecycle()

    val profile = (profileState as? UiState.Success)?.data
    val activeSkin = RunnerSkins.byIndex(profile?.runnerSkinIndex ?: 0)
    val initialSoundEnabled = profile?.soundEnabled ?: true
    val currentPlayerName = profile?.playerName ?: "Sprinter"

    val showChrome = currentRoute == Routes.COURSES ||
        currentRoute == Routes.LEADERBOARD ||
        currentRoute == Routes.PROFILE

    val coursesLabel = stringResource(R.string.nav_courses)
    val leaderboardLabel = stringResource(R.string.nav_leaderboard)
    val profileLabel = stringResource(R.string.nav_runner)

    fun navigateTopTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (showChrome && !useRail) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        NavigationBarItem(
                            selected = currentRoute == Routes.COURSES,
                            onClick = { navigateTopTab(Routes.COURSES) },
                            icon = { Icon(Icons.AutoMirrored.Filled.DirectionsRun, contentDescription = coursesLabel) },
                            label = { Text(coursesLabel) },
                            modifier = Modifier.testTag("nav_courses")
                        )
                        NavigationBarItem(
                            selected = currentRoute == Routes.LEADERBOARD,
                            onClick = { navigateTopTab(Routes.LEADERBOARD) },
                            icon = {
                                Icon(
                                    if (currentRoute == Routes.LEADERBOARD) Icons.Filled.EmojiEvents else Icons.Outlined.EmojiEvents,
                                    contentDescription = leaderboardLabel
                                )
                            },
                            label = { Text(leaderboardLabel) },
                            modifier = Modifier.testTag("nav_leaderboard")
                        )
                        NavigationBarItem(
                            selected = currentRoute == Routes.PROFILE,
                            onClick = { navigateTopTab(Routes.PROFILE) },
                            icon = {
                                Icon(
                                    if (currentRoute == Routes.PROFILE) Icons.Filled.Person else Icons.Outlined.Person,
                                    contentDescription = profileLabel
                                )
                            },
                            label = { Text(profileLabel) },
                            modifier = Modifier.testTag("nav_profile")
                        )
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showChrome && useRail) {
                    NavigationRail(
                        modifier = Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start)),
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        NavigationRailItem(
                            selected = currentRoute == Routes.COURSES,
                            onClick = { navigateTopTab(Routes.COURSES) },
                            icon = { Icon(Icons.AutoMirrored.Filled.DirectionsRun, contentDescription = coursesLabel) },
                            label = { Text(coursesLabel) },
                            modifier = Modifier.testTag("rail_courses")
                        )
                        NavigationRailItem(
                            selected = currentRoute == Routes.LEADERBOARD,
                            onClick = { navigateTopTab(Routes.LEADERBOARD) },
                            icon = { Icon(Icons.Filled.EmojiEvents, contentDescription = leaderboardLabel) },
                            label = { Text(leaderboardLabel) },
                            modifier = Modifier.testTag("rail_leaderboard")
                        )
                        NavigationRailItem(
                            selected = currentRoute == Routes.PROFILE,
                            onClick = { navigateTopTab(Routes.PROFILE) },
                            icon = { Icon(Icons.Filled.Person, contentDescription = profileLabel) },
                            label = { Text(profileLabel) },
                            modifier = Modifier.testTag("rail_profile")
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .then(
                            if (showChrome) {
                                Modifier.windowInsetsPadding(
                                    WindowInsets.safeDrawing.only(
                                        if (useRail) WindowInsetsSides.Vertical + WindowInsetsSides.End
                                        else WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                                    )
                                )
                            } else {
                                Modifier
                            }
                        )
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = Routes.COURSES
                    ) {
                        composable(Routes.COURSES) {
                            HomeScreen(
                                profileState = profileState,
                                progressMapState = progressMapState,
                                onLaunchLevel = { level ->
                                    viewModel.clearRunOutcome()
                                    navController.navigate(Routes.gameRoute(level.id))
                                }
                            )
                        }
                        composable(Routes.LEADERBOARD) {
                            LeaderboardScreen(
                                selectedBoardId = selectedBoardId,
                                currentPlayerName = currentPlayerName,
                                leaderboardState = leaderboardState,
                                onSelectBoard = { viewModel.selectLeaderboardBoard(it) },
                                onRunSelectedCourse = { level ->
                                    viewModel.clearRunOutcome()
                                    navController.navigate(Routes.gameRoute(level.id))
                                }
                            )
                        }
                        composable(Routes.PROFILE) {
                            ProfileScreen(
                                profileState = profileState,
                                progressMapState = progressMapState,
                                isSaving = isSavingSettings,
                                feedbackMessage = settingsFeedback,
                                onSaveSettings = { name, skinIdx, sound ->
                                    viewModel.updateProfileSettings(name, skinIdx, sound)
                                }
                            )
                        }
                        composable(
                            route = Routes.GAME,
                            arguments = listOf(navArgument("levelId") { type = NavType.StringType })
                        ) { entry ->
                            val levelId = entry.arguments?.getString("levelId") ?: GameLevels.LEVEL_1_ID
                            val level = GameLevels.findById(levelId)
                            GameScreen(
                                level = level,
                                skin = activeSkin,
                                initialSoundEnabled = initialSoundEnabled,
                                isSubmittingRun = isSubmittingRun,
                                lastRunOutcome = lastRunOutcome,
                                onRunFinished = { score, distance, stars, maxCombo, completed ->
                                    viewModel.submitRunResult(
                                        level = level,
                                        score = score,
                                        distanceMeters = distance,
                                        stars = stars,
                                        maxCombo = maxCombo,
                                        completed = completed
                                    )
                                },
                                onRetryClearOutcome = { viewModel.clearRunOutcome() },
                                onSelectNextStage = { nextLevel ->
                                    viewModel.clearRunOutcome()
                                    navController.navigate(Routes.gameRoute(nextLevel.id)) {
                                        popUpTo(Routes.COURSES)
                                    }
                                },
                                onOpenLeaderboard = { boardId ->
                                    viewModel.selectLeaderboardBoard(boardId)
                                    navController.navigate(Routes.LEADERBOARD) {
                                        popUpTo(Routes.COURSES)
                                    }
                                },
                                onExitToHub = {
                                    viewModel.clearRunOutcome()
                                    navController.popBackStack()
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
