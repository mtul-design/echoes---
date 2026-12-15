package com.echoes.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echoes.app.ui.theme.LocalEchoesColors

@Composable
fun <T> SegmentedControl(
    options: List<Pair<T, String>>,
    selected: T,
    onSelected: (T) -> Unit,
    modifier: Modifier = Modifier,
    onAura: Boolean = false,
) {
    val shape = CircleShape
    val colors = LocalEchoesColors.current
    Row(
        modifier = modifier
            .clip(shape)
            .background(if (onAura) Color(0x1FFFFFFF) else if (colors.dark) colors.glass2 else colors.line2)
            .border(1.dp, if (onAura) Color(0x29FFFFFF) else colors.line, shape)
            .padding(4.dp)
            .selectableGroup(),
    ) {
        options.forEach { (value, label) ->
            val selectedOption = value == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
                    .clip(shape)
                    .then(
                        if (selectedOption) {
                            Modifier.background(
                                Brush.verticalGradient(
                                    if (onAura) {
                                        listOf(Color(0xFFFFFEF8), Color(0xFFEEE8D9))
                                    } else {
                                        listOf(colors.selTop, colors.selBottom)
                                    },
                                ),
                            )
                        } else {
                            Modifier
                        },
                    )
                    .selectable(
                        selected = selectedOption,
                        role = Role.RadioButton,
                        onClick = { onSelected(value) },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.sp,
                    ),
                    color = when {
                        selectedOption && onAura -> Color(0xFF141310)
                        selectedOption -> colors.selInk
                        onAura -> Color(0xB8FFFFFF)
                        else -> colors.muted
                    },
                )
            }
        }
    }
}
