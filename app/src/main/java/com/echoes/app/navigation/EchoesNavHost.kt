package com.echoes.app.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.echoes.app.di.AppContainer
import com.echoes.app.di.LocalAppContainer
import com.echoes.app.feature.detail.DetailScreen
import com.echoes.app.feature.history.HistoryScreen
import com.echoes.app.feature.home.HomeScreen
import com.echoes.app.feature.record.RecordScreen
import com.echoes.app.feature.settings.SettingsScreen
import com.echoes.app.feature.trash.TrashScreen
import com.echoes.app.ui.SystemBars
import com.echoes.app.ui.theme.LocalEchoesColors

private object Routes {
    const val HOME = "home"
    const val HISTORY = "history"
    const val SETTINGS = "settings"
    const val TRASH = "trash"
    const val RECORD = "record?sessionId={sessionId}"
    const val DETAIL = "detail/{sessionId}"

    fun detail(sessionId: String) = "detail/$sessionId"

    fun record(sessionId: String? = null) =
        if (sessionId == null) "record" else "record?sessionId=$sessionId"
}

@Composable
fun EchoesNavHost(container: AppContainer = LocalAppContainer.current) {
    val navController = rememberNavController()
    val current by navController.currentBackStackEntryAsState()
    // The full-bleed recording stage stays dark in both themes.
    SystemBars(dark = LocalEchoesColors.current.dark || current?.destination?.route == Routes.RECORD)

    NavHost(
        navController = navController,
        startDestination = Routes.HOME,
        enterTransition = {
            fadeIn(tween(190)) + slideInHorizontally(tween(260)) { it / 12 }
        },
        exitTransition = {
            fadeOut(tween(140)) + slideOutHorizontally(tween(200)) { -it / 18 }
        },
        popEnterTransition = {
            fadeIn(tween(180)) + slideInHorizontally(tween(240)) { -it / 12 }
        },
        popExitTransition = {
            fadeOut(tween(140)) + slideOutHorizontally(tween(200)) { it / 12 }
        },
    ) {
        composable(Routes.HOME) {
            HomeScreen(
                sessionRepository = container.sessionRepository,
                settingsRepository = container.settingsRepository,
                recordingController = container.recordingController,
                updateChecker = container.updateChecker,
                updateInstaller = container.updateInstaller,
                onHistory = { navController.navigate(Routes.HISTORY) },
                onSettings = { navController.navigate(Routes.SETTINGS) },
                onOpenSession = { navController.navigate(Routes.detail(it)) },
                onStartRecording = { navController.navigate(Routes.record()) },
                onReturnToRecording = { navController.navigate(Routes.record()) },
            )
        }

        composable(
            route = Routes.RECORD,
            arguments = listOf(
                navArgument("sessionId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
        ) { entry ->
            RecordScreen(
                container = container,
                appendSessionId = entry.arguments?.getString("sessionId"),
                onDone = { navController.popBackStack(Routes.HOME, inclusive = false) },
                onMinimize = { navController.popBackStack() },
            )
        }

        composable(Routes.HISTORY) {
            HistoryScreen(
                sessionRepository = container.sessionRepository,
                recordingController = container.recordingController,
                onBack = { navController.popBackStack() },
                onOpenSession = { navController.navigate(Routes.detail(it)) },
                onReturnToRecording = { navController.navigate(Routes.record()) },
            )
        }

        composable(Routes.SETTINGS) {
            SettingsScreen(
                settingsRepository = container.settingsRepository,
                sessionRepository = container.sessionRepository,
                aiSettingsRepository = container.aiSettingsRepository,
                aiModelsRepository = container.aiClient,
                speechSettingsRepository = container.speechSettingsRepository,
                speechModelsRepository = container.aiClient,
                modelManager = container.sttModelManager,
                updateChecker = container.updateChecker,
                updateInstaller = container.updateInstaller,
                onBack = { navController.popBackStack() },
                onOpenTrash = { navController.navigate(Routes.TRASH) },
            )
        }

        composable(Routes.TRASH) {
            TrashScreen(
                sessionRepository = container.sessionRepository,
                onBack = { navController.popBackStack() },
            )
        }

        composable(
            route = Routes.DETAIL,
            arguments = listOf(navArgument("sessionId") { type = NavType.StringType }),
        ) { entry ->
            DetailScreen(
                sessionRepository = container.sessionRepository,
                settingsRepository = container.settingsRepository,
                aiClient = container.aiClient,
                aiSettingsRepository = container.aiSettingsRepository,
                retranscriber = container.sessionRetranscriber,
                recordingController = container.recordingController,
                sessionId = entry.arguments?.getString("sessionId").orEmpty(),
                onBack = { navController.popBackStack() },
                onContinue = {
                    navController.navigate(
                        Routes.record(entry.arguments?.getString("sessionId")),
                    )
                },
                onReturnToRecording = { navController.navigate(Routes.record()) },
            )
        }
    }
}
