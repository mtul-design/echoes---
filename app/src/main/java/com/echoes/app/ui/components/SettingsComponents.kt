package com.echoes.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echoes.app.ui.theme.LocalEchoesColors
import kotlin.math.max

/** Glass settings card with 26dp corners, matching the Aura prototype. */
@Composable
fun SettingsCard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(15.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalEchoesColors.current
    val shape = RoundedCornerShape(26.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.glass)
            .border(1.dp, colors.line, shape)
            .padding(contentPadding),
        content = content,
    )
}

/** Console-gradient settings card (model summary, preview, storage). */
@Composable
fun AuraSettingsCard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(15.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalEchoesColors.current
    val shape = RoundedCornerShape(26.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .drawBehind {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = colors.consoleStops,
                        center = Offset(size.width * 0.5f, size.height * 0.46f),
                        radius = max(size.width, size.height) * 0.95f,
                    ),
                )
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to Color(0x2E050818),
                        0.40f to Color(0x00050818),
                        0.72f to Color(0x00050818),
                        1f to Color(0x42050818),
                    ),
                )
            }
            .border(1.dp, Color(0x29FFFFFF), shape)
            .padding(contentPadding),
        content = content,
    )
}

@Composable
fun SettingsCardHeader(
    title: String,
    subtitle: String,
    onAura: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = LocalEchoesColors.current
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        maxItemsInEachRow = if (LocalDensity.current.fontScale > 1.6f) 1 else 2,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = if (onAura) Color.White else colors.text,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.1).sp,
            )
            Text(
                text = subtitle,
                color = if (onAura) Color(0xA3FFFFFF) else colors.muted,
                fontSize = 10.sp,
                lineHeight = 15.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        trailing?.invoke()
    }
}

@Composable
fun SettingsBadge(
    text: String,
    onAura: Boolean = false,
) {
    val colors = LocalEchoesColors.current
    val shape = CircleShape
    Text(
        text = text,
        color = if (onAura) Color(0xD1FFFFFF) else colors.muted,
        fontSize = 9.5.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.3.sp,
        modifier = Modifier
            .clip(shape)
            .background(if (onAura) Color(0x1AFFFFFF) else colors.glass2)
            .border(1.dp, if (onAura) Color(0x33FFFFFF) else colors.line, shape)
            .padding(horizontal = 9.dp, vertical = 4.dp),
    )
}

@Composable
fun SettingsStatus(
    text: String,
    active: Boolean = false,
    onAura: Boolean = false,
) {
    val colors = LocalEchoesColors.current
    val dotColor = when {
        active -> colors.yellow
        onAura -> Color(0xD9FFFFFF)
        else -> colors.muted.copy(alpha = 0.55f)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = text,
            color = if (onAura) Color(0xB8FFFFFF) else colors.muted,
            fontSize = 10.sp,
            lineHeight = 15.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
fun SettingsMeta(text: String, onAura: Boolean = false) {
    val colors = LocalEchoesColors.current
    Text(
        text = text,
        color = if (onAura) Color(0x9EFFFFFF) else colors.muted,
        fontSize = 10.5.sp,
        lineHeight = 16.sp,
    )
}

@Composable
fun SettingsProgress(
    progress: Float,
    modifier: Modifier = Modifier,
    onAura: Boolean = true,
) {
    val colors = LocalEchoesColors.current
    val shape = RoundedCornerShape(2.dp)
    val fraction by animateFloatAsState(
        progress.coerceIn(0f, 1f), tween(180), label = "downloadProgress",
    )
    val track = if (onAura) Color(0x24FFFFFF) else colors.line
    val fill = if (onAura) Color(0xD9FFFFFF) else colors.accent
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(4.dp)
            .progressSemantics(progress.coerceIn(0f, 1f))
            .clip(shape)
            .background(track),
    ) {
        Box(
            Modifier
                .fillMaxWidth(fraction)
                .height(4.dp)
                .clip(shape)
                .background(fill),
        )
    }
}

@Composable
fun SettingsPillRow(
    icon: ImageVector? = null,
    title: String,
    onClick: (() -> Unit)? = null,
    danger: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
    showChevron: Boolean = onClick != null,
    checked: Boolean? = null,
    onCheckedChange: ((Boolean) -> Unit)? = null,
) {
    val colors = LocalEchoesColors.current
    val shape = CircleShape
    val contentColor = if (danger) colors.danger else colors.text
    val base = Modifier
        .fillMaxWidth()
        .heightIn(min = 48.dp)
        .clip(shape)
        .background(colors.glass2)
        .border(1.dp, colors.line, shape)
        .then(
            if (checked != null && onCheckedChange != null) {
                Modifier.toggleable(checked, role = Role.Switch, onValueChange = onCheckedChange)
            } else if (onClick != null) {
                Modifier.clickable(role = Role.Button, onClick = onClick)
            } else {
                Modifier
            },
        )
        .padding(horizontal = 16.dp, vertical = 5.dp)
    Row(
        modifier = base,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (danger) colors.danger else colors.muted,
                modifier = Modifier.size(17.dp),
            )
            Spacer(Modifier.width(10.dp))
        }
        Text(
            text = title,
            color = contentColor,
            fontSize = 12.5.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
        if (checked != null) {
            Spacer(Modifier.width(8.dp))
            EchoSwitch(checked = checked, onCheckedChange = null)
        }
        if (showChevron) {
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = colors.dim,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
fun SettingsFooter(text: String) {
    val colors = LocalEchoesColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 8.dp),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(4.dp)
                .clip(CircleShape)
                .background(colors.yellowInk),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = text.uppercase(),
            color = colors.dim,
            fontSize = 9.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.2.sp,
        )
    }
}

@Composable
fun SettingsFooterNote(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = LocalEchoesColors.current.dim,
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
    )
}
