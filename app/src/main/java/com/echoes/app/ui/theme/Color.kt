package com.echoes.app.ui.theme

import androidx.compose.ui.graphics.Color

enum class EchoesPalette(
    val accent: Color,
    val accent2: Color,
) {
    LAVENDER(Color(0xFF7A5CFF), Color(0xFFB9A2FF)),
    MINT(Color(0xFF0FBFA0), Color(0xFF74E7CB)),
    SUNSET(Color(0xFFFF6B4F), Color(0xFFFFB39D)),
    GRAPHITE(Color(0xFF6E6A8A), Color(0xFFABA6C4)),
}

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
