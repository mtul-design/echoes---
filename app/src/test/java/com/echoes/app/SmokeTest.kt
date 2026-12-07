package com.echoes.app

import com.echoes.app.ui.theme.EchoesPalette
import com.echoes.app.ui.theme.EchoesThemeMode
import org.junit.Assert.assertEquals
import org.junit.Test

class SmokeTest {
    @Test
    fun palettes_areFour() {
        assertEquals(4, EchoesPalette.entries.size)
    }

    @Test
    fun themeModes_areThree() {
        assertEquals(3, EchoesThemeMode.entries.size)
    }
}
