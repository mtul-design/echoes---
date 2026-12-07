package com.echoes.app.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echoes.app.R
import com.echoes.app.core.model.SessionStatus

@Composable
fun StatusBadge(
    status: SessionStatus,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(
        when (status) {
            SessionStatus.DRAFT -> R.string.status_draft
            SessionStatus.REFINING -> R.string.status_refining
            SessionStatus.FINAL -> R.string.status_final
            SessionStatus.DRAFT_ONLY -> R.string.status_draft_only
        },
    )
    val color = when (status) {
        SessionStatus.FINAL -> MaterialTheme.colorScheme.primary
        SessionStatus.REFINING -> Color(0xFFE8B04A)
        SessionStatus.DRAFT -> MaterialTheme.colorScheme.onSurfaceVariant
        SessionStatus.DRAFT_ONLY -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val background = when (status) {
        SessionStatus.FINAL -> MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
        SessionStatus.REFINING -> Color(0xFFE8B04A).copy(alpha = 0.1f)
        SessionStatus.DRAFT -> MaterialTheme.colorScheme.surface.copy(alpha = 0.2f)
        SessionStatus.DRAFT_ONLY -> MaterialTheme.colorScheme.surface.copy(alpha = 0.2f)
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(5.dp),
        color = background,
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
            color = color,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.5.sp,
        )
    }
}
