package com.echoes.app.feature.record

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings as AndroidSettings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.echoes.app.R
import com.echoes.app.core.audio.RecordingState
import com.echoes.app.core.model.Settings
import com.echoes.app.core.model.TranscriptionMode
import com.echoes.app.core.transcription.local.LocalModels
import com.echoes.app.di.AppContainer
import com.echoes.app.ui.SystemBars
import com.echoes.app.ui.components.AuraStageBackground
import com.echoes.app.ui.components.DotMatrixText
import com.echoes.app.ui.components.EchoDialog
import com.echoes.app.ui.components.EchoGhostButton
import com.echoes.app.ui.components.EchoPrimaryButton
import com.echoes.app.ui.components.EchoesBackground
import com.echoes.app.ui.components.EmptyState
import com.echoes.app.ui.components.GlassIconButton
import com.echoes.app.ui.components.GlassSurface
import com.echoes.app.ui.components.ShimmerBricks
import com.echoes.app.ui.components.SwitchRow
import com.echoes.app.ui.components.Waveform
import com.echoes.app.ui.components.motionEnabled
import com.echoes.app.ui.components.reveal
import com.echoes.app.ui.components.sheetHeight
import com.echoes.app.ui.formatDate
import com.echoes.app.ui.formatDuration
import com.echoes.app.ui.pluralWords
import com.echoes.app.ui.theme.LocalEchoesColors
import com.echoes.app.ui.wordCount
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordScreen(
    container: AppContainer,
    appendSessionId: String? = null,
    onDone: () -> Unit,
    onMinimize: () -> Unit,
) {
    val context = LocalContext.current
    val controller = container.recordingController
    val state by controller.state.collectAsStateWithLifecycle()
    val preparing by controller.preparing.collectAsStateWithLifecycle()
    val error by controller.error.collectAsStateWithLifecycle()
    val partial by controller.partial.collectAsStateWithLifecycle()
    val segments by controller.segments.collectAsStateWithLifecycle()
    val elapsed by controller.elapsedMs.collectAsStateWithLifecycle()
    val createdAt by controller.createdAt.collectAsStateWithLifecycle()
    val transcribing by controller.transcribing.collectAsStateWithLifecycle()
    val sttProgress by controller.sttProgress.collectAsStateWithLifecycle()
    val finishSheet by controller.finishSheet.collectAsStateWithLifecycle()
    val settings by container.settingsRepository.settings
        .collectAsStateWithLifecycle(initialValue = Settings())
    val colors = LocalEchoesColors.current
    val copied = stringResource(R.string.copied)
    val fullTextLabel = stringResource(R.string.record_full_text)
    val modelStates by container.sttModelManager.states.collectAsStateWithLifecycle()
    val modelState = modelStates[settings.sttModelId]
    val localLive = settings.transcriptionMode != TranscriptionMode.BUILT_IN ||
        LocalModels.byId(settings.sttModelId).livePreview
    val cloudTranscription = settings.transcriptionMode == TranscriptionMode.API &&
        remember { container.speechSettingsRepository.read().isConfigured }
    val previewScroll = rememberScrollState()

    val scope = rememberCoroutineScope()
    var started by rememberSaveable { mutableStateOf(false) }
    var permissionDenied by rememberSaveable { mutableStateOf(false) }
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    var deleteConfirm by rememberSaveable { mutableStateOf(false) }
    var textExpanded by rememberSaveable { mutableStateOf(false) }
    var cloudError by remember { mutableStateOf<String?>(null) }

    val permissions = remember {
        buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    fun micGranted(): Boolean = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.RECORD_AUDIO,
    ) == PackageManager.PERMISSION_GRANTED

    fun begin() {
        if (started) return
        started = true
        scope.launch {
            val current = container.settingsRepository.settings.first()
            controller.start(
                language = current.language,
                micGain = current.micGain,
                useLocalModel = current.transcriptionMode == TranscriptionMode.BUILT_IN,
                modelId = current.sttModelId,
                appendTo = appendSessionId,
            )
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        if (result[Manifest.permission.RECORD_AUDIO] == true || micGranted()) {
            permissionDenied = false
            begin()
        } else {
            permissionDenied = true
        }
    }

    fun requestStart() {
        if (micGranted()) {
            permissionDenied = false
            begin()
        } else {
            permissionLauncher.launch(permissions.toTypedArray())
        }
    }

    LaunchedEffect(Unit) {
        when (val current = state) {
            is RecordingState.Recording,
            is RecordingState.Paused,
            -> started = true

            is RecordingState.Preparing -> started = true
            is RecordingState.Finished -> Unit
            is RecordingState.Idle -> if (!started) requestStart()
            is RecordingState.Error -> Unit
        }
    }

    val permissionScreen = permissionDenied && state is RecordingState.Idle

    if (permissionScreen) {
        SystemBars(dark = colors.dark)
        Box(Modifier.fillMaxSize()) {
            EchoesBackground(Modifier.fillMaxSize())
            Column(
                Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .padding(horizontal = 18.dp),
            ) {
                Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    GlassIconButton(
                        icon = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = stringResource(R.string.minimize),
                        onClick = onMinimize,
                    )
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Column(Modifier.verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                        EmptyState(
                            icon = Icons.Rounded.Mic,
                            title = stringResource(R.string.permission_title),
                            subtitle = stringResource(R.string.permission_text),
                            actionLabel = stringResource(R.string.allow),
                            onAction = ::requestStart,
                        )
                        TextButton(
                            onClick = {
                                context.startActivity(
                                    Intent(
                                        AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        "package:${context.packageName}".toUri(),
                                    ),
                                )
                            },
                        ) {
                            Text(stringResource(R.string.open_settings))
                        }
                    }
                }
            }
        }
        return
    }

    val fullText = remember(segments) { segments.joinToString(" ") { it.text } }
    val hasText = fullText.isNotBlank() || partial.isNotBlank()
    val isPaused = state is RecordingState.Paused
    val isRecording = state is RecordingState.Recording
    val isFinished = state is RecordingState.Finished
    val canControl = isRecording || isPaused
    val showPreview = hasText && (settings.liveText || !isRecording)

    LaunchedEffect(fullText, partial) {
        withFrameNanos { }
        if (!previewScroll.isScrollInProgress) {
            previewScroll.animateScrollTo(previewScroll.maxValue)
        }
    }

    LaunchedEffect(isFinished) {
        if (isFinished) textExpanded = false
    }
    val statusText = when {
        preparing -> stringResource(R.string.record_preparing)
        isPaused -> stringResource(R.string.record_paused)
        state is RecordingState.Error -> stringResource(R.string.record_error)
        isFinished -> stringResource(R.string.record_finished)
        else -> stringResource(R.string.record_status)
    }
    val latestError = error ?: (state as? RecordingState.Error)?.message

    Box(Modifier.fillMaxSize()) {
        AuraStageBackground(Modifier.fillMaxSize())
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp)) {
            val scale = LocalDensity.current.fontScale
            val short = maxHeight < 500.dp
            val stack = maxWidth < 320.dp * scale
            val small = short || maxHeight < 650.dp || scale > 1.4f
            Column(Modifier.fillMaxSize()) {
                RecordingBody(
                    modifier = Modifier.weight(1f),
                    header = {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            GlassIconButton(
                                icon = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = stringResource(R.string.minimize),
                                onClick = onMinimize,
                                stage = true,
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                DotMatrixText(
                                    text = formatDuration(elapsed),
                                    height = if (short) 32.dp else if (small) 42.dp else 52.dp,
                                    color = Color.White,
                                )
                                FlowRow(
                                    itemVerticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(top = if (short) 2.dp else 8.dp),
                                ) {
                                    Box(
                                        Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(
                                                when {
                                                    isPaused || isFinished -> Color(0x80FFFFFF)
                                                    state is RecordingState.Error -> colors.warn
                                                    else -> colors.yellow
                                                },
                                            ),
                                    )
                                    Text(
                                        text = statusText.uppercase(),
                                        modifier = Modifier.reveal(statusText).semantics { liveRegion = LiveRegionMode.Polite },
                                        style = MaterialTheme.typography.labelSmall,
                                        letterSpacing = 1.8.sp,
                                        color = Color(0xB8FFFFFF),
                                    )
                                    if (canControl || preparing) {
                                        Text(
                                            text = stringResource(R.string.record_badge),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xCCFFFFFF),
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(Color(0x14FFFFFF))
                                                .border(1.dp, Color(0x38FFFFFF), CircleShape)
                                                .padding(horizontal = 8.dp, vertical = 3.dp),
                                        )
                                    }
                                }
                            }
                            if (canControl) {
                                GlassIconButton(
                                    icon = Icons.Rounded.MoreVert,
                                    contentDescription = stringResource(R.string.history_more),
                                    onClick = { menuOpen = true },
                                    stage = true,
                                )
                            } else {
                                Spacer(Modifier.width(48.dp))
                            }
                        }
                        if (cloudTranscription) {
                            Text(
                                text = stringResource(R.string.record_cloud_hint),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.yellow,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp),
                            )
                        }
                        if (preparing) {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 10.dp),
                            )
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(if (short) 54.dp else if (small) 92.dp else 132.dp)
                                .padding(top = if (small) 8.dp else 16.dp)
                                .clip(RoundedCornerShape(26.dp))
                                .background(Color(0x8008070C))
                                .border(1.dp, Color(0x1FFFFFFF), RoundedCornerShape(26.dp)),
                        ) {
                            val level by controller.level.collectAsStateWithLifecycle()
                            Waveform(
                                level = level,
                                active = isRecording,
                                viz = settings.viz,
                                waveColors = listOf(Color.White, colors.recB, colors.recC),
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    },
                    preview = {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = 8.dp)
                                .clip(RoundedCornerShape(26.dp))
                                .background(Color(0x8C08070C))
                                .border(1.dp, Color(0x1FFFFFFF), RoundedCornerShape(26.dp))
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                        ) {
                            if (showPreview) {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.Top,
                                ) {
                                    val preview = buildAnnotatedString {
                                        if (fullText.isNotBlank()) append(fullText.takeLast(2_000))
                                        if (partial.isNotBlank()) {
                                            if (fullText.isNotBlank()) append(' ')
                                            withStyle(SpanStyle(color = Color(0x99FFFFFF))) {
                                                append(partial)
                                            }
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(1f)
                                            .clickable(onClickLabel = fullTextLabel, role = Role.Button) { textExpanded = true },
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .verticalScroll(previewScroll)
                                                .padding(vertical = 4.dp),
                                        ) {
                                            Text(
                                                text = preview,
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = Color(0xF0FFFFFF),
                                            )
                                            if (isRecording && settings.liveText) {
                                                ShimmerBricks(
                                                    modifier = Modifier
                                                        .padding(top = 12.dp)
                                                        .width(140.dp),
                                                    lines = listOf(1f),
                                                    brickHeight = 12.dp,
                                                )
                                            }
                                        }
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable(role = Role.Button) { textExpanded = true }
                                            .heightIn(min = 48.dp)
                                            .padding(top = 6.dp, bottom = 2.dp),
                                        horizontalArrangement = Arrangement.End,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = fullTextLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.yellow,
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Icon(
                                            imageVector = Icons.Rounded.OpenInFull,
                                            contentDescription = null,
                                            tint = colors.yellow,
                                            modifier = Modifier.size(14.dp),
                                        )
                                    }
                                }
                            } else {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .verticalScroll(rememberScrollState()),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    if (isRecording && !preparing) {
                                        ListeningPulse(color = colors.yellow)
                                        Spacer(Modifier.height(13.dp))
                                    }
                                    Text(
                                        text = if (preparing) {
                                            stringResource(R.string.record_preparing)
                                        } else if (isPaused) {
                                            stringResource(R.string.record_paused_empty)
                                        } else if ((!settings.liveText || !localLive) && isRecording) {
                                            stringResource(R.string.record_live_off)
                                        } else {
                                            stringResource(R.string.record_listening)
                                        },
                                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = Color.White,
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = if (preparing) {
                                            val progress = modelState
                                            if (progress?.downloading == true) {
                                                stringResource(
                                                    R.string.stt_download_progress,
                                                    (progress.progress * 100).roundToInt(),
                                                )
                                            } else {
                                                stringResource(R.string.preparing_recording)
                                            }
                                        } else if (isPaused) {
                                            stringResource(R.string.record_paused_hint)
                                        } else if ((!settings.liveText || !localLive) && isRecording) {
                                            stringResource(R.string.record_live_off_hint)
                                        } else {
                                            stringResource(R.string.record_listening_hint)
                                        },
                                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.5.sp),
                                        color = Color(0xADFFFFFF),
                                        textAlign = TextAlign.Center,
                                    )
                                    if (isRecording && !isPaused && settings.liveText && localLive) {
                                        Spacer(Modifier.height(22.dp))
                                        ShimmerBricks(
                                            modifier = Modifier.width(240.dp),
                                            lines = listOf(1f, 0.78f, 0.46f),
                                        )
                                    }
                                }
                            }
                        }
                    },
                    footer = {
                        latestError?.let { message ->
                            GlassSurface(
                                shape = RoundedCornerShape(22.dp),
                                contentPadding = PaddingValues(13.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 8.dp, bottom = 10.dp),
                            ) {
                                Text(
                                    text = message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.warn,
                                )
                            }
                        }
                    },
                )
                FlowRow(
                    maxItemsInEachRow = if (stack) 1 else 2,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    EchoGhostButton(
                        text = stringResource(if (isPaused) R.string.continue_recording else R.string.record_paused),
                        onClick = { if (isPaused) controller.resume() else controller.pause() },
                        modifier = Modifier.weight(1f),
                        enabled = canControl,
                        leadingIcon = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                        stage = true,
                    )
                    EchoPrimaryButton(
                        text = stringResource(R.string.record_finish_action),
                        onClick = controller::requestFinish,
                        modifier = Modifier.weight(1f),
                        enabled = canControl,
                        leadingIcon = Icons.Rounded.Stop,
                        stage = true,
                    )
                }
            }
        }
    }

    if (textExpanded) {
        val fullScrollState = rememberScrollState()
        LaunchedEffect(fullText, partial) {
            val atBottom = fullScrollState.value >= fullScrollState.maxValue - 8
            if (atBottom && fullScrollState.maxValue > 0) {
                fullScrollState.animateScrollTo(fullScrollState.maxValue)
            }
        }
        val expandedSheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            modifier = Modifier.sheetHeight(),
            onDismissRequest = { textExpanded = false },
            sheetState = expandedSheet,
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.92f)
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.detail_transcript),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    TextButton(onClick = {
                        scope.launch {
                            expandedSheet.hide()
                            if (!expandedSheet.isVisible) textExpanded = false
                        }
                    }) {
                        Text(stringResource(R.string.minimize))
                    }
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(fullScrollState),
                ) {
                    SelectionContainer {
                        Column {
                            if (fullText.isNotBlank()) {
                                Text(
                                    text = fullText,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            if (partial.isNotBlank()) {
                                Text(
                                    text = partial,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(Modifier.height(24.dp))
                        }
                    }
                }
                val transcript = listOf(fullText, partial)
                    .filter { it.isNotBlank() }
                    .joinToString(" ")
                if (transcript.isNotBlank()) {
                    EchoGhostButton(
                        text = stringResource(R.string.copy_text),
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("ECHOES", transcript))
                            Toast.makeText(context, copied, Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }

    if (menuOpen) {
        ModalBottomSheet(
            modifier = Modifier.sheetHeight(),
            onDismissRequest = { menuOpen = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 20.dp),
            ) {
                SwitchRow(
                    title = stringResource(R.string.save_audio),
                    subtitle = stringResource(R.string.save_audio_sub),
                    checked = settings.saveAudio,
                    onCheckedChange = { enabled ->
                        scope.launch {
                            container.settingsRepository.update { it.copy(saveAudio = enabled) }
                        }
                    },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                TextButton(
                    onClick = {
                        menuOpen = false
                        onMinimize()
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.minimize))
                }
                TextButton(
                    onClick = {
                        menuOpen = false
                        deleteConfirm = true
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.delete_recording),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }

    if (deleteConfirm) {
        EchoDialog(
            onDismissRequest = { deleteConfirm = false },
            title = { Text(stringResource(R.string.delete_title)) },
            text = { Text(stringResource(R.string.discard_warning)) },
            confirmButton = {
                DialogButton(
                    onClick = {
                        deleteConfirm = false
                        scope.launch {
                            controller.discard()
                            onDone()
                        }
                    },
                ) {
                    Text(
                        text = stringResource(R.string.delete),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                DialogButton(onClick = { deleteConfirm = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    cloudError?.let { message ->
        EchoDialog(
            onDismissRequest = {
                cloudError = null
                onDone()
            },
            title = { Text(stringResource(R.string.stt_error_title)) },
            text = { Text(message) },
            confirmButton = {
                DialogButton(
                    onClick = {
                        cloudError = null
                        onDone()
                    },
                ) {
                    Text(stringResource(R.string.ai_close))
                }
            },
        )
    }

    if (finishSheet) {
        FinishSheet(
            createdAt = createdAt,
            durationMs = elapsed,
            segmentsText = fullText,
            transcribing = transcribing,
            sttProgress = sttProgress,
            onContinue = {
                val wasFinished = state is RecordingState.Finished
                controller.cancelFinish()
                if (wasFinished) onDone()
            },
            onSave = {
                scope.launch {
                    val error = controller.saveFinished()
                    if (error != null) {
                        cloudError = error
                    } else {
                        onDone()
                    }
                }
            },
            onOverwrite = {
                scope.launch {
                    controller.overwrite(
                        settings.language,
                        settings.micGain,
                        settings.transcriptionMode == TranscriptionMode.BUILT_IN,
                        settings.sttModelId,
                        appendSessionId,
                    )
                }
            },
            onDelete = {
                scope.launch {
                    controller.discard()
                    onDone()
                }
            },
        )
    }
}

/** Give the preview the exact remaining height, with a scrollable fallback for short windows. */
@Composable
private fun RecordingBody(
    modifier: Modifier,
    header: @Composable ColumnScope.() -> Unit,
    preview: @Composable () -> Unit,
    footer: @Composable () -> Unit,
) {
    Layout(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        content = {
            Column(content = header)
            Box(propagateMinConstraints = true) { preview() }
            Box { footer() }
        },
    ) { children, constraints ->
        val loose = constraints.copy(minHeight = 0)
        val top = children[0].measure(loose)
        val bottom = children[2].measure(loose)
        val free = constraints.minHeight - top.height - bottom.height
        val height = maxOf(144.dp.roundToPx(), free)
        val body = children[1].measure(loose.copy(minHeight = height, maxHeight = height))
        layout(constraints.maxWidth, top.height + body.height + bottom.height) {
            top.placeRelative(0, 0)
            body.placeRelative(0, top.height)
            bottom.placeRelative(0, top.height + body.height)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FinishSheet(
    createdAt: Long,
    durationMs: Long,
    segmentsText: String,
    transcribing: Boolean,
    sttProgress: String?,
    onContinue: () -> Unit,
    onSave: () -> Unit,
    onOverwrite: () -> Unit,
    onDelete: () -> Unit,
) {
    val busy by rememberUpdatedState(transcribing)
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { it != SheetValue.Hidden || !busy },
    )
    var confirmOverwrite by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val words = wordCount(segmentsText)
    val previewScroll = rememberScrollState()

    ModalBottomSheet(
        modifier = Modifier.sheetHeight(),
        onDismissRequest = { if (!transcribing) onContinue() },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 18.dp),
        ) {
            Text(
                text = stringResource(R.string.finish_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(14.dp))
            FlowRow(
                maxItemsInEachRow = if (LocalDensity.current.fontScale > 1.15f) 1 else 2,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FinishMetric(
                    value = formatDuration(durationMs),
                    label = stringResource(R.string.finish_duration),
                    modifier = Modifier.weight(1f),
                )
                FinishMetric(
                    value = words.toString(),
                    label = pluralWords(words),
                    modifier = Modifier.weight(1f),
                )
                FinishMetric(
                    value = formatDate(createdAt),
                    label = stringResource(R.string.finish_created),
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(12.dp))
            GlassSurface(
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 210.dp),
            ) {
                Column(
                    modifier = Modifier
                        .heightIn(max = 186.dp)
                        .verticalScroll(previewScroll),
                ) {
                    Text(
                        text = segmentsText.ifBlank { stringResource(R.string.finish_no_text) },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (transcribing) {
                        ShimmerBricks(
                            modifier = Modifier.padding(top = 12.dp),
                            lines = listOf(0.94f, 0.58f),
                            brickHeight = 10.dp,
                            spacing = 8.dp,
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            EchoPrimaryButton(
                text = if (transcribing) {
                    stringResource(R.string.stt_transcribing)
                } else {
                    stringResource(R.string.save)
                },
                onClick = onSave,
                modifier = Modifier.fillMaxWidth(),
                loading = transcribing,
            )
            if (transcribing && sttProgress != null) {
                Text(
                    text = sttProgress,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                )
            }
            Spacer(Modifier.height(8.dp))
            val scope = rememberCoroutineScope()
            EchoGhostButton(
                text = stringResource(R.string.continue_recording),
                onClick = {
                    scope.launch {
                        sheetState.hide()
                        if (!sheetState.isVisible && !busy) onContinue()
                    }
                },
                enabled = !transcribing,
                modifier = Modifier.fillMaxWidth(),
            )
            TextButton(
                onClick = { confirmOverwrite = true },
                enabled = !transcribing,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.overwrite))
            }
            TextButton(
                onClick = { confirmOverwrite = false },
                enabled = !transcribing,
                modifier = Modifier.fillMaxWidth().alpha(if (transcribing) 0.45f else 1f),
            ) {
                Text(
                    text = stringResource(R.string.delete_recording),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }

    confirmOverwrite?.let { overwrite ->
        val action = stringResource(if (overwrite) R.string.overwrite else R.string.delete_recording)
        EchoDialog(
            onDismissRequest = { confirmOverwrite = null },
            title = { Text(action) },
            text = { Text(stringResource(R.string.discard_warning)) },
            confirmButton = {
                DialogButton(
                    enabled = !transcribing,
                    onClick = {
                        confirmOverwrite = null
                        if (overwrite) onOverwrite() else onDelete()
                    },
                ) { Text(action, color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                DialogButton(onClick = { confirmOverwrite = null }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

@Composable
private fun ListeningPulse(color: Color) {
    val transition = if (motionEnabled()) rememberInfiniteTransition(label = "listening") else null
    val heights = listOf(9.dp, 20.dp, 13.dp, 17.dp)
    Row(
        modifier = Modifier.height(22.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        heights.forEachIndexed { index, height ->
            val scale = transition?.animateFloat(
                initialValue = 0.45f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 1_200, delayMillis = index * 150),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "pulse$index",
            )
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(height)
                    .graphicsLayer {
                        scaleY = scale?.value ?: 1f
                        transformOrigin = TransformOrigin(0.5f, 1f)
                    }
                    .clip(RoundedCornerShape(2.dp))
                    .background(color),
            )
        }
    }
}

@Composable
private fun FinishMetric(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    GlassSurface(
        shape = RoundedCornerShape(13.dp),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 9.dp),
        modifier = modifier,
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
