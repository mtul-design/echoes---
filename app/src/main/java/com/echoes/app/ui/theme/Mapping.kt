package com.echoes.app.ui.theme

import com.echoes.app.core.model.Palette
import com.echoes.app.core.model.ThemeMode

fun ThemeMode.toUiTheme(): EchoesThemeMode = when (this) {
    ThemeMode.LIGHT -> EchoesThemeMode.LIGHT
    ThemeMode.DARK -> EchoesThemeMode.DARK
    ThemeMode.SYSTEM -> EchoesThemeMode.SYSTEM
}

fun Palette.toUiPalette(): EchoesPalette = when (this) {
    Palette.LAVENDER -> EchoesPalette.LAVENDER
    Palette.MINT -> EchoesPalette.MINT
    Palette.SUNSET -> EchoesPalette.SUNSET
    Palette.GRAPHITE -> EchoesPalette.GRAPHITE
}
