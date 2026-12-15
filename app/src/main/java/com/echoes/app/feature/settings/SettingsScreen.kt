package com.echoes.app.feature.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.echoes.app.BuildConfig
import com.echoes.app.R
import com.echoes.app.core.ai.AiModelsRepository
import com.echoes.app.core.ai.AiPrompts
import com.echoes.app.core.ai.AiSettingsRepository
import com.echoes.app.core.data.SessionRepository
import com.echoes.app.core.data.SettingsRepository
import com.echoes.app.core.model.Palette
import com.echoes.app.core.model.ThemeMode
import com.echoes.app.core.model.TranscriptionMode
import com.echoes.app.core.model.VizStyle
import com.echoes.app.core.transcription.local.LocalModels
import com.echoes.app.core.transcription.local.SttModelManager
import com.echoes.app.core.transcription.local.SttModelState
import com.echoes.app.core.update.UpdateChecker
import com.echoes.app.core.update.UpdateInstallState
import com.echoes.app.core.update.UpdateInstaller
import com.echoes.app.core.update.UpdateState
import com.echoes.app.ui.components.EchoPrimaryButton
import com.echoes.app.ui.components.GlassIconButton
import com.echoes.app.ui.components.GlassSurface
import com.echoes.app.ui.components.SegmentedControl
import com.echoes.app.ui.components.SwitchRow
import com.echoes.app.ui.components.Waveform
import com.echoes.app.ui.theme.LocalEchoesColors
import com.echoes.app.ui.theme.toUiPalette
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private enum class SettingsTab {
    LOOK,
    RECORD,
    AI,
    DATA,
}

