package com.echoes.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.echoes.app.core.model.VizStyle
import com.echoes.app.ui.theme.LocalEchoesColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

@Composable
fun Waveform(
    level: Float,
    active: Boolean,
    viz: VizStyle,
    modifier: Modifier = Modifier,
    waveColors: List<Color>? = null,
) {
    var seconds by remember { mutableFloatStateOf(0f) }
    val moving = active && level > 0.008f && motionEnabled()
    val amplitude by animateFloatAsState(
        if (active) 1f else 0f, tween(200), label = "waveEnvelope",
    )
    LaunchedEffect(moving) {
        if (!moving) return@LaunchedEffect
        var previous = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val delta = now - previous
            // Limit expensive curve redraws, including on 120 Hz displays.
            if (delta >= 32_000_000L) {
                seconds += delta.coerceAtMost(80_000_000L) / 1_000_000_000f
                previous = now
            }
        }
    }

    val colors = LocalEchoesColors.current
    val waveA = waveColors?.getOrNull(0) ?: colors.waveA
    val waveB = waveColors?.getOrNull(1) ?: colors.waveB
    val waveC = waveColors?.getOrNull(2) ?: colors.waveC
    val glowColor = colors.waveC

    Canvas(modifier) {
        if (size.minDimension <= 0f) return@Canvas
        val gated = ((level - 0.008f) / 0.12f).coerceIn(0f, 1f)
        val visual = 0.015f + amplitude * (gated * 0.95f + 0.005f)
        val pulse = 0.88f + 0.12f * sin(seconds * 2.3f)
        val lv = visual.pow(0.65f) * pulse
        if (colors.accent3 != colors.accent2) {
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        glowColor.copy(alpha = 0.04f + 0.10f * lv),
                        Color.Transparent,
                    ),
                    center = Offset(size.width / 2f, size.height / 2f),
                    radius = size.height * 0.5f,
                ),
            )
        }
        when (viz) {
            VizStyle.WAVES -> drawWaves(lv, seconds, waveA, waveB, waveC)
            VizStyle.SPECTRUM -> drawSpectrum(lv, seconds, waveA, waveB, waveC)
        }
    }
}

private fun DrawScope.drawWaves(
    lv: Float,
    t: Float,
    waveA: Color,
    waveB: Color,
    waveC: Color,
) {
    val width = size.width
    val height = size.height
    val scale = height / 150f
    val base = height / 2f + sin(t * 0.55f) * 2f * lv * scale
    val spread = 44f * scale * (lv * 2f).coerceIn(0.10f, 1f)
    val count = 18
    val brush = waveBrush(width, waveA, waveB, waveC)
    val paths = ArrayList<Pair<Path, Float>>(count)

    repeat(count) { index ->
        val off = -1f + 2f * index / (count - 1)
        val edge = abs(off)
        val ampF = 0.3f + 0.7f * (1f - edge).pow(1.6f)
        val amplitude = 38f * scale * ampF * lv + 0.7f
        val phase = index * 0.14f
        val path = Path()
        var x = 0f
        while (x <= width) {
            val u = x / width
            val env = sin(PI * u).pow(1.15).toFloat()
            val y = base +
                off * spread * env +
                amplitude * env *
                sin(u * (2 * PI).toFloat() * (1.3f + index * 0.02f) + t * (0.85f + index * 0.02f) + phase) +
                amplitude * 0.32f * env *
                sin(u * (2 * PI).toFloat() * (2.7f + index * 0.04f) - t * 1.1f + phase * 1.4f)
            if (x == 0f) path.moveTo(x, y) else path.lineTo(x, y)
            x += maxOf(5f * scale, width / 160f)
        }
        val opacity = ((0.07f + 0.93f * (1f - edge).pow(1.6f)) * (0.4f + 0.6f * lv) * 1.25f)
            .coerceIn(0f, 1f)
        paths.add(path to opacity)
    }

    paths.getOrNull(count / 2)?.let { (path, _) ->
        drawPath(
            path = path,
            brush = brush,
            alpha = (0.10f + 0.24f * lv).coerceIn(0f, 0.4f),
            style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round),
        )
    }

    paths.forEachIndexed { index, (path, opacity) ->
        val edge = abs(-1f + 2f * index / (count - 1))
        drawPath(
            path = path,
            brush = brush,
            alpha = opacity,
            style = Stroke(
                width = (1.95f - 1.05f * edge).dp.toPx(),
                cap = StrokeCap.Round,
            ),
        )
    }
}

private fun DrawScope.drawSpectrum(
    lv: Float,
    t: Float,
    waveA: Color,
    waveB: Color,
    waveC: Color,
) {
    val width = size.width
    val height = size.height
    val scale = height / 150f
    val centerY = height / 2f
    val level = lv.coerceAtLeast(0.05f)
    val count = 58
    val pad = 26f * scale
    val gap = (width - pad * 2) / (count - 1)
    val path = Path()

    repeat(count) { index ->
        val u = index / (count - 1f)
        val edge = sin(PI * u).pow(0.6).toFloat()
        val hump = exp(-((u - 0.5f) / 0.13f).pow(2)) * 1.15f +
            exp(-((u - 0.25f) / 0.085f).pow(2)) * 0.46f +
            exp(-((u - 0.75f) / 0.085f).pow(2)) * 0.42f +
            0.05f
        val wobble = 0.58f + 0.42f * sin(index * 0.6f + t * 1.7f) * sin(index * 0.19f - t * 0.6f)
        val bar = 1.4f * scale + 48f * scale * level * hump * edge * wobble
        val x = pad + index * gap
        path.moveTo(x, centerY - bar)
        path.lineTo(x, centerY + bar)
    }

    val brush = waveBrush(width, waveA, waveB, waveC)
    drawPath(
        path = path,
        brush = brush,
        alpha = 0.4f,
        style = Stroke(width = 5.5.dp.toPx(), cap = StrokeCap.Round),
    )
    drawPath(
        path = path,
        brush = brush,
        style = Stroke(width = 1.3.dp.toPx(), cap = StrokeCap.Round),
    )
}

private fun waveBrush(width: Float, waveA: Color, waveB: Color, waveC: Color): Brush =
    Brush.horizontalGradient(
        0f to Color.Transparent,
        0.06f to waveA,
        0.35f to waveB,
        0.6f to waveC,
        0.9f to waveA,
        1f to Color.Transparent,
        startX = 0f,
        endX = width,
    )
