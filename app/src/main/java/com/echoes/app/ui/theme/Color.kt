package com.echoes.app.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

enum class EchoesPalette(
    val accent: Color,
    val accent2: Color,
    val accent3: Color,
    val waveA: Color,
    val waveB: Color,
    val waveC: Color,
) {
    LAVENDER(
        accent = Color(0xFF7A5CFF),
        accent2 = Color(0xFFB9A2FF),
        accent3 = Color(0xFFFF6FB5),
        waveA = Color(0xFF5936FF),
        waveB = Color(0xFFC9A7FF),
        waveC = Color(0xFFFF6FB5),
    ),
    MINT(
        accent = Color(0xFF0FBFA0),
        accent2 = Color(0xFF74E7CB),
        accent3 = Color(0xFFFF4FD8),
        waveA = Color(0xFF0B9C86),
        waveB = Color(0xFF35D6FF),
        waveC = Color(0xFFA46BFF),
    ),
    SUNSET(
        accent = Color(0xFFFF6B4F),
        accent2 = Color(0xFFFFB39D),
        accent3 = Color(0xFFFFD84D),
        waveA = Color(0xFFFF5A3C),
        waveB = Color(0xFFFF9F1C),
        waveC = Color(0xFFFFD84D),
    ),
    GRAPHITE(
        accent = Color(0xFF6E6A8A),
        accent2 = Color(0xFFABA6C4),
        accent3 = Color(0xFFABA6C4),
        waveA = Color(0xFF6E6A8A),
        waveB = Color(0xFFABA6C4),
        waveC = Color(0xFF6E6A8A),
    ),
}

val LocalEchoesPalette = staticCompositionLocalOf { EchoesPalette.LAVENDER }

enum class EchoesThemeMode {
    LIGHT,
    DARK,
    SYSTEM,
}

val EchoesLightBackground = Color(0xFFF3F5FB)
val EchoesLightText = Color(0xFF101320)
val EchoesLightMuted = Color(0xFF6C7486)
val EchoesDarkBackground = Color(0xFF08090E)
val EchoesDarkText = Color(0xFFF2F4F8)
val EchoesDarkMuted = Color(0xFF8A93A8)
