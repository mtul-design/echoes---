package com.echoes.app.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.echoes.app.BuildConfig
import com.echoes.app.di.AppContainer
import com.echoes.app.di.LocalAppContainer
import com.echoes.app.feature.detail.DetailScreen
import com.echoes.app.feature.history.HistoryScreen
import com.echoes.app.feature.home.HomeScreen
import com.echoes.app.feature.record.RecordScreen
import com.echoes.app.feature.settings.SettingsScreen
import com.echoes.app.feature.trash.TrashScreen
import com.echoes.app.spike.AsrSpikeScreen

private object Routes {
    const val HOME = "home"
    const val HISTORY = "history"
    const val SETTINGS = "settings"
    const val TRASH = "trash"
    const val RECORD = "record"
    const val DETAIL = "detail/{sessionId}"
    const val SPIKE = "spike"

    fun detail(sessionId: String) = "detail/$sessionId"
}

@Composable
fun EchoesNavHost(container: AppContainer = LocalAppContainer.current) {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = Routes.HOME,
    ) {
        composable(Routes.HOME) {
            HomeScreen(
                sessionRepository = container.sessionRepository,
                settingsRepository = container.settingsRepository,
                recordingController = container.recordingController,
                onHistory = { navController.navigate(Routes.HISTORY) },
                onSettings = { navController.navigate(Routes.SETTINGS) },
                onOpenSession = { navController.navigate(Routes.detail(it)) },
                onStartRecording = { navController.navigate(Routes.RECORD) },
                onReturnToRecording = { navController.navigate(Routes.RECORD) },
            )
        }

        composable(Routes.RECORD) {
            RecordScreen(
                container = container,
                onDone = { navController.popBackStack(Routes.HOME, inclusive = false) },
                onMinimize = { navController.popBackStack() },
            )
        }

        composable(Routes.HISTORY) {
            HistoryScreen(
                sessionRepository = container.sessionRepository,
                onBack = { navController.popBackStack() },
                onOpenSession = { navController.navigate(Routes.detail(it)) },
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
                onBack = { navController.popBackStack() },
                onOpenTrash = { navController.navigate(Routes.TRASH) },
                onOpenSpike = if (BuildConfig.DEBUG) {
                    { navController.navigate(Routes.SPIKE) }
                } else {
                    null
                },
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
                aiClient = container.aiClient,
                aiSettingsRepository = container.aiSettingsRepository,
                sessionId = entry.arguments?.getString("sessionId").orEmpty(),
                onBack = { navController.popBackStack() },
            )
        }

        if (BuildConfig.DEBUG) {
            composable(Routes.SPIKE) {
                AsrSpikeScreen(onBack = { navController.popBackStack() })
            }
        }
    }
}
