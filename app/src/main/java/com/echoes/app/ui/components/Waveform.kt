package com.echoes.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin

@Composable
fun Waveform(
    level: Float,
    active: Boolean,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "waveform")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(3_400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "wavePhase",
    )
    val accent = MaterialTheme.colorScheme.primary
    val accent2 = MaterialTheme.colorScheme.secondary

    Canvas(modifier) {
        val width = size.width
        val height = size.height
        val centerY = height / 2f
        val spread = height * 0.28f
        val lvl = if (active) level.coerceIn(0.03f, 1f) else 0.035f
        val count = 18

        for (index in 0 until count) {
            val offset = -1f + 2f * index / (count - 1)
            val edge = abs(offset)
            val edgeFactor = (1f - edge).toDouble().pow(1.15).toFloat()
            val amplitude = height * 0.16f *
                (0.25f + 0.75f * edgeFactor) *
                (0.2f + 1.35f * lvl)

            val path = Path()
            var x = 0f
            while (x <= width) {
                val u = x / width
                val envelope = sin(PI * u).pow(1.1).toFloat()
                val y = centerY +
                    offset * spread * envelope +
                    amplitude * envelope * sin(u * (2 * PI).toFloat() * 1.25f + phase + index * 0.12f) +
                    amplitude * 0.3f * envelope * sin(u * (2 * PI).toFloat() * 2.6f - phase * 1.15f + index * 0.2f)
                if (x == 0f) path.moveTo(x, y) else path.lineTo(x, y)
                x += 6f
            }

            drawPath(
                path = path,
                brush = Brush.horizontalGradient(
                    listOf(
                        accent.copy(alpha = 0f),
                        accent,
                        accent2,
                        accent.copy(alpha = 0f),
                    ),
                ),
                style = Stroke(
                    width = (2.1f - edge * 1.0f).dp.toPx(),
                    cap = StrokeCap.Round,
                ),
            )
        }
    }
}
