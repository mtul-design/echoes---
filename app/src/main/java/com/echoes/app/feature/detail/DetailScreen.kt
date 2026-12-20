package com.echoes.app.feature.detail

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import com.echoes.app.R
import com.echoes.app.core.ai.AiAction
import com.echoes.app.core.ai.AiClient
import com.echoes.app.core.ai.AiSettingsRepository
import com.echoes.app.core.audio.RecordingController
import com.echoes.app.core.audio.RecordingState
import com.echoes.app.core.data.SessionRepository
import com.echoes.app.core.data.SettingsRepository
import com.echoes.app.core.model.InsightContent
import com.echoes.app.core.model.InsightKind
import com.echoes.app.core.model.SessionStatus
import com.echoes.app.core.model.Settings
import com.echoes.app.core.transcription.SessionRetranscriber
import com.echoes.app.ui.components.AuraSurface
import com.echoes.app.ui.components.EchoDialog
import com.echoes.app.ui.components.GlassIconButton
import com.echoes.app.ui.components.GlassSurface
import com.echoes.app.ui.components.RecordingChip
import com.echoes.app.ui.components.StatusBadge
import com.echoes.app.ui.components.auraClick
import com.echoes.app.ui.components.reveal
import com.echoes.app.ui.formatDate
import com.echoes.app.ui.formatDuration
import com.echoes.app.ui.pluralWords
import com.echoes.app.ui.theme.AuraKind
import com.echoes.app.ui.theme.LocalEchoesColors
import com.echoes.app.ui.wordCount
import java.io.File
import kotlin.math.max
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScreen(
    sessionRepository: SessionRepository,
    settingsRepository: SettingsRepository,
    aiClient: AiClient,
    aiSettingsRepository: AiSettingsRepository,
    retranscriber: SessionRetranscriber,
    recordingController: RecordingController,
    sessionId: String,
    onBack: () -> Unit,
    onContinue: () -> Unit,
    onReturnToRecording: () -> Unit,
) {
    val viewModel: DetailViewModel = viewModel(
        factory = DetailViewModel.factory(sessionRepository, sessionId, retranscriber),
    )
    val session by viewModel.session.collectAsStateWithLifecycle()
    val settings by settingsRepository.settings.collectAsStateWithLifecycle(initialValue = Settings())
    val retranscribing by viewModel.retranscribing.collectAsStateWithLifecycle()
    val retranscribeProgress by viewModel.retranscribeProgress.collectAsStateWithLifecycle()
    val recordingState by recordingController.state.collectAsStateWithLifecycle()
    val recordingPreparing by recordingController.preparing.collectAsStateWithLifecycle()
    val recordingElapsed by recordingController.elapsedMs.collectAsStateWithLifecycle()
    val colors = LocalEchoesColors.current
    val context = LocalContext.current
    val copied = stringResource(R.string.copied)
    val retranscribeDone = stringResource(R.string.retranscribe_done)
    val recordingActive = recordingPreparing ||
        recordingState is RecordingState.Recording ||
        recordingState is RecordingState.Paused

    var renameOpen by remember { mutableStateOf(false) }
    var renameText by remember { mutableStateOf("") }
    var deleteOpen by remember { mutableStateOf(false) }
    var deleteAudioOpen by remember { mutableStateOf(false) }
    var exportOpen by remember { mutableStateOf(false) }
    var aiHandoff by remember { mutableStateOf<AiAction?>(null) }
    var aiResult by remember { mutableStateOf<AiAction?>(null) }
    var savedResultText by remember { mutableStateOf<String?>(null) }

    Box(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 16.dp),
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
                Text(
                    text = stringResource(R.string.detail_title),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                if (recordingActive) {
                    RecordingChip(
                        elapsedMs = recordingElapsed,
                        onClick = onReturnToRecording,
                    )
                    Spacer(Modifier.width(8.dp))
                }
                GlassIconButton(
                    icon = Icons.Rounded.DeleteOutline,
                    contentDescription = stringResource(R.string.delete),
                    onClick = { deleteOpen = true },
                )
            }

            if (session == null) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            } else {
                val current = session!!
                val scale = LocalDensity.current.fontScale
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Row(
                        modifier = Modifier.padding(top = 8.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(
                            text = current.title,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = {
                                renameText = current.title
                                renameOpen = true
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = stringResource(R.string.rename),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                    }

                    val words = wordCount(current.text)
                    Text(
                        text = buildString {
                            append(formatDate(current.createdAt))
                            append(" · ")
                            append(formatDuration(current.durationMs))
                            append(" · ")
                            append(words)
                            append(" ")
                            append(pluralWords(words))
                            if (current.audioPath != null) {
                                append(" · ")
                                append(context.getString(R.string.detail_audio))
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )

                    FlowRow(
                        modifier = Modifier.padding(top = 10.dp),
                        itemVerticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StatusBadge(status = current.status)
                        Text(
                            text = current.engine,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    if (current.status == SessionStatus.FINAL ||
                        current.status == SessionStatus.DRAFT_ONLY
                    ) {
                        TextButton(
                            onClick = onContinue,
                            modifier = Modifier.padding(top = 2.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Mic,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(17.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.continue_recording))
                        }
                    }

                    val takes = current.takes
                    val audioExists = current.audioPath?.let { path -> File(path).exists() } == true ||
                        takes.any { it.audioPath?.let { path -> File(path).exists() } == true }
                    if (takes.size > 1) {
                        takes.forEachIndexed { position, take ->
                            Text(
                                text = buildString {
                                    append(context.getString(R.string.take_label, position + 1))
                                    if (take.durationMs > 0) {
                                        append(" · ")
                                        append(formatDuration(take.durationMs))
                                    }
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 14.dp),
                            )
                            val takeAudio = take.audioPath
                            if (takeAudio != null && File(takeAudio).exists()) {
                                AudioPlayer(
                                    path = takeAudio,
                                    modifier = Modifier.padding(top = 6.dp),
                                )
                            }
                            Text(
                                text = take.text.ifBlank { context.getString(R.string.detail_no_text) },
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.padding(top = 6.dp),
                            )
                        }
                    } else {
                        val audioPath = current.audioPath
                        if (audioPath != null && File(audioPath).exists()) {
                            AudioPlayer(
                                path = audioPath,
                                modifier = Modifier.padding(top = 14.dp),
                            )
                        }
                    }

                    if (audioExists) {
                        val stacked = scale > 1.4f
                        FlowRow(
                            maxItemsInEachRow = if (stacked) 1 else 2,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp),
                            itemVerticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        ) {
                            if (takes.size <= 1) {
                                val busy = retranscribing
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(CircleShape)
                                        .background(colors.glass2)
                                        .border(1.dp, colors.line, CircleShape)
                                        .clickable(enabled = !busy, role = Role.Button) {
                                            viewModel.retranscribe(
                                                onDone = {
                                                    Toast.makeText(context, retranscribeDone, Toast.LENGTH_SHORT).show()
                                                },
                                                onError = { message ->
                                                    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                                                },
                                            )
                                        }
                                        .padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                ) {
                                    if (busy) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = colors.accent,
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = null,
                                            tint = colors.accent,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                    Spacer(Modifier.width(7.dp))
                                    Text(
                                        text = if (busy) {
                                            retranscribeProgress ?: stringResource(R.string.retranscribing)
                                        } else {
                                            stringResource(R.string.retranscribe)
                                        },
                                        style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 0.sp),
                                        textAlign = TextAlign.Center,
                                        color = colors.text,
                                    )
                                }
                            }
                            if (stacked) {
                                TextButton(
                                    onClick = { deleteAudioOpen = true },
                                    enabled = !retranscribing,
                                ) {
                                    Text(
                                        text = stringResource(R.string.delete_audio),
                                        color = if (retranscribing) colors.dim else colors.danger,
                                    )
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(colors.danger.copy(alpha = 0.07f))
                                        .border(1.dp, colors.danger.copy(alpha = 0.28f), CircleShape)
                                        .clickable(enabled = !retranscribing, role = Role.Button) { deleteAudioOpen = true },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = stringResource(R.string.delete_audio),
                                        tint = if (retranscribing) colors.dim else colors.danger,
                                        modifier = Modifier.size(19.dp),
                                    )
                                }
                            }
                        }
                    }

                    FlowRow(
                        maxItemsInEachRow = if (scale > 1.15f) 1 else 3,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ActionButton(
                            icon = Icons.Rounded.ContentCopy,
                            label = stringResource(R.string.copy),
                            modifier = Modifier.weight(1f),
                        ) {
                            copyText(context, current.text)
                            Toast.makeText(context, copied, Toast.LENGTH_SHORT).show()
                        }
                        ActionButton(
                            icon = Icons.Rounded.Share,
                            label = stringResource(R.string.share),
                            modifier = Modifier.weight(1f),
                        ) {
                            shareText(context, current.title, current.text)
                        }
                        ActionButton(
                            icon = Icons.Rounded.Download,
                            label = stringResource(R.string.export),
                            modifier = Modifier.weight(1f),
                        ) {
                            exportOpen = true
                        }
                    }

                    if (current.status == SessionStatus.DRAFT_ONLY) {
                        Text(
                            text = stringResource(R.string.ai_draft_warning),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 12.dp),
                        )
                    }

                    FlowRow(
                        maxItemsInEachRow = if (scale > 1.3f) 1 else 2,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AiButton(
                            icon = Icons.Rounded.AutoAwesome,
                            label = stringResource(R.string.ai_summary),
                            modifier = Modifier.weight(1f),
                        ) {
                            val saved = current.insights.firstOrNull { it.kind == InsightKind.SUMMARY }
                            if (saved != null) {
                                savedResultText = insightText(saved.content, context)
                                aiResult = AiAction.SUMMARY
                            } else if (aiSettingsRepository.read().isConfigured) {
                                savedResultText = null
                                aiResult = AiAction.SUMMARY
                            } else {
                                savedResultText = null
                                aiHandoff = AiAction.SUMMARY
                            }
                        }
                        AiButton(
                            icon = Icons.AutoMirrored.Rounded.FormatListBulleted,
                            label = stringResource(R.string.ai_highlights),
                            modifier = Modifier.weight(1f),
                        ) {
                            val saved = current.insights.firstOrNull { it.kind == InsightKind.HIGHLIGHTS }
                            if (saved != null) {
                                savedResultText = insightText(saved.content, context)
                                aiResult = AiAction.HIGHLIGHTS
                            } else if (aiSettingsRepository.read().isConfigured) {
                                savedResultText = null
                                aiResult = AiAction.HIGHLIGHTS
                            } else {
                                savedResultText = null
                                aiHandoff = AiAction.HIGHLIGHTS
                            }
                        }
                    }

                    AiButton(
                        icon = Icons.Rounded.AutoFixHigh,
                        label = stringResource(R.string.normalize_action),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                    ) {
                        savedResultText = null
                        if (aiSettingsRepository.read().isConfigured) {
                            aiResult = AiAction.NORMALIZE
                        } else {
                            aiHandoff = AiAction.NORMALIZE
                        }
                    }

                    current.insights.forEach { insight ->
                        val content = insight.content
                        val kind = when (content) {
                            is InsightContent.Summary -> AuraKind.VIOLET
                            is InsightContent.Highlights -> AuraKind.ROSE
                        }
                        val title = when (content) {
                            is InsightContent.Summary -> stringResource(R.string.ai_summary)
                            is InsightContent.Highlights -> stringResource(R.string.ai_highlights)
                        }
                        val plain = insightText(content, context)
                        AuraSurface(
                            kind = kind,
                            shape = RoundedCornerShape(24.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 15.dp),
                            forceDark = true,
                            modifier = Modifier
                                .reveal(insight.id)
                                .fillMaxWidth()
                                .padding(top = 14.dp),
                        ) {
                            Column(Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = title.uppercase(),
                                        color = Color(0xB3FFFFFF),
                                        fontSize = 10.sp,
                                        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                                        letterSpacing = 1.6.sp,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .auraClick {
                                                copyText(context, plain)
                                                Toast.makeText(context, copied, Toast.LENGTH_SHORT).show()
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ContentCopy,
                                            contentDescription = stringResource(R.string.copy),
                                            tint = Color(0xCCFFFFFF),
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    Spacer(Modifier.width(4.dp))
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .auraClick {
                                                shareText(context, "${current.title} — $title", plain)
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Share,
                                            contentDescription = stringResource(R.string.share),
                                            tint = Color(0xCCFFFFFF),
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                                when (content) {
                                    is InsightContent.Summary -> {
                                        Text(
                                            text = content.text,
                                            color = Color.White,
                                            fontSize = 14.sp,
                                            lineHeight = 21.sp,
                                            modifier = Modifier.padding(top = 10.dp),
                                        )
                                    }

                                    is InsightContent.Highlights -> {
                                        Column(Modifier.padding(top = 8.dp)) {
                                            content.points.cleanInsightPoints().forEach { point ->
                                                Row(
                                                    modifier = Modifier.padding(top = 6.dp),
                                                    verticalAlignment = Alignment.Top,
                                                ) {
                                                    Box(
                                                        Modifier
                                                            .padding(top = 8.dp)
                                                            .size(5.dp)
                                                            .clip(CircleShape)
                                                            .background(colors.yellow),
                                                    )
                                                    Spacer(Modifier.width(9.dp))
                                                    Text(
                                                        text = point,
                                                        color = Color.White,
                                                        fontSize = 14.sp,
                                                        lineHeight = 20.sp,
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                }
                                            }
                                            if (content.tasks.isNotEmpty()) {
                                                HorizontalDivider(
                                                    color = Color(0x29FFFFFF),
                                                    modifier = Modifier.padding(top = 12.dp, bottom = 10.dp),
                                                )
                                                Text(
                                                    text = stringResource(R.string.insight_tasks).uppercase(),
                                                    color = colors.yellow,
                                                    fontSize = 10.sp,
                                                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                                                    letterSpacing = 1.6.sp,
                                                )
                                                content.tasks.forEach { task ->
                                                    Row(
                                                        modifier = Modifier.padding(top = 7.dp),
                                                        verticalAlignment = Alignment.Top,
                                                    ) {
                                                        Box(
                                                            Modifier
                                                                .padding(top = 4.dp)
                                                                .size(7.dp)
                                                                .border(1.4.dp, colors.yellow, RoundedCornerShape(2.dp)),
                                                        )
                                                        Spacer(Modifier.width(9.dp))
                                                        Text(
                                                            text = task,
                                                            color = Color.White,
                                                            fontSize = 14.sp,
                                                            lineHeight = 20.sp,
                                                            modifier = Modifier.weight(1f),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (takes.size <= 1) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 22.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = context.getString(R.string.detail_transcript).uppercase(),
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "$words ${pluralWords(words)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        Text(
                            text = current.text.ifBlank {
                                context.getString(R.string.detail_no_text)
                            },
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                    Spacer(Modifier.height(28.dp))
                }
            }
        }
    }

    if (renameOpen && session != null) {
        EchoDialog(
            onDismissRequest = { renameOpen = false },
            title = { Text(stringResource(R.string.rename_title)) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                DialogButton(
                    enabled = renameText.isNotBlank(),
                    onClick = {
                        viewModel.rename(renameText)
                        renameOpen = false
                    },
                ) { Text(stringResource(R.string.save)) }
            },
            dismissButton = {
                DialogButton(onClick = { renameOpen = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    if (deleteOpen) {
        EchoDialog(
            onDismissRequest = { deleteOpen = false },
            title = { Text(stringResource(R.string.delete_title)) },
            text = { Text(stringResource(R.string.delete_text)) },
            confirmButton = {
                DialogButton(
                    onClick = {
                        viewModel.delete()
                        deleteOpen = false
                        onBack()
                    },
                ) {
                    Text(
                        text = stringResource(R.string.delete),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                DialogButton(onClick = { deleteOpen = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    if (deleteAudioOpen) {
        val removed = stringResource(R.string.audio_removed)
        EchoDialog(
            onDismissRequest = { deleteAudioOpen = false },
            title = { Text(stringResource(R.string.delete_audio_title)) },
            text = { Text(stringResource(R.string.delete_audio_text)) },
            confirmButton = {
                DialogButton(
                    onClick = {
                        deleteAudioOpen = false
                        viewModel.deleteAudio {
                            Toast.makeText(context, removed, Toast.LENGTH_SHORT).show()
                        }
                    },
                ) {
                    Text(
                        text = stringResource(R.string.delete_audio),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                DialogButton(onClick = { deleteAudioOpen = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    aiHandoff?.let { action ->
        AiHandoffSheet(
            action = action,
            transcript = session?.text.orEmpty(),
            summaryPrompt = settings.summaryPrompt,
            highlightsPrompt = settings.highlightsPrompt,
            normalizePrompt = settings.normalizePrompt,
            onDismiss = { aiHandoff = null },
        )
    }

    aiResult?.let { action ->
        AiResultSheet(
            action = action,
            transcript = session?.text.orEmpty(),
            aiClient = aiClient,
            summaryPrompt = settings.summaryPrompt,
            highlightsPrompt = settings.highlightsPrompt,
            normalizePrompt = settings.normalizePrompt,
            savedResult = savedResultText,
            onSave = if (action == AiAction.NORMALIZE) {
                null
            } else {
                { text -> viewModel.saveInsight(action, text) }
            },
            onApply = if (action == AiAction.NORMALIZE && (session?.takes?.size ?: 0) <= 1) {
                { text -> viewModel.applyNormalizedText(text) }
            } else {
                null
            },
            onDismiss = {
                aiResult = null
                savedResultText = null
            },
            onHandoff = {
                aiResult = null
                aiHandoff = action
            },
        )
    }

    if (exportOpen) {
        session?.let { current ->
            ExportSheet(
                title = current.title,
                text = current.text,
                createdAt = current.createdAt,
                durationMs = current.durationMs,
                onDismiss = { exportOpen = false },
            )
        }
    }
}

@Composable
private fun ActionButton(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    GlassSurface(
        onClick = onClick,
        shape = CircleShape,
        contentPadding = PaddingValues(vertical = 10.dp),
        modifier = modifier,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .size(19.dp),
        )
        Text(
            text = label,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .padding(top = 4.dp),
        )
    }
}

@Composable
private fun AiButton(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    GlassSurface(
        onClick = onClick,
        shape = CircleShape,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(17.dp),
            )
            Spacer(Modifier.width(7.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
    }
}

@Composable
private fun AudioPlayer(
    path: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val player = remember(path) { ExoPlayer.Builder(context).build() }
    var playing by remember { mutableStateOf(false) }
    var positionMs by remember { mutableStateOf(0L) }
    var durationMs by remember { mutableStateOf(0L) }

    DisposableEffect(player) {
        onDispose { player.release() }
    }

    LaunchedEffect(path) {
        player.setMediaItem(MediaItem.fromUri(Uri.fromFile(File(path))))
        player.prepare()
    }

    LaunchedEffect(player) {
        while (true) {
            playing = player.isPlaying
            positionMs = player.currentPosition.coerceAtLeast(0)
            durationMs = if (player.duration == C.TIME_UNSET) 0 else player.duration
            delay(400)
        }
    }

    val maxDuration = max(1L, durationMs)
    val seekLabel = stringResource(R.string.player_seek)
    val focusSource = remember { MutableInteractionSource() }
    val focused by focusSource.collectIsFocusedAsState()
    fun seek(fraction: Float) {
        positionMs = (fraction.coerceIn(0f, 1f) * maxDuration).toLong()
        player.seekTo(positionMs)
    }
    val colors = LocalEchoesColors.current
    GlassSurface(
        shape = RoundedCornerShape(22.dp),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Brush.verticalGradient(listOf(colors.btnTop, colors.btnBottom)))
                    .clickable(role = Role.Button) {
                        if (player.isPlaying) player.pause() else player.play()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(if (playing) R.string.record_paused else R.string.player_play),
                    tint = colors.btnInk,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .semantics {
                        contentDescription = seekLabel
                        stateDescription = formatDuration(positionMs)
                        progressBarRangeInfo = ProgressBarRangeInfo(
                            (positionMs.toFloat() / maxDuration).coerceIn(0f, 1f), 0f..1f,
                        )
                        setProgress {
                            seek(it)
                            true
                        }
                    }
                    .onKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                        val step = when (event.key) {
                            Key.DirectionLeft -> -5_000L
                            Key.DirectionRight -> 5_000L
                            else -> return@onKeyEvent false
                        }
                        seek((positionMs + step).toFloat() / maxDuration)
                        true
                    }
                    .focusable(interactionSource = focusSource)
                    .pointerInput(maxDuration) {
                        detectTapGestures { offset ->
                            val pad = 6.dp.toPx()
                            val usable = (size.width - pad * 2).coerceAtLeast(1f)
                            val fraction = ((offset.x - pad) / usable).coerceIn(0f, 1f)
                            seek(fraction)
                        }
                    }
                    .pointerInput(maxDuration) {
                        detectHorizontalDragGestures { change, _ ->
                            change.consume()
                            val pad = 6.dp.toPx()
                            val usable = (size.width - pad * 2).coerceAtLeast(1f)
                            val fraction = ((change.position.x - pad) / usable).coerceIn(0f, 1f)
                            seek(fraction)
                        }
                    },
            ) {
                val pad = 6.dp.toPx()
                val cy = size.height / 2f
                drawLine(
                    color = colors.line,
                    start = Offset(pad, cy),
                    end = Offset(size.width - pad, cy),
                    strokeWidth = 4.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                val fraction = (positionMs.toFloat() / maxDuration.toFloat()).coerceIn(0f, 1f)
                val x = pad + (size.width - pad * 2) * fraction
                drawLine(
                    color = colors.yellowInk,
                    start = Offset(pad, cy),
                    end = Offset(x, cy),
                    strokeWidth = 4.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                if (focused) {
                    drawCircle(colors.yellowInk.copy(alpha = 0.4f), 12.dp.toPx(), Offset(x, cy))
                }
                drawCircle(
                    color = colors.text,
                    radius = 6.dp.toPx(),
                    center = Offset(x, cy),
                )
            }
        }
        Text(
            text = "${formatDuration(positionMs)} / ${formatDuration(durationMs)}",
            style = MaterialTheme.typography.labelSmall,
            color = colors.muted,
            modifier = Modifier.align(Alignment.End),
        )
    }
}

private fun List<String>.cleanInsightPoints(): List<String> = filterNot { point ->
    val text = point.trim().trim('*', ':', ' ').lowercase()
    text == "главное" || text == "ключевые мысли" || text == "основное" || text == "итоги"
}

private fun insightText(content: InsightContent, context: Context): String = when (content) {
    is InsightContent.Summary -> content.text
    is InsightContent.Highlights -> buildString {
        content.points.cleanInsightPoints().forEach { append("• ").append(it).append('\n') }
        if (content.tasks.isNotEmpty()) {
            append("\n").append(context.getString(R.string.insight_tasks)).append(":\n")
            content.tasks.forEach { append("• ").append(it).append('\n') }
        }
    }.trim()
}

private fun copyText(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("ECHOES", text))
}

private fun shareText(context: Context, title: String, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, title)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, title))
}
