package com.echoes.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import com.echoes.app.ui.theme.LocalEchoesColors
import kotlin.math.max

/**
 * Aura app background: fine dot grid plus palette washes in the corners
 * and a soft accent glow at the bottom (dark theme only).
 */
@Composable
fun EchoesBackground(modifier: Modifier = Modifier) {
    val colors = LocalEchoesColors.current
    val accent = colors.accent
    val accent2 = colors.accent2
    val accent3 = colors.accent3

    Canvas(modifier) {
        drawRect(colors.background)
        val w = size.width
        val h = size.height
        val big = max(w, h)

        // top-right wash
        if (colors.dark) {
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(accent2.copy(alpha = 0.16f), Color.Transparent),
                    center = Offset(w * 0.94f, -h * 0.08f),
                    radius = w * 0.74f,
                ),
            )
            // top-left wash
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(accent.copy(alpha = 0.18f), Color.Transparent),
                    center = Offset(-w * 0.08f, -h * 0.06f),
                    radius = w * 0.68f,
                ),
            )
            // bottom glow
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(accent.copy(alpha = colors.glowAlpha), Color.Transparent),
                    center = Offset(w * 0.5f, h * 1.1f),
                    radius = big * 0.62f,
                ),
            )
        } else {
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(accent3.copy(alpha = 0.10f), Color.Transparent),
                    center = Offset(w * 0.94f, -h * 0.08f),
                    radius = w * 0.74f,
                ),
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(accent.copy(alpha = 0.12f), Color.Transparent),
                    center = Offset(-w * 0.08f, -h * 0.06f),
                    radius = w * 0.68f,
                ),
            )
        }

        // 13dp dot grid
        val step = 13.dp.toPx()
        val radius = 0.7.dp.toPx()
        val dotColor = if (colors.dark) Color(0x13FFFFFF) else Color(0x12141310)
        val points = ArrayList<Offset>()
        var y = step / 2f
        while (y < h) {
            var x = step / 2f
            while (x < w) {
                points.add(Offset(x, y))
                x += step
            }
            y += step
        }
        drawPoints(
            points = points,
            pointMode = PointMode.Points,
            color = dotColor,
            strokeWidth = radius * 2f,
            cap = StrokeCap.Round,
        )
    }
}

/**
 * Full-bleed recording stage: dark base with palette glow rising from the
 * bottom edge, matching the Aura recording screen.
 */
@Composable
fun AuraStageBackground(modifier: Modifier = Modifier) {
    val colors = LocalEchoesColors.current
    val accent = colors.accent
    val accent3 = colors.accent3

    Canvas(modifier.fillMaxSize()) {
        drawRect(Color(0xFF050506))
        val w = size.width
        val h = size.height
        val big = max(w, h)
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(accent.copy(alpha = 0.62f), Color.Transparent),
                center = Offset(w * 0.5f, h * 1.06f),
                radius = big * 0.78f,
            ),
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(accent3.copy(alpha = 0.52f), Color.Transparent),
                center = Offset(w * 0.5f, h * 1.08f),
                radius = big * 0.60f,
            ),
        )
    }
}
