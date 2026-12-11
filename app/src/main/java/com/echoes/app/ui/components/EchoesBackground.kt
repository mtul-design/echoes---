package com.echoes.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.echoes.app.ui.theme.LocalEchoesPalette

/**
 * Layered palette wash: diagonal gradient, slow conic sheen and a soft floor glow.
 */
@Composable
fun EchoesBackground(modifier: Modifier = Modifier) {
    val palette = LocalEchoesPalette.current
    val k = if (MaterialTheme.colorScheme.background.luminance() < 0.5f) 1f else 0.55f

    Box(modifier) {
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            palette.accent.copy(alpha = 0.13f * k),
                            palette.accent2.copy(alpha = 0.04f * k),
                            palette.accent3.copy(alpha = 0.11f * k),
                        ),
                    ),
                ),
        )
        Box(
            Modifier
                .fillMaxWidth(0.9f)
                .fillMaxHeight(0.5f)
                .align(Alignment.TopEnd)
                .offset(x = 100.dp, y = (-120).dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            palette.accent2.copy(alpha = 0.10f * k),
                            palette.accent3.copy(alpha = 0.06f * k),
                            Color.Transparent,
                        ),
                    ),
                    CircleShape,
                )
                .blur(90.dp),
        )
        Box(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.62f)
                .align(Alignment.BottomCenter)
                .offset(y = 90.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            palette.accent.copy(alpha = 0.20f * k),
                            palette.accent3.copy(alpha = 0.09f * k),
                            Color.Transparent,
                        ),
                    ),
                    CircleShape,
                )
                .blur(80.dp),
        )
    }
}
