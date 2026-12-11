package com.echoes.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.echoes.app.ui.theme.LocalEchoesPalette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Soft palette blob at the bottom, slowly breathing like a flame.
 */
@Composable
fun EchoesBackground(modifier: Modifier = Modifier) {
    val palette = LocalEchoesPalette.current
    val k = if (MaterialTheme.colorScheme.background.luminance() < 0.5f) 1f else 0.55f

    val transition = rememberInfiniteTransition(label = "aurora")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(9_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "phase",
    )

    Box(modifier) {
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            palette.accent.copy(alpha = 0.06f * k),
                            Color.Transparent,
                            Color.Transparent,
                        ),
                    ),
                ),
        )
        Box(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.62f)
                .align(Alignment.BottomCenter)
                .blur(80.dp),
        ) {
            FlameOrb(
                color = palette.accent,
                alpha = 0.45f * k,
                size = 380.dp,
                x = 18.dp * sin(phase),
                y = 60.dp + 10.dp * cos(phase * 0.9f),
                scale = 1f + sin(phase * 1.2f) * 0.04f,
            )
            FlameOrb(
                color = palette.accent3,
                alpha = 0.34f * k,
                size = 260.dp,
                x = -100.dp + 16.dp * sin(phase * 0.8f + 1.7f),
                y = 90.dp + 12.dp * cos(phase * 1.1f),
                scale = 0.95f + sin(phase * 1.4f + 0.8f) * 0.07f,
            )
            FlameOrb(
                color = palette.accent2,
                alpha = 0.30f * k,
                size = 280.dp,
                x = 105.dp + 14.dp * sin(phase * 1.1f + 3.1f),
                y = 75.dp + 10.dp * cos(phase * 0.7f + 1.1f),
                scale = 0.98f + cos(phase * 1.3f + 2f) * 0.06f,
            )
            FlameOrb(
                color = palette.accent2,
                alpha = 0.42f * k,
                size = 180.dp,
                x = 10.dp * sin(phase * 1.3f + 2.4f),
                y = 40.dp + 8.dp * cos(phase * 1.5f),
                scale = 1f + sin(phase * 1.8f) * 0.08f,
            )
        }
    }
}

@Composable
private fun BoxScope.FlameOrb(
    color: Color,
    alpha: Float,
    size: Dp,
    x: Dp,
    y: Dp,
    scale: Float,
) {
    Box(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .offset(x = x, y = y)
            .size(size)
            .graphicsLayer {
                scaleX = scale * 0.96f
                scaleY = scale * 1.08f
                this.alpha = alpha
            }
            .background(
                Brush.radialGradient(
                    colors = listOf(color, Color.Transparent),
                ),
                CircleShape,
            ),
    )
}
