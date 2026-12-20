package com.echoes.app.feature.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import com.echoes.app.ui.components.AuraSurface
import com.echoes.app.ui.components.DotMatrixText
import com.echoes.app.ui.components.GlassIconButton
import com.echoes.app.ui.components.GlassSurface
import com.echoes.app.ui.components.MicButton
import com.echoes.app.ui.components.reveal
import com.echoes.app.ui.formatDuration
import com.echoes.app.ui.formatShortDay
import com.echoes.app.ui.formatTime
import com.echoes.app.ui.theme.LocalEchoesColors
import com.echoes.app.ui.theme.auraForDuration
import com.echoes.app.ui.theme.auraStyle
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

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
        factory = HomeViewModel.factory(sessionRepository, settingsRepository, recordingController.sessionId),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val recordingState by recordingController.state.collectAsStateWithLifecycle()
    val recordingElapsed by recordingController.elapsedMs.collectAsStateWithLifecycle()
    val recordingPreparing by recordingController.preparing.collectAsStateWithLifecycle()
    val updateState by updateChecker.state.collectAsStateWithLifecycle()
    val installState by updateInstaller.state.collectAsStateWithLifecycle()
    val colors = LocalEchoesColors.current
    val showRecordingBanner = recordingPreparing ||
        recordingState is RecordingState.Recording ||
        recordingState is RecordingState.Paused

    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
        val wide = maxWidth >= 600.dp && maxHeight < 520.dp
        val compact = maxHeight < 670.dp || LocalDensity.current.fontScale > 1.55f
        val scale = LocalDensity.current.fontScale
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.8).sp,
                        fontSize = if (scale > 1.6f) 19.sp else 24.sp,
                        lineHeight = 24.sp,
                    ),
                    color = colors.text,
                )
                GlassIconButton(
                    icon = Icons.Rounded.History,
                    contentDescription = stringResource(R.string.history),
                    onClick = onHistory,
                )
                Spacer(Modifier.width(8.dp))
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
                    contentPadding = PaddingValues(horizontal = 13.dp, vertical = 9.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(colors.yellow),
                        )
                        Spacer(Modifier.width(9.dp))
                        Text(
                            modifier = Modifier.weight(1f),
                            text = if (recordingPreparing) {
                                stringResource(R.string.preparing_recording)
                            } else {
                                "${stringResource(R.string.recording_banner)} · ${formatDuration(recordingElapsed)}"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.text,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.return_to_recording),
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.accent,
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
                    onClick = if (downloading == null) ({ updateInstaller.install(update.info) }) else null,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 13.dp, vertical = 9.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.SystemUpdate,
                            contentDescription = null,
                            tint = if (failureForThis != null) colors.danger else colors.accent,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = title,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.text,
                        )
                        if (action.isNotEmpty()) {
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = action,
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.accent,
                            )
                        }
                    }
                }
            }

            val last = state.lastSession
            val split = wide && last != null
            val reserve = if (last == null || split) 0.dp else 150.dp * scale
            val consoleHeight = (this@BoxWithConstraints.maxHeight - 80.dp - reserve).coerceIn(260.dp, 460.dp)
            Spacer(Modifier.weight(1f))
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                maxItemsInEachRow = if (split) 2 else 1,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                AuraConsole(
                    onStartRecording = if (showRecordingBanner) onReturnToRecording else onStartRecording,
                    compact = compact,
                    active = showRecordingBanner,
                    modifier = Modifier.weight(1f).heightIn(min = consoleHeight),
                )
                if (last != null) {
                    LastSessionCard(
                        session = last,
                        onClick = { onOpenSession(last.id) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun AuraConsole(
    compact: Boolean,
    active: Boolean,
    onStartRecording: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalEchoesColors.current
    val shape = RoundedCornerShape(36.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .drawBehind {
                val w = size.width
                val h = size.height
                drawRect(
                    brush = Brush.radialGradient(
                        colors = colors.consoleStops,
                        center = Offset(w * 0.5f, h * 0.46f),
                        radius = max(w, h) * 0.82f,
                    ),
                )
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to Color(0x2E050818),
                        0.40f to Color(0x00050818),
                        0.70f to Color(0x00050818),
                        1f to Color(0x47050818),
                    ),
                )
                // decorative dot circle, top-right
                val decoR = 100.dp.toPx()
                val decoCx = w - 46.dp.toPx()
                val decoCy = 46.dp.toPx()
                val step = 9.dp.toPx()
                val dotR = 0.8.dp.toPx()
                var dy = -decoR
                while (dy <= decoR) {
                    var dx = -decoR
                    while (dx <= decoR) {
                        val dist = kotlin.math.sqrt(dx * dx + dy * dy)
                        if (dist <= decoR) {
                            val alpha = 0.5f * (1f - (dist / (decoR * 0.78f))).coerceIn(0f, 1f)
                            if (alpha > 0.01f) {
                                drawCircle(
                                    color = Color.White.copy(alpha = alpha),
                                    radius = dotR,
                                    center = Offset(decoCx + dx, decoCy + dy),
                                )
                            }
                        }
                        dx += step
                    }
                    dy += step
                }
                // glass dome rising from the bottom edge
                val domeR = 165.dp.toPx()
                val domeCenter = Offset(w / 2f, h - 15.dp.toPx())
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0x80FFFFFF),
                            Color(0x38FFFFFF),
                            Color(0x12FFFFFF),
                            Color.Transparent,
                        ),
                        center = Offset(domeCenter.x, domeCenter.y - domeR * 0.24f),
                        radius = domeR,
                    ),
                    radius = domeR,
                    center = domeCenter,
                )
                drawCircle(
                    color = Color(0x4DFFFFFF),
                    radius = domeR,
                    center = domeCenter,
                    style = Stroke(1.dp.toPx()),
                )
                drawCircle(
                    color = Color(0x29FFFFFF),
                    radius = domeR - 28.dp.toPx(),
                    center = domeCenter,
                    style = Stroke(1.dp.toPx()),
                )
                drawCircle(
                    color = Color(0x1AFFFFFF),
                    radius = domeR - 60.dp.toPx(),
                    center = domeCenter,
                    style = Stroke(1.dp.toPx()),
                )
            }
            .border(1.dp, Color(0x2BFFFFFF), shape),
    ) {
        Column(
            modifier = Modifier
                .padding(start = 22.dp, end = 22.dp, top = if (compact) 12.dp else 18.dp),
        ) {
            Text(
                text = stringResource(R.string.home_console_label),
                color = Color.White,
                fontSize = 13.5.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.2).sp,
            )
            Text(
                text = stringResource(R.string.home_console_sub),
                color = Color(0xB8FFFFFF),
                fontSize = 11.sp,
                lineHeight = 15.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(top = 2.dp),
            )
        }

        val gap = if (compact) 8.dp else 14.dp
        Spacer(Modifier.height(gap))
        DotMatrixText(
            text = "00:00",
            height = if (compact) 38.dp else 56.dp,
            color = Color.White,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(horizontal = 16.dp),
        )
        ConsoleArc(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .padding(top = 2.dp)
                .widthIn(max = 280.dp)
                .fillMaxWidth(0.92f)
                .height(if (compact) 24.dp else 46.dp),
        )
        Spacer(Modifier.weight(1f))
        MicButton(
            modifier = Modifier.align(Alignment.CenterHorizontally),
            onClick = onStartRecording,
            contentDescription = stringResource(if (active) R.string.record_return_hint else R.string.mic_start),
            size = if (compact) 114.dp else 150.dp,
        )
        Row(
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(horizontal = 14.dp, vertical = gap),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                Modifier
                    .size(3.dp)
                    .clip(CircleShape)
                    .background(Color.White),
            )
            Text(
                text = stringResource(if (active) R.string.record_return_hint else R.string.home_console_hint).uppercase(),
                color = Color(0xD9FFFFFF),
                fontSize = 9.sp,
                lineHeight = 14.sp,
                textAlign = TextAlign.Center,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.6.sp,
            )
        }
    }
}

