package com.echoes.app.feature.trash

import android.widget.Toast
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.echoes.app.R
import com.echoes.app.core.data.SessionRepository
import com.echoes.app.core.model.SessionSummary
import com.echoes.app.ui.components.EchoDialog
import com.echoes.app.ui.components.EmptyState
import com.echoes.app.ui.components.GlassIconButton
import com.echoes.app.ui.components.GlassSurface
import com.echoes.app.ui.formatDate
import com.echoes.app.ui.formatDuration
import com.echoes.app.ui.pluralDays
import com.echoes.app.ui.pluralRecords
import kotlinx.coroutines.launch

@Composable
fun TrashScreen(
    sessionRepository: SessionRepository,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val trash by sessionRepository.observeTrash()
        .collectAsStateWithLifecycle(initialValue = emptyList<SessionSummary>())
    var purgeTarget by remember { mutableStateOf<SessionSummary?>(null) }
    val restoredText = stringResource(R.string.restore_done)
    val purgedText = stringResource(R.string.deleted_forever)

    Box(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 18.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassIconButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.back),
                    onClick = onBack,
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.trash_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = stringResource(R.string.trash_subtitle),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (trash.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth().verticalScroll(rememberScrollState()),
                    contentAlignment = Alignment.Center,
                ) {
                    EmptyState(
                        icon = Icons.Rounded.DeleteOutline,
                        title = stringResource(R.string.trash_empty_title),
                        subtitle = stringResource(R.string.trash_empty_subtitle),
                    )
                }
            } else {
                Text(
                    text = "${trash.size} ${pluralRecords(trash.size)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 14.dp, bottom = 6.dp),
                )
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 30.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(trash, key = { it.id }) { session ->
                        TrashRow(
                            modifier = Modifier.animateItem(
                                fadeInSpec = tween(160),
                                placementSpec = tween(220),
                                fadeOutSpec = tween(120),
                            ),
                            session = session,
                            onRestore = {
                                scope.launch {
                                    sessionRepository.restore(session.id)
                                    Toast.makeText(context, restoredText, Toast.LENGTH_SHORT).show()
                                }
                            },
                            onPurge = { purgeTarget = session },
                        )
                    }
                }
            }
        }
    }

    purgeTarget?.let { session ->
        EchoDialog(
            onDismissRequest = { purgeTarget = null },
            title = { Text(stringResource(R.string.delete_forever_title)) },
            text = { Text(stringResource(R.string.delete_forever_text)) },
            confirmButton = {
                DialogButton(
                    onClick = {
                        purgeTarget = null
                        scope.launch {
                            sessionRepository.purge(session.id)
                            Toast.makeText(context, purgedText, Toast.LENGTH_SHORT).show()
                        }
                    },
                ) {
                    Text(
                        text = stringResource(R.string.delete_forever),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                DialogButton(onClick = { purgeTarget = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun TrashRow(
    modifier: Modifier,
    session: SessionSummary,
    onRestore: () -> Unit,
    onPurge: () -> Unit,
) {
    GlassSurface(
        shape = RoundedCornerShape(16.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Text(
            text = session.title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        val daysLeft = session.deletedAt?.let { deletedAt ->
            val remaining = deletedAt + SessionRepository.TRASH_TTL_MS - System.currentTimeMillis()
            maxOf(1L, (remaining + 86_400_000L - 1L) / 86_400_000L).toInt()
        }
        Text(
            text = buildString {
                append(formatDate(session.createdAt))
                append(" · ")
                append(formatDuration(session.durationMs))
                if (daysLeft != null) {
                    append(" · ")
                    append(
                        stringResource(
                            R.string.trash_deletes_in,
                            daysLeft,
                            pluralDays(daysLeft),
                        ),
                    )
                }
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp),
        )
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            TextButton(onClick = onRestore) {
                Icon(
                    imageVector = Icons.Rounded.Restore,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(Modifier.width(5.dp))
                Text(stringResource(R.string.restore))
            }
            TextButton(onClick = onPurge) {
                Icon(
                    imageVector = Icons.Rounded.DeleteForever,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = stringResource(R.string.delete_forever),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}
