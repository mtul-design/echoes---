package com.echoes.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Shimmering text placeholders: shows that transcription is running instead of a frozen screen.
 */
@Composable
fun ShimmerBricks(
    modifier: Modifier = Modifier,
    lines: List<Float> = listOf(1f, 0.86f, 0.52f),
    brickHeight: Dp = 14.dp,
    spacing: Dp = 10.dp,
) {
    val base = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)
    val highlight = MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(spacing),
    ) {
        lines.forEachIndexed { index, fraction ->
            val transition = rememberInfiniteTransition(label = "shimmer$index")
            val progress by transition.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(
                        durationMillis = 1_500,
                        delayMillis = index * 160,
                        easing = LinearEasing,
                    ),
                ),
                label = "shimmerProgress$index",
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(brickHeight)
                    .clip(RoundedCornerShape(brickHeight / 2))
                    .drawBehind {
                        drawRect(base)
                        val band = size.width * 0.7f
                        val x = -band + (size.width + band * 2f) * progress
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(Color.Transparent, highlight, Color.Transparent),
                                start = Offset(x - band / 2f, 0f),
                                end = Offset(x + band / 2f, 0f),
                            ),
                        )
                    },
            )
        }
    }
}