@Composable
private fun ConsoleArc(modifier: Modifier = Modifier) {
    val colors = LocalEchoesColors.current
    Canvas(modifier) {
        val scale = min(size.width / 260f, size.height / 50f)
        val ox = (size.width - 260f * scale) / 2f
        val oy = (size.height - 50f * scale) / 2f
        val cx = 130f
        val cy = 152f
        val arcR = 139f
        for (i in 0..40) {
            val angle = Math.toRadians((-40 + i * 2).toDouble())
            val major = i % 5 == 0
            val r1 = if (major) 126f else 132f
            val x1 = cx + (sin(angle) * r1).toFloat()
            val y1 = cy - (kotlin.math.cos(angle) * r1).toFloat()
            val x2 = cx + (sin(angle) * arcR).toFloat()
            val y2 = cy - (kotlin.math.cos(angle) * arcR).toFloat()
            drawLine(
                color = Color.White.copy(alpha = (if (major) 0.85f else 0.45f) * 0.62f),
                start = Offset(ox + x1 * scale, oy + y1 * scale),
                end = Offset(ox + x2 * scale, oy + y2 * scale),
                strokeWidth = (if (major) 1.3f else 0.9f) * scale,
            )
        }
        drawCircle(
            color = colors.yellow,
            radius = 2.4f * scale,
            center = Offset(ox + cx * scale, oy + (cy - 140f) * scale),
        )
    }
}

@Composable
private fun LastSessionCard(
    modifier: Modifier,
    session: SessionSummary,
    onClick: () -> Unit,
) {
    val kind = auraForDuration(session.durationMs)
    val style = auraStyle(kind)
    AuraSurface(
        kind = kind,
        onClick = onClick,
        shape = RoundedCornerShape(26.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 13.dp),
        modifier = modifier.reveal(session.id).heightIn(min = 112.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 86.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.last_session_label),
                        color = style.title,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.2).sp,
                    )
                    Text(
                        text = stringResource(R.string.last_session_sub),
                        color = style.sub,
                        fontSize = 9.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
                Text(
                    text = formatShortDay(session.createdAt),
                    color = style.day,
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                    maxLines = 1,
                )
            }
            Text(
                text = session.title,
                color = style.title,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.2).sp,
                lineHeight = 18.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                DotMatrixText(
                    text = formatDuration(session.durationMs),
                    height = 24.dp,
                    color = style.ink,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = formatTime(session.createdAt),
                    color = style.day,
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                )
            }
        }
    }
}
