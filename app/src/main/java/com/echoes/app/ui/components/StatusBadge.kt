package com.echoes.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echoes.app.R
import com.echoes.app.core.model.SessionStatus
import com.echoes.app.ui.theme.LocalEchoesColors

@Composable
fun StatusBadge(
    status: SessionStatus,
    modifier: Modifier = Modifier,
) {
    val colors = LocalEchoesColors.current
    val label = stringResource(
        when (status) {
            SessionStatus.DRAFT -> R.string.status_draft
            SessionStatus.REFINING -> R.string.status_refining
            SessionStatus.FINAL -> R.string.status_final
            SessionStatus.DRAFT_ONLY -> R.string.status_draft_only
        },
    )
    val shape = RoundedCornerShape(999.dp)
    val color = when (status) {
        SessionStatus.FINAL -> Color(0xFF101010)
        SessionStatus.REFINING -> Color(0xFF2A1A00)
        SessionStatus.DRAFT -> colors.muted
        SessionStatus.DRAFT_ONLY -> colors.muted
    }
    val background = when (status) {
        SessionStatus.FINAL -> colors.yellow
        SessionStatus.REFINING -> colors.warn
        SessionStatus.DRAFT -> colors.glass2
        SessionStatus.DRAFT_ONLY -> colors.glass2
    }
    val border = if (status == SessionStatus.FINAL || status == SessionStatus.REFINING) {
        Modifier
    } else {
        Modifier.border(1.dp, colors.line, shape)
    }

    Text(
        text = label,
        modifier = modifier
            .clip(shape)
            .background(background)
            .then(border)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        color = color,
        fontSize = 10.5.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.3.sp,
    )
}
