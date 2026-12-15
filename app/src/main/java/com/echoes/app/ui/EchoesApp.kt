package com.echoes.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.echoes.app.EchoesApplication
import com.echoes.app.core.model.Settings
import com.echoes.app.core.model.ThemeMode
import com.echoes.app.di.LocalAppContainer
import com.echoes.app.navigation.EchoesNavHost
import com.echoes.app.ui.components.EchoesBackground
import com.echoes.app.ui.theme.EchoesTheme
import com.echoes.app.ui.theme.toUiPalette
import com.echoes.app.ui.theme.toUiTheme

@Composable
fun EchoesApp() {
    val context = LocalContext.current
    val container = remember(context) {
        (context.applicationContext as EchoesApplication).container
    }
    val settings by container.settingsRepository.settings
        .collectAsStateWithLifecycle(initialValue = Settings())

    val dark = when (settings.theme) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    EchoesTheme(
        mode = settings.theme.toUiTheme(),
        palette = settings.palette.toUiPalette(),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Box(Modifier.fillMaxSize()) {
                EchoesBackground(Modifier.fillMaxSize())
                CompositionLocalProvider(LocalAppContainer provides container) {
                    EchoesNavHost()
                }
                SystemBars(dark = dark)
            }
        }
    }
}
