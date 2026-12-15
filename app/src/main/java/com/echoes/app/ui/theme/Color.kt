package com.echoes.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class EchoesPaletteColors(
    val accent: Color,
    val accent2: Color,
    val accent3: Color,
    val waveA: Color,
    val waveB: Color,
    val waveC: Color,
    val recB: Color,
    val recC: Color,
    val consoleStops: List<Color>,
)

enum class EchoesPalette(
    val dark: EchoesPaletteColors,
    val light: EchoesPaletteColors,
) {
    LAVENDER(
        dark = EchoesPaletteColors(
            accent = Color(0xFFB9A2FF),
            accent2 = Color(0xFFD9CDFF),
            accent3 = Color(0xFFFF6FB5),
            waveA = Color(0xFF8B6BFF),
            waveB = Color(0xFFD9CDFF),
            waveC = Color(0xFFFF6FB5),
            recB = Color(0xFFE4D9FF),
            recC = Color(0xFFFF9EC4),
            consoleStops = listOf(
                Color(0xFF0A1230),
                Color(0xFF132A72),
                Color(0xFF284BD8),
                Color(0xFF5377FF),
                Color(0xFFAEC4FF),
            ),
        ),
        light = EchoesPaletteColors(
            accent = Color(0xFF6E4BFF),
            accent2 = Color(0xFF9C7BFF),
            accent3 = Color(0xFFD63A7F),
            waveA = Color(0xFF8B6BFF),
            waveB = Color(0xFFD9CDFF),
            waveC = Color(0xFFFF6FB5),
            recB = Color(0xFFE4D9FF),
            recC = Color(0xFFFF9EC4),
            consoleStops = listOf(
                Color(0xFF0A1230),
                Color(0xFF132A72),
                Color(0xFF284BD8),
                Color(0xFF5377FF),
                Color(0xFFAEC4FF),
            ),
        ),
    ),
    MINT(
        dark = EchoesPaletteColors(
            accent = Color(0xFF4FE0B8),
            accent2 = Color(0xFFC9FFF1),
            accent3 = Color(0xFF6FA8FF),
            waveA = Color(0xFF12C98F),
            waveB = Color(0xFF9CF5D8),
            waveC = Color(0xFF7FD4FF),
            recB = Color(0xFFCFFFE9),
            recC = Color(0xFF7FE7C4),
            consoleStops = listOf(
                Color(0xFF041B16),
                Color(0xFF063026),
                Color(0xFF0A7A5F),
                Color(0xFF12C98F),
                Color(0xFFB9FFE8),
            ),
        ),
        light = EchoesPaletteColors(
            accent = Color(0xFF00876A),
            accent2 = Color(0xFF0EA981),
            accent3 = Color(0xFF2F6FD0),
            waveA = Color(0xFF12C98F),
            waveB = Color(0xFF9CF5D8),
            waveC = Color(0xFF7FD4FF),
            recB = Color(0xFFCFFFE9),
            recC = Color(0xFF7FE7C4),
            consoleStops = listOf(
                Color(0xFF041B16),
                Color(0xFF063026),
                Color(0xFF0A7A5F),
                Color(0xFF12C98F),
                Color(0xFFB9FFE8),
            ),
        ),
    ),
    SUNSET(
        dark = EchoesPaletteColors(
            accent = Color(0xFFFF8A5C),
            accent2 = Color(0xFFFFD9A8),
            accent3 = Color(0xFFFF5C8A),
            waveA = Color(0xFFFF5A3C),
            waveB = Color(0xFFFFC46B),
            waveC = Color(0xFFFF6FB5),
            recB = Color(0xFFFFE0B8),
            recC = Color(0xFFFFD24D),
            consoleStops = listOf(
                Color(0xFF210802),
                Color(0xFF3A1006),
                Color(0xFFB8361F),
                Color(0xFFFF6B4F),
                Color(0xFFFFD6B8),
            ),
        ),
        light = EchoesPaletteColors(
            accent = Color(0xFFC2451A),
            accent2 = Color(0xFFD9762B),
            accent3 = Color(0xFFD32A5C),
            waveA = Color(0xFFFF5A3C),
            waveB = Color(0xFFFFC46B),
            waveC = Color(0xFFFF6FB5),
            recB = Color(0xFFFFE0B8),
            recC = Color(0xFFFFD24D),
            consoleStops = listOf(
                Color(0xFF210802),
                Color(0xFF3A1006),
                Color(0xFFB8361F),
                Color(0xFFFF6B4F),
                Color(0xFFFFD6B8),
            ),
        ),
    ),
    GRAPHITE(
        dark = EchoesPaletteColors(
            accent = Color(0xFFB9B4CC),
            accent2 = Color(0xFFE2DEEC),
            accent3 = Color(0xFF8F8AA6),
            waveA = Color(0xFF6E6A8A),
            waveB = Color(0xFFE2DEEC),
            waveC = Color(0xFF9B96B3),
            recB = Color(0xFFEDEBF2),
            recC = Color(0xFFC9C5D6),
            consoleStops = listOf(
                Color(0xFF131217),
                Color(0xFF201E27),
                Color(0xFF4C485E),
                Color(0xFF8A85A0),
                Color(0xFFE2DEEC),
            ),
        ),
        light = EchoesPaletteColors(
            accent = Color(0xFF5E5975),
            accent2 = Color(0xFF7B7590),
            accent3 = Color(0xFF4A4560),
            waveA = Color(0xFF6E6A8A),
            waveB = Color(0xFFE2DEEC),
            waveC = Color(0xFF9B96B3),
            recB = Color(0xFFEDEBF2),
            recC = Color(0xFFC9C5D6),
            consoleStops = listOf(
                Color(0xFF131217),
                Color(0xFF201E27),
                Color(0xFF4C485E),
                Color(0xFF8A85A0),
                Color(0xFFE2DEEC),
            ),
        ),
    ),
}

