package com.echoes.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.echoes.app.ui.theme.AuraKind
import com.echoes.app.ui.theme.LocalEchoesColors
import com.echoes.app.ui.theme.auraStyle
import kotlin.math.max

/** Aura gradient tile used for history and last-recording cards. */
@Composable
fun AuraSurface(
    kind: AuraKind,
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(22.dp),
    contentPadding: PaddingValues = PaddingValues(horizontal = 13.dp, vertical = 12.dp),
    onClick: (() -> Unit)? = null,
    forceDark: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = LocalEchoesColors.current
    val dark = colors.dark || forceDark
    val style = auraStyle(kind, dark)
    val clickable = if (onClick != null) {
        Modifier.clickable(role = Role.Button, onClick = onClick)
    } else {
        Modifier
    }
    val borderColor = if (dark) Color(0x29FFFFFF) else Color(0xBFFFFFFF)

    Box(
        modifier = modifier
            .clip(shape)
            .drawBehind {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = style.stops,
                        center = Offset(size.width / 2f, size.height / 2f),
                        radius = max(size.width, size.height) * 0.78f,
                    ),
                )
                if (dark) {
                    drawRect(
                        brush = Brush.linearGradient(
                            0f to Color(0x80000000),
                            0.54f to Color(0x14000000),
                            1f to Color(0x4D000000),
                            start = Offset(0f, 0f),
                            end = Offset(size.width, size.height * 0.3f),
                        ),
                    )
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0x2EFFFFFF), Color.Transparent),
                            center = Offset(size.width / 2f, 0f),
                            radius = size.width * 1.2f,
                        ),
                    )
                }
            }
            .border(1.dp, borderColor, shape)
            .then(clickable)
            .padding(contentPadding),
        content = content,
    )
}
