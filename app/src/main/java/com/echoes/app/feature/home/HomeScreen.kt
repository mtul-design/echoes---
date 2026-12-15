package com.echoes.app.feature.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.echoes.app.R
import com.echoes.app.core.audio.RecordingController
import com.echoes.app.core.audio.RecordingState
import com.echoes.app.core.data.SessionRepository
import com.echoes.app.core.data.SettingsRepository
import com.echoes.app.core.model.SessionSummary
import com.echoes.app.core.update.UpdateChecker
import com.echoes.app.core.update.UpdateInstallState
import com.echoes.app.core.update.UpdateInstaller
import com.echoes.app.core.update.UpdateState
import com.echoes.app.ui.components.EchoesBackground
import com.echoes.app.ui.components.GlassIconButton
import com.echoes.app.ui.components.GlassSurface
import com.echoes.app.ui.components.MicButton
import com.echoes.app.ui.formatDate
import com.echoes.app.ui.formatDuration

@Composable
fun HomeScreen(
    sessionRepository: SessionRepository,
    settingsRepository: SettingsRepository,
    recordingController: RecordingController,
    updateChecker: UpdateChecker,
    updateInstaller: UpdateInstaller,
    onHistory: () -> Unit,
    onSettings: () -> Unit,
    onOpenSession: (String) -> Unit,
    onStartRecording: () -> Unit,
    onReturnToRecording: () -> Unit,
) {
    val viewModel: HomeViewModel = viewModel(
        factory = HomeViewModel.factory(sessionRepository, settingsRepository),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val recordingState by recordingController.state.collectAsStateWithLifecycle()
    val recordingElapsed by recordingController.elapsedMs.collectAsStateWithLifecycle()
    val recordingPreparing by recordingController.preparing.collectAsStateWithLifecycle()
    val updateState by updateChecker.state.collectAsStateWithLifecycle()
    val installState by updateInstaller.state.collectAsStateWithLifecycle()
    val showRecordingBanner = recordingPreparing ||
        recordingState is RecordingState.Recording ||
        recordingState is RecordingState.Paused

    Box(Modifier.fillMaxSize()) {
        EchoesBackground(Modifier.fillMaxSize())

        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 18.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BrandMark()
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.labelLarge,
                    letterSpacing = 3.sp,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.weight(1f))
                GlassIconButton(
                    icon = Icons.Rounded.History,
                    contentDescription = stringResource(R.string.history),
                    onClick = onHistory,
                )
                Spacer(Modifier.width(12.dp))
                GlassIconButton(
                    icon = Icons.Rounded.Tune,
                    contentDescription = stringResource(R.string.settings),
                    onClick = onSettings,
                )
            }

            if (showRecordingBanner) {
                GlassSurface(
                    onClick = onReturnToRecording,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (recordingPreparing) {
                                stringResource(R.string.preparing_recording)
                            } else {
                                "${stringResource(R.string.recording_banner)} · ${formatDuration(recordingElapsed)}"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = stringResource(R.string.return_to_recording),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            (updateState as? UpdateState.Available)?.let { update ->
                val downloading = (installState as? UpdateInstallState.Downloading)
                    ?.takeIf { it.version == update.info.version }
                val failed = installState as? UpdateInstallState.Failed
                val failureForThis = failed?.takeIf { it.version == update.info.version }
                val title = when {
                    downloading != null -> stringResource(
                        R.string.update_downloading,
                        downloading.percent,
                    )
                    failureForThis != null -> stringResource(R.string.update_download_failed)
                    else -> stringResource(R.string.update_banner, update.info.version)
                }
                val action = when {
                    downloading != null -> ""
                    failureForThis != null -> stringResource(R.string.update_retry)
                    else -> stringResource(R.string.update_open)
                }
                GlassSurface(
                    onClick = {
                        if (downloading == null) updateInstaller.install(update.info)
                    },
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.SystemUpdate,
                            contentDescription = null,
                            tint = if (failureForThis != null) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        if (action.isNotEmpty()) {
                            Spacer(Modifier.weight(1f))
                            Text(
                                text = action,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                MicButton(
                    onClick = onStartRecording,
                    contentDescription = stringResource(R.string.mic_start),
                )
            }

            state.lastSession?.let { session ->
                LastSessionRow(
                    session = session,
                    onClick = { onOpenSession(session.id) },
                )
            }
        }
    }
}

@Composable
private fun BrandMark() {
    val accent = MaterialTheme.colorScheme.primary
    Canvas(Modifier.size(18.dp)) {
        val heights = listOf(0.38f, 0.62f, 0.9f, 0.62f, 0.38f)
        val gap = size.width / 5f
        heights.forEachIndexed { index, fraction ->
            val x = gap * index + gap / 2f
            val half = size.height * fraction / 2f
            drawLine(
                color = accent,
                start = Offset(x, size.height / 2f - half),
                end = Offset(x, size.height / 2f + half),
                strokeWidth = 1.6.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
    }
}

@Composable
private fun LastSessionRow(
    session: SessionSummary,
    onClick: () -> Unit,
) {
    GlassSurface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.11f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(17.dp),
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = session.title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${formatDate(session.createdAt)} · ${formatDuration(session.durationMs)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
