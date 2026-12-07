package com.echoes.app.ui

import com.echoes.app.core.model.Palette
import com.echoes.app.core.model.ThemeMode
import com.echoes.app.ui.theme.EchoesPalette
import com.echoes.app.ui.theme.EchoesThemeMode
import com.echoes.app.ui.theme.toUiPalette
import com.echoes.app.ui.theme.toUiTheme
import org.junit.Assert.assertEquals
import org.junit.Test

class ThemeMappingTest {
    @Test
    fun themeModes_mapOneToOne() {
        assertEquals(EchoesThemeMode.LIGHT, ThemeMode.LIGHT.toUiTheme())
        assertEquals(EchoesThemeMode.DARK, ThemeMode.DARK.toUiTheme())
        assertEquals(EchoesThemeMode.SYSTEM, ThemeMode.SYSTEM.toUiTheme())
    }

    @Test
    fun palettes_mapOneToOne() {
        assertEquals(EchoesPalette.LAVENDER, Palette.LAVENDER.toUiPalette())
        assertEquals(EchoesPalette.MINT, Palette.MINT.toUiPalette())
        assertEquals(EchoesPalette.SUNSET, Palette.SUNSET.toUiPalette())
        assertEquals(EchoesPalette.GRAPHITE, Palette.GRAPHITE.toUiPalette())
    }
}
