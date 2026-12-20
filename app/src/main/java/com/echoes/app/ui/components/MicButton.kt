package com.echoes.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.echoes.app.ui.theme.LocalEchoesColors
import kotlin.math.PI
import kotlin.math.sin

/** Cream Aura mic button with ripple rings, used inside the home console. */
@Composable
fun MicButton(
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
    size: Dp = 150.dp,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.94f else 1f, tween(160), label = "micScale")
    val colors = LocalEchoesColors.current

    val transition = if (motionEnabled()) rememberInfiniteTransition(label = "micRings") else null
    val phase = transition?.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(4_400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "ringPhase",
    )
    val floatPhase = transition?.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(5_500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "micFloat",
    )

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val baseRadius = 52.dp.toPx()
            val maxR = this.size.minDimension * 0.5f
            repeat(3) { index ->
                val progress = ((phase?.value ?: 0f) + index / 3f) % 1f
                val radius = baseRadius + progress * (maxR - baseRadius)
                drawCircle(
                    color = Color.White.copy(alpha = (1f - progress) * 0.24f),
                    radius = radius,
                    style = Stroke(width = 1.dp.toPx(), cap = StrokeCap.Round),
                )
            }
        }

        Box(
            modifier = Modifier
                    .size(104.dp)
                .graphicsLayer {
                    translationY = sin(floatPhase?.value ?: 0f) * 3.dp.toPx()
                scaleX = scale
                    scaleY = scale
                }
                .shadow(24.dp, CircleShape)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(Color(0xFFFFFDF4), Color(0xFFEAE7DC), Color(0xFFC9C6BA)),
                    ),
                )
                .border(1.dp, Color(0x8CFFFFFF), CircleShape)
                .clickable(
                    interactionSource = interaction,
                    indication = LocalIndication.current,
                    role = Role.Button,
                    onClick = onClick,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Mic,
                contentDescription = contentDescription,
                tint = Color(0xFF141310),
                modifier = Modifier.size(40.dp),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = (-12).dp, y = 10.dp)
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(colors.yellow),
            )
        }
    }
}
