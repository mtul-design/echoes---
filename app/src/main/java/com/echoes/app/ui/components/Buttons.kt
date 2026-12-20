package com.echoes.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.echoes.app.ui.theme.LocalEchoesColors

@Composable
fun EchoPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    loading: Boolean = false,
    stage: Boolean = false,
) {
    val shape = CircleShape
    val colors = LocalEchoesColors.current
    val top = if (stage) Color(0xFFFFFEF8) else colors.ctaTop
    val bottom = if (stage) Color(0xFFEEE8D9) else colors.ctaBottom
    val ink = if (stage) Color(0xFF141310) else colors.ctaInk
    val active = enabled && !loading
    val source = remember { MutableInteractionSource() }
    Button(
        interactionSource = source,
        onClick = onClick,
        modifier = modifier
            .pressFeedback(source)
            .heightIn(min = 54.dp)
            .graphicsLayer { alpha = if (active) 1f else 0.55f }
            .clip(shape)
            .background(Brush.verticalGradient(listOf(top, bottom))),
        enabled = active,
        shape = shape,
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.Transparent,
            contentColor = ink,
            disabledContainerColor = Color.Transparent,
            disabledContentColor = ink.copy(alpha = 0.7f),
        ),
        contentPadding = PaddingValues(horizontal = if (stage) 12.dp else 18.dp, vertical = 7.dp),
    ) {
        if (loading) {
            CircularProgressIndicator(
                color = ink,
                strokeWidth = 2.dp,
                modifier = Modifier.size(18.dp).semantics { contentDescription = text },
            )
        } else {
            if (leadingIcon != null) {
                Icon(leadingIcon, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(7.dp))
            }
            Text(
                text = text,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
            )
        }
    }
}

@Composable
fun EchoGhostButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    stage: Boolean = false,
) {
    val shape = CircleShape
    val colors = LocalEchoesColors.current
    val ink = if (stage) Color.White else colors.text
    val borderColor = if (stage) Color(0x3DFFFFFF) else colors.line
    val bg = if (stage) Color(0x1FFFFFFF) else colors.glass
    val source = remember { MutableInteractionSource() }
    Button(
        interactionSource = source,
        onClick = onClick,
        modifier = modifier
            .pressFeedback(source)
            .heightIn(min = 54.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.55f }
            .clip(shape)
            .background(bg),
        enabled = enabled,
        shape = shape,
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.Transparent,
            contentColor = ink,
            disabledContainerColor = Color.Transparent,
            disabledContentColor = ink.copy(alpha = 0.5f),
        ),
        border = BorderStroke(1.dp, borderColor),
        contentPadding = PaddingValues(horizontal = if (stage) 12.dp else 18.dp, vertical = 7.dp),
    ) {
        if (leadingIcon != null) {
            Icon(leadingIcon, contentDescription = null, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(7.dp))
        }
        Text(
            text = text,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
        )
    }
}

@Composable
fun GlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    stage: Boolean = false,
) {
    val shape = CircleShape
    val colors = LocalEchoesColors.current
    val bg = when {
        stage -> Color(0x1FFFFFFF)
        colors.dark -> colors.glass
        else -> Color(0x0A141310)
    }
    val borderColor = when {
        stage -> Color(0x3DFFFFFF)
        colors.dark -> Color(0x21FFFFFF)
        else -> colors.line
    }
    val tint = if (stage) Color.White else colors.text
    val source = remember { MutableInteractionSource() }
    IconButton(
        interactionSource = source,
        onClick = onClick,
        modifier = modifier
            .pressFeedback(source)
            .size(48.dp)
            .clip(shape)
            .background(bg)
            .border(1.dp, borderColor, shape),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(20.dp),
            tint = tint,
        )
    }
}

@Composable
fun EchoChip(
    text: String,
    modifier: Modifier = Modifier,
    dot: Boolean = false,
) {
    val shape = RoundedCornerShape(999.dp)
    val colors = LocalEchoesColors.current
    Row(
        modifier = modifier
            .heightIn(min = 28.dp)
            .clip(shape)
            .background(colors.glass2)
            .border(1.dp, colors.line, shape)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        if (dot) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(colors.yellowInk),
            )
        }
        Text(
            text = text,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.labelSmall,
            color = colors.muted,
        )
    }
}