@Immutable
data class EchoesColors(
    val dark: Boolean,
    val background: Color,
    val text: Color,
    val muted: Color,
    val dim: Color,
    val line: Color,
    val line2: Color,
    val glass: Color,
    val glass2: Color,
    val sheet: Color,
    val surfaceVariant: Color,
    val yellow: Color,
    val yellowInk: Color,
    val warn: Color,
    val warnInk: Color,
    val danger: Color,
    val accent: Color,
    val accent2: Color,
    val accent3: Color,
    val waveA: Color,
    val waveB: Color,
    val waveC: Color,
    val recB: Color,
    val recC: Color,
    val consoleStops: List<Color>,
    val ctaTop: Color,
    val ctaBottom: Color,
    val ctaInk: Color,
    val ctaLine: Color,
    val btnTop: Color,
    val btnBottom: Color,
    val btnInk: Color,
    val btnLine: Color,
    val selTop: Color,
    val selBottom: Color,
    val selInk: Color,
    val glowAlpha: Float,
)

fun darkEchoesColors(palette: EchoesPalette): EchoesColors {
    val p = palette.dark
    return EchoesColors(
        dark = true,
        background = Color(0xFF050506),
        text = Color(0xFFF2F1EC),
        muted = Color(0x85FFFFFF),
        dim = Color(0x66FFFFFF),
        line = Color(0x1AFFFFFF),
        line2 = Color(0x0FFFFFFF),
        glass = Color(0x0DFFFFFF),
        glass2 = Color(0x08FFFFFF),
        sheet = Color(0xFF121215),
        surfaceVariant = Color(0xFF16161B),
        yellow = Color(0xFFE8FF52),
        yellowInk = Color(0xFFE8FF52),
        warn = Color(0xFFFFC46B),
        warnInk = Color(0xFFFFC46B),
        danger = Color(0xFFFF6B5B),
        accent = p.accent,
        accent2 = p.accent2,
        accent3 = p.accent3,
        waveA = p.waveA,
        waveB = p.waveB,
        waveC = p.waveC,
        recB = p.recB,
        recC = p.recC,
        consoleStops = p.consoleStops,
        ctaTop = Color(0xFFFFFEF8),
        ctaBottom = Color(0xFFEEE8D9),
        ctaInk = Color(0xFF141310),
        ctaLine = Color(0x8CFFFFFF),
        btnTop = Color(0xFFFFFEF8),
        btnBottom = Color(0xFFEEE8D9),
        btnInk = Color(0xFF141310),
        btnLine = Color(0x8CFFFFFF),
        selTop = Color(0xFFFFFEF8),
        selBottom = Color(0xFFEEE8D9),
        selInk = Color(0xFF141310),
        glowAlpha = 0.16f,
    )
}

fun lightEchoesColors(palette: EchoesPalette): EchoesColors {
    val p = palette.light
    return EchoesColors(
        dark = false,
        background = Color(0xFFF3F1EA),
        text = Color(0xFF141310),
        muted = Color(0x8F141310),
        dim = Color(0x7A141310),
        line = Color(0x1F141310),
        line2 = Color(0x12141310),
        glass = Color(0xA8FFFFFF),
        glass2 = Color(0x7AFFFFFF),
        sheet = Color(0xFFFCFBF7),
        surfaceVariant = Color(0xFFEAE6DA),
        yellow = Color(0xFFE8FF52),
        yellowInk = Color(0xFF667400),
        warn = Color(0xFFFFC46B),
        warnInk = Color(0xFF8A4B00),
        danger = Color(0xFFC0392B),
        accent = p.accent,
        accent2 = p.accent2,
        accent3 = p.accent3,
        waveA = p.waveA,
        waveB = p.waveB,
        waveC = p.waveC,
        recB = p.recB,
        recC = p.recC,
        consoleStops = p.consoleStops,
        ctaTop = Color(0xFF2B2A26),
        ctaBottom = Color(0xFF111110),
        ctaInk = Color(0xFFF7F5EC),
        ctaLine = Color(0x80141310),
        btnTop = Color(0xFFFFFDF6),
        btnBottom = Color(0xFFEFE9DA),
        btnInk = Color(0xFF141310),
        btnLine = Color(0x24141310),
        selTop = Color(0xFFFFFFFF),
        selBottom = Color(0xFFF4F0E4),
        selInk = Color(0xFF141310),
        glowAlpha = 0.10f,
    )
}

val LocalEchoesPalette = staticCompositionLocalOf { EchoesPalette.LAVENDER }

val LocalEchoesColors = staticCompositionLocalOf { darkEchoesColors(EchoesPalette.LAVENDER) }

enum class EchoesThemeMode {
    LIGHT,
    DARK,
    SYSTEM,
}

val EchoesLightBackground = Color(0xFFF3F1EA)
val EchoesLightText = Color(0xFF141310)
val EchoesLightMuted = Color(0x8F141310)
val EchoesDarkBackground = Color(0xFF050506)
val EchoesDarkText = Color(0xFFF2F1EC)
val EchoesDarkMuted = Color(0x85FFFFFF)