@Composable
fun SettingsScreen(
    settingsRepository: SettingsRepository,
    sessionRepository: SessionRepository,
    aiSettingsRepository: AiSettingsRepository,
    aiModelsRepository: AiModelsRepository,
    speechSettingsRepository: AiSettingsRepository,
    speechModelsRepository: AiModelsRepository,
    modelManager: SttModelManager,
    updateChecker: UpdateChecker,
    updateInstaller: UpdateInstaller,
    onBack: () -> Unit,
    onOpenTrash: () -> Unit,
) {
    val viewModel: SettingsViewModel = viewModel(
        factory = SettingsViewModel.factory(
            settingsRepository,
            aiSettingsRepository,
            aiModelsRepository,
            speechSettingsRepository,
            speechModelsRepository,
        ),
    )
    val settings by viewModel.state.collectAsStateWithLifecycle()
    val aiSettings by viewModel.ai.collectAsStateWithLifecycle()
    val speechSettings by viewModel.speech.collectAsStateWithLifecycle()
    val updateState by updateChecker.state.collectAsStateWithLifecycle()
    val installState by updateInstaller.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var clearConfirm by remember { mutableStateOf(false) }
    var tab by rememberSaveable { mutableStateOf(SettingsTab.LOOK) }
    val swipeThreshold = with(LocalDensity.current) { 56.dp.toPx() }
    var swipeX by remember { mutableFloatStateOf(0f) }
    val currentTab by rememberUpdatedState(tab)
    val historyCleared = stringResource(R.string.history_cleared)
    val autoLabel = stringResource(R.string.language_auto).substringBefore("-")
    val russianLabel = stringResource(R.string.language_ru)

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
                Column {
                    Text(
                        text = stringResource(R.string.settings),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                            fontSize = 20.sp,
                        ),
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "ECHOES · ${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            SegmentedControl(
                options = listOf(
                    SettingsTab.LOOK to stringResource(R.string.settings_tab_look),
                    SettingsTab.RECORD to stringResource(R.string.settings_tab_record),
                    SettingsTab.AI to stringResource(R.string.settings_tab_ai),
                    SettingsTab.DATA to stringResource(R.string.settings_tab_data),
                ),
                selected = tab,
                onSelected = { tab = it },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(4.dp))

            AnimatedContent(
                targetState = tab,
                transitionSpec = {
                    val direction = if (targetState.ordinal >= initialState.ordinal) 1 else -1
                    (slideInHorizontally { width -> direction * width } + fadeIn()) togetherWith
                        (slideOutHorizontally { width -> -direction * width } + fadeOut())
                },
                modifier = Modifier
                    .weight(1f)
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragStart = { swipeX = 0f },
                            onDragEnd = {
                                val direction = when {
                                    swipeX < -swipeThreshold -> 1
                                    swipeX > swipeThreshold -> -1
                                    else -> 0
                                }
                                if (direction != 0) {
                                    val next = (currentTab.ordinal + direction)
                                        .coerceIn(0, SettingsTab.entries.lastIndex)
                                    if (next != currentTab.ordinal) {
                                        tab = SettingsTab.entries[next]
                                    }
                                }
                                swipeX = 0f
                            },
                            onDragCancel = { swipeX = 0f },
                        ) { change, amount ->
                            change.consume()
                            swipeX += amount
                        }
                    },
                label = "settingsTab",
            ) { current ->
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 30.dp),
                ) {
                if (current == SettingsTab.LOOK) {
                    item {
                        SectionHeader(
                            title = stringResource(R.string.appearance),
                            badge = stringResource(R.string.theme_aura_badge),
                        )
                        SegmentedControl(
                            options = listOf(
                                ThemeMode.LIGHT to stringResource(R.string.theme_light),
                                ThemeMode.DARK to stringResource(R.string.theme_dark),
                                ThemeMode.SYSTEM to stringResource(R.string.theme_system),
                            ),
                            selected = settings.theme,
                            onSelected = viewModel::setTheme,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(10.dp))
                        PaletteGrid(
                            selected = settings.palette,
                            onSelected = viewModel::setPalette,
                        )
                    }
                }

                if (current == SettingsTab.RECORD) {
                item {
                    SectionTitle(stringResource(R.string.recording_section))
                    Text(
                        text = stringResource(R.string.language_title),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = stringResource(R.string.language_sub),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    SegmentedControl(
                        options = listOf(
                            "auto" to autoLabel,
                            "ru" to russianLabel,
                            "en" to "English",
                        ),
                        selected = settings.language,
                        onSelected = viewModel::setLanguage,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(6.dp))
                    SwitchRow(
                        title = stringResource(R.string.live_text),
                        subtitle = stringResource(R.string.live_text_sub),
                        checked = settings.liveText,
                        onCheckedChange = viewModel::setLiveText,
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                    SwitchRow(
                        title = stringResource(R.string.save_audio),
                        subtitle = stringResource(R.string.save_audio_sub),
                        checked = settings.saveAudio,
                        onCheckedChange = viewModel::setSaveAudio,
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                    SwitchRow(
                        title = stringResource(R.string.auto_title),
                        subtitle = stringResource(R.string.auto_title_sub),
                        checked = settings.autoTitle,
                        onCheckedChange = viewModel::setAutoTitle,
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.mic_sensitivity),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = formatGain(settings.micGain),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Text(
                        text = stringResource(R.string.mic_sensitivity_sub),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Slider(
                        value = settings.micGain,
                        onValueChange = viewModel::setMicGain,
                        valueRange = 0.5f..1.5f,
                        steps = 9,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                }

                if (current == SettingsTab.LOOK) {
                item {
                    SectionTitle(stringResource(R.string.animation_section))
                    SegmentedControl(
                        options = listOf(
                            VizStyle.WAVES to stringResource(R.string.viz_waves),
                            VizStyle.SPECTRUM to stringResource(R.string.viz_spectrum),
                        ),
                        selected = settings.viz,
                        onSelected = viewModel::setViz,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Waveform(
                        level = 0.55f,
                        active = true,
                        viz = settings.viz,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp)
                            .padding(top = 8.dp),
                    )
                    Text(
                        text = stringResource(R.string.viz_caption),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 9.dp),
                    )
                }
                }

                if (current == SettingsTab.AI) {
                    item {
                        AiSettingsSection(viewModel = viewModel, aiSettings = aiSettings, speech = false)
                    }
                }
                if (current == SettingsTab.RECORD) {
                item {
                    SectionTitle(stringResource(R.string.transcription_model_title))
                    SegmentedControl(
                        options = listOf(
                            TranscriptionMode.BUILT_IN to stringResource(R.string.transcription_builtin),
                            TranscriptionMode.API to stringResource(R.string.transcription_api),
                        ),
                        selected = settings.transcriptionMode,
                        onSelected = viewModel::setTranscriptionMode,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = stringResource(R.string.transcription_mode_caption),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 9.dp),
                    )
                    if (settings.transcriptionMode == TranscriptionMode.BUILT_IN) {
                        BuiltInModelSection(
                            modelManager = modelManager,
                            selectedId = settings.sttModelId,
                            onSelect = viewModel::setSttModel,
                        )
                    }
                }
                if (settings.transcriptionMode == TranscriptionMode.API) {
                    item {
                        AiSettingsSection(
                            viewModel = viewModel,
                            aiSettings = speechSettings,
                            speech = true,
                            textSettings = aiSettings,
                            showHeader = false,
                        )
                    }
                }
                }

                if (current == SettingsTab.DATA) {
                item {
                    SectionTitle(stringResource(R.string.data_section))
                    DataRow(
                        icon = Icons.Rounded.DeleteOutline,
                        title = stringResource(R.string.trash),
                        onClick = onOpenTrash,
                    )
                    DataRow(
                        icon = Icons.Rounded.DeleteSweep,
                        title = stringResource(R.string.clear_history),
                        onClick = { clearConfirm = true },
                    )
                }
                }

                if (current == SettingsTab.AI) {
                item {
                    SectionTitle(stringResource(R.string.prompts_section))
                    PromptEditorRow(
                        title = stringResource(R.string.prompt_summary),
                        value = settings.summaryPrompt,
                        defaultValue = AiPrompts.SUMMARY,
                        onSave = viewModel::setSummaryPrompt,
                    )
                    PromptEditorRow(
                        title = stringResource(R.string.prompt_highlights),
                        value = settings.highlightsPrompt,
                        defaultValue = AiPrompts.HIGHLIGHTS,
                        onSave = viewModel::setHighlightsPrompt,
                    )
                    PromptEditorRow(
                        title = stringResource(R.string.prompt_normalize),
                        value = settings.normalizePrompt,
                        defaultValue = AiPrompts.NORMALIZE,
                        onSave = viewModel::setNormalizePrompt,
                    )
                    Text(
                        text = stringResource(R.string.prompt_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                }

                if (current == SettingsTab.DATA) {
                item {
                    SectionTitle(stringResource(R.string.update_section))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(onClick = updateChecker::check) {
                            Text(
                                stringResource(
                                    if (updateState == UpdateState.Checking) {
                                        R.string.update_checking
                                    } else {
                                        R.string.update_check
                                    },
                                ),
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        when (val current = updateState) {
                            is UpdateState.Available -> {
                                val downloading = (installState as? UpdateInstallState.Downloading)
                                    ?.takeIf { it.version == current.info.version }
                                val failed = (installState as? UpdateInstallState.Failed)
                                    ?.takeIf { it.version == current.info.version }
                                TextButton(
                                    onClick = {
                                        if (downloading == null) {
                                            updateInstaller.install(current.info)
                                        }
                                    },
                                    enabled = downloading == null,
                                ) {
                                    Text(
                                        when {
                                            downloading != null -> stringResource(
                                                R.string.update_downloading,
                                                downloading.percent,
                                            )
                                            failed != null -> stringResource(R.string.update_retry)
                                            else -> stringResource(
                                                R.string.update_available,
                                                current.info.version,
                                            )
                                        },
                                        color = if (downloading != null) {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        } else {
                                            MaterialTheme.colorScheme.primary
                                        },
                                    )
                                }
                            }

                            UpdateState.UpToDate -> Text(
                                text = stringResource(R.string.update_latest),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )

                            is UpdateState.Error -> Text(
                                text = stringResource(R.string.update_error),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                            )

                            else -> Unit
                        }
                    }
                }

                item {
                    Text(
                        text = stringResource(R.string.version, BuildConfig.VERSION_NAME),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                    )
                }
                }
                }
            }
        }

        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 20.dp),
        )
    }

    if (clearConfirm) {
        AlertDialog(
            onDismissRequest = { clearConfirm = false },
            title = { Text(stringResource(R.string.clear_history_title)) },
            text = { Text(stringResource(R.string.clear_history_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        clearConfirm = false
                        scope.launch {
                            sessionRepository.trashAll()
                            snackbar.showSnackbar(historyCleared)
                        }
                    },
                ) {
                    Text(
                        text = stringResource(R.string.clear_history),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { clearConfirm = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

private fun formatGain(gain: Float): String = when {
    gain > 1.001f -> "+${((gain - 1f) * 100).roundToInt()}%"
    gain < 0.999f -> "−${((1f - gain) * 100).roundToInt()}%"
    else -> "0%"
}

@Composable
private fun PromptEditorRow(
    title: String,
    value: String,
    defaultValue: String,
    onSave: (String) -> Unit,
) {
    val effective = value.ifBlank { defaultValue }
    var open by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf(effective) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                text = effective
                open = true
            }
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = effective.lineSequence().first(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = stringResource(R.string.prompt_edit),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(title) },
            text = {
                Column {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        minLines = 6,
                        maxLines = 12,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = stringResource(R.string.prompt_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onSave(text.trim().takeIf { it != defaultValue }.orEmpty())
                        open = false
                    },
                ) { Text(stringResource(R.string.save)) }
            },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = {
                            onSave("")
                            open = false
                        },
                    ) { Text(stringResource(R.string.prompt_reset)) }
                    TextButton(onClick = { open = false }) {
                        Text(stringResource(R.string.cancel))
                    }
                }
            },
        )
    }
}

@Composable
private fun BuiltInModelSection(
    modelManager: SttModelManager,
    selectedId: String,
    onSelect: (String) -> Unit,
) {
    val states by modelManager.states.collectAsStateWithLifecycle()
    var deleteTarget by remember { mutableStateOf<String?>(null) }

    Column(Modifier.padding(top = 4.dp)) {
        LocalModels.all.forEach { model ->
            val state = states[model.id] ?: SttModelState()
            GlassSurface(
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelect(model.id) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(
                        selected = model.id == selectedId,
                        onClick = { onSelect(model.id) },
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "${model.name} · ${model.approxMb} МБ",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = model.description,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                        if (!model.livePreview) {
                            Text(
                                text = stringResource(R.string.stt_model_live_off),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f),
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                    }
                }
                when {
                    state.downloading -> {
                        LinearProgressIndicator(
                            progress = { state.progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp),
                        )
                        Text(
                            text = stringResource(
                                R.string.gigaam_downloading,
                                (state.progress * 100).roundToInt(),
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }

                    state.ready -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = stringResource(R.string.stt_model_ready),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = { deleteTarget = model.id }) {
                                Text(
                                    text = stringResource(R.string.stt_model_delete),
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }

                    else -> {
                        state.error?.let { error ->
                            Text(
                                text = error,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(top = 6.dp),
                            )
                        }
                        TextButton(
                            onClick = { modelManager.startDownload(model) },
                            modifier = Modifier.padding(top = 2.dp),
                        ) {
                            Text(
                                stringResource(
                                    if (state.error != null) {
                                        R.string.gigaam_retry
                                    } else {
                                        R.string.stt_model_download
                                    },
                                ),
                            )
                        }
                    }
                }
            }
        }
    }

    deleteTarget?.let { id ->
        val model = LocalModels.byId(id)
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(stringResource(R.string.stt_model_delete_title)) },
            text = { Text(stringResource(R.string.stt_model_delete_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        modelManager.delete(model)
                        deleteTarget = null
                    },
                ) {
                    Text(
                        text = stringResource(R.string.stt_model_delete),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun SectionTitle(text: String) {    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        letterSpacing = 1.2.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 22.dp, bottom = 10.dp),
    )
}

@Composable
private fun SectionHeader(title: String, badge: String) {
    val colors = LocalEchoesColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 18.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            letterSpacing = 1.2.sp,
            color = colors.muted,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = badge,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
            ),
            color = colors.muted,
            modifier = Modifier
                .clip(CircleShape)
                .background(colors.glass2)
                .border(1.dp, colors.line, CircleShape)
                .padding(horizontal = 9.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun PaletteGrid(
    selected: Palette,
    onSelected: (Palette) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Palette.entries.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { palette ->
                    PaletteCard(
                        palette = palette,
                        selected = palette == selected,
                        onClick = { onSelected(palette) },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun PaletteCard(
    palette: Palette,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalEchoesColors.current
    val ui = palette.toUiPalette().dark
    val shape = RoundedCornerShape(20.dp)
    val ringShape = RoundedCornerShape(22.dp)
    Box(
        modifier = modifier
            .then(
                if (selected) {
                    Modifier
                        .border(2.dp, colors.text, ringShape)
                        .padding(2.dp)
                } else {
                    Modifier
                },
            )
            .height(60.dp)
            .clip(shape)
            .background(Brush.linearGradient(listOf(ui.accent2, ui.accent, ui.accent3)))
            .clickable(onClick = onClick),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(listOf(Color(0x05000000), Color(0x42000000))),
                ),
        )
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 11.dp, vertical = 9.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(
                text = palette.name.lowercase().replaceFirstChar { it.uppercase() },
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(Color.White),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = Color(0xFF141310),
                        modifier = Modifier.size(12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun DataRow(
    icon: ImageVector,
    title: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.weight(1f))
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}
