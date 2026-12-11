package com.echoes.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color

@Composable
fun EchoesTheme(
    mode: EchoesThemeMode = EchoesThemeMode.SYSTEM,
    palette: EchoesPalette = EchoesPalette.LAVENDER,
    content: @Composable () -> Unit,
) {
    val dark = when (mode) {
        EchoesThemeMode.LIGHT -> false
        EchoesThemeMode.DARK -> true
        EchoesThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    CompositionLocalProvider(LocalEchoesPalette provides palette) {
        MaterialTheme(
            colorScheme = if (dark) darkColors(palette) else lightColors(palette),
            typography = EchoesTypography,
            content = content,
        )
    }
}

private fun lightColors(palette: EchoesPalette) = lightColorScheme(
    primary = palette.accent,
    onPrimary = Color.White,
    primaryContainer = palette.accent2,
    onPrimaryContainer = EchoesLightText,
    secondary = palette.accent2,
    onSecondary = EchoesLightText,
    background = EchoesLightBackground,
    onBackground = EchoesLightText,
    surface = EchoesLightBackground,
    onSurface = EchoesLightText,
    surfaceVariant = Color(0xFFE9ECF5),
    onSurfaceVariant = EchoesLightMuted,
    outline = Color(0xFFD5DAE8),
)

private fun darkColors(palette: EchoesPalette) = darkColorScheme(
    primary = palette.accent,
    onPrimary = Color.White,
    primaryContainer = palette.accent2,
    onPrimaryContainer = EchoesDarkText,
    secondary = palette.accent2,
    onSecondary = EchoesDarkText,
    background = EchoesDarkBackground,
    onBackground = EchoesDarkText,
    surface = Color(0xFF0F1118),
    onSurface = EchoesDarkText,
    surfaceVariant = Color(0xFF161A24),
    onSurfaceVariant = EchoesDarkMuted,
    outline = Color(0xFF262B38),
)
