package com.echoes.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

enum class AuraKind {
    MINT,
    BLUE,
    VIOLET,
    ROSE,
    EMBER,
}

/** Stable colour by recording length: short runs are cool, long ones warm. */
fun auraForDuration(durationMs: Long): AuraKind {
    val seconds = (durationMs / 1000).coerceAtLeast(0)
    return when {
        seconds < 60 -> AuraKind.MINT
        seconds < 300 -> AuraKind.BLUE
        seconds < 900 -> AuraKind.VIOLET
        seconds < 1800 -> AuraKind.ROSE
        else -> AuraKind.EMBER
    }
}

@Immutable
data class AuraStyle(
    val stops: List<Color>,
    val ink: Color,
    val title: Color,
    val sub: Color,
    val day: Color,
    val glow: Color,
)

fun auraStyle(kind: AuraKind, dark: Boolean): AuraStyle = if (dark) {
    when (kind) {
        AuraKind.MINT -> AuraStyle(
            stops = listOf(Color(0xFF05241B), Color(0xFF073527), Color(0xFF0B8C6A), Color(0xFF12C98F), Color(0xFF8AFFC9)),
            ink = Color.White,
            title = Color.White,
            sub = Color(0xB8FFFFFF),
            day = Color(0x9EFFFFFF),
            glow = Color(0x8012C98F),
        )
        AuraKind.BLUE -> AuraStyle(
            stops = listOf(Color(0xFF06152F), Color(0xFF081F46), Color(0xFF2248C9), Color(0xFF3F6DFF), Color(0xFF79C4FF)),
            ink = Color.White,
            title = Color.White,
            sub = Color(0xB8FFFFFF),
            day = Color(0x9EFFFFFF),
            glow = Color(0x803F6DFF),
        )
        AuraKind.VIOLET -> AuraStyle(
            stops = listOf(Color(0xFF1A0A35), Color(0xFF27104E), Color(0xFF5D3FE0), Color(0xFF8B6BFF), Color(0xFFB9A2FF)),
            ink = Color.White,
            title = Color.White,
            sub = Color(0xB8FFFFFF),
            day = Color(0x9EFFFFFF),
            glow = Color(0x808B6BFF),
        )
        AuraKind.ROSE -> AuraStyle(
            stops = listOf(Color(0xFF25060D), Color(0xFF390913), Color(0xFF8F1234), Color(0xFFFF4F6D), Color(0xFFFF7D84)),
            ink = Color.White,
            title = Color.White,
            sub = Color(0xB8FFFFFF),
            day = Color(0x9EFFFFFF),
            glow = Color(0x80FF4F6D),
        )
        AuraKind.EMBER -> AuraStyle(
            stops = listOf(Color(0xFF290806), Color(0xFF3D0E06), Color(0xFFBD2F19), Color(0xFFFF5A3C), Color(0xFFFFB24D)),
            ink = Color.White,
            title = Color.White,
            sub = Color(0xB8FFFFFF),
            day = Color(0x9EFFFFFF),
            glow = Color(0x80FF5A3C),
        )
    }
} else {
    when (kind) {
        AuraKind.MINT -> AuraStyle(
            stops = listOf(Color.White, Color(0xFFEFFFFA), Color(0xFFBDFDE8), Color(0xFF86ECCD), Color(0xFF6FE6C1)),
            ink = Color(0xFF0B7A5A),
            title = Color(0xFF171310),
            sub = Color(0x94171310),
            day = Color(0x94171310),
            glow = Color(0x8012C98F),
        )
        AuraKind.BLUE -> AuraStyle(
            stops = listOf(Color.White, Color(0xFFF0F6FF), Color(0xFFC4DDFF), Color(0xFF9BC1FF), Color(0xFF79A9FF)),
            ink = Color(0xFF2450C9),
            title = Color(0xFF171310),
            sub = Color(0x94171310),
            day = Color(0x94171310),
            glow = Color(0x733B6DFF),
        )
        AuraKind.VIOLET -> AuraStyle(
            stops = listOf(Color.White, Color(0xFFF7F2FF), Color(0xFFE2D2FF), Color(0xFFC3AAFF), Color(0xFFAB8CFF)),
            ink = Color(0xFF5D3FE0),
            title = Color(0xFF171310),
            sub = Color(0x94171310),
            day = Color(0x94171310),
            glow = Color(0x808B6BFF),
        )
        AuraKind.ROSE -> AuraStyle(
            stops = listOf(Color.White, Color(0xFFFFF3F6), Color(0xFFFFD3DD), Color(0xFFFFADBE), Color(0xFFFF92AA)),
            ink = Color(0xFFB3204A),
            title = Color(0xFF171310),
            sub = Color(0x94171310),
            day = Color(0x94171310),
            glow = Color(0x73FF4F6D),
        )
        AuraKind.EMBER -> AuraStyle(
            stops = listOf(Color.White, Color(0xFFFFF7EF), Color(0xFFFFE1C7), Color(0xFFFFBB8A), Color(0xFFFFA568)),
            ink = Color(0xFFA33A12),
            title = Color(0xFF171310),
            sub = Color(0x94171310),
            day = Color(0x94171310),
            glow = Color(0x80FF6B4F),
        )
    }
}

@Composable
fun auraStyle(kind: AuraKind): AuraStyle {
    val colors = LocalEchoesColors.current
    return auraStyle(kind, colors.dark)
}
