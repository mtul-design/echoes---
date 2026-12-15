package com.echoes.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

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
    val colors = if (dark) darkEchoesColors(palette) else lightEchoesColors(palette)
    val onAccent = if (colors.accent.luminance() > 0.55f) Color(0xFF141310) else Color.White

    CompositionLocalProvider(
        LocalEchoesPalette provides palette,
        LocalEchoesColors provides colors,
    ) {
        MaterialTheme(
            colorScheme = if (dark) {
                darkColorScheme(
                    primary = colors.accent,
                    onPrimary = onAccent,
                    primaryContainer = colors.accent2,
                    onPrimaryContainer = colors.ctaInk,
                    secondary = colors.accent2,
                    onSecondary = colors.ctaInk,
                    tertiary = colors.accent3,
                    onTertiary = colors.ctaInk,
                    background = colors.background,
                    onBackground = colors.text,
                    surface = colors.sheet,
                    onSurface = colors.text,
                    surfaceVariant = colors.surfaceVariant,
                    onSurfaceVariant = colors.muted,
                    outline = colors.line,
                    error = colors.danger,
                    onError = Color.White,
                )
            } else {
                lightColorScheme(
                    primary = colors.accent,
                    onPrimary = onAccent,
                    primaryContainer = colors.accent2,
                    onPrimaryContainer = colors.text,
                    secondary = colors.accent2,
                    onSecondary = colors.text,
                    tertiary = colors.accent3,
                    onTertiary = colors.text,
                    background = colors.background,
                    onBackground = colors.text,
                    surface = colors.sheet,
                    onSurface = colors.text,
                    surfaceVariant = colors.surfaceVariant,
                    onSurfaceVariant = colors.muted,
                    outline = colors.line,
                    error = colors.danger,
                    onError = Color.White,
                )
            },
            typography = EchoesTypography,
            content = content,
        )
    }
}
