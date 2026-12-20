package com.echoes.app.feature.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import com.echoes.app.core.model.SortOrder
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
import com.echoes.app.ui.components.AuraSettingsCard
import com.echoes.app.ui.components.EchoDialog
import com.echoes.app.ui.components.EchoPrimaryButton
import com.echoes.app.ui.components.EchoSwitch
import com.echoes.app.ui.components.GlassIconButton
import com.echoes.app.ui.components.SegmentedControl
import com.echoes.app.ui.components.SettingsBadge
import com.echoes.app.ui.components.SettingsCard
import com.echoes.app.ui.components.SettingsCardHeader
import com.echoes.app.ui.components.SettingsFooter
import com.echoes.app.ui.components.SettingsMeta
import com.echoes.app.ui.components.SettingsPillRow
import com.echoes.app.ui.components.SettingsProgress
import com.echoes.app.ui.components.SettingsStatus
import com.echoes.app.ui.components.Waveform
import com.echoes.app.ui.pluralRecords
import com.echoes.app.ui.theme.LocalEchoesColors
import com.echoes.app.ui.theme.toUiPalette
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    val colors = LocalEchoesColors.current
    val modelStates by modelManager.states.collectAsStateWithLifecycle()
    val activeSessions by sessionRepository.observeSessions("", SortOrder.NEWEST)
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val trashSessions by sessionRepository.observeTrash()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val context = LocalContext.current
    var storageBytes by remember { mutableStateOf(0L) }
    LaunchedEffect(activeSessions.size, trashSessions.size) {
        storageBytes = withContext(Dispatchers.IO) { dirSize(context.dataDir) }
    }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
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
                        text = stringResource(R.string.settings_app_version, BuildConfig.VERSION_NAME),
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
                    (slideInHorizontally(tween(220)) { direction * it / 8 } + fadeIn(tween(180))) togetherWith
                        (slideOutHorizontally(tween(180)) { -direction * it / 8 } + fadeOut(tween(140)))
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
                        SettingsCard {
                            SettingsCardHeader(
                                title = stringResource(R.string.settings_theme_title),
                                subtitle = stringResource(R.string.settings_theme_sub),
                                trailing = { SettingsBadge(stringResource(R.string.theme_aura_badge)) },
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
                        }
                    }
                    item {
                        SettingsCard(modifier = Modifier.padding(top = 10.dp)) {
                            SettingsCardHeader(
                                title = stringResource(R.string.settings_palette_title),
                                subtitle = stringResource(R.string.settings_palette_sub),
                                trailing = {
                                    SettingsMeta(
                                        settings.palette.name.lowercase()
                                            .replaceFirstChar { it.uppercase() },
                                    )
                                },
                            )
                            PaletteGrid(
                                selected = settings.palette,
                                onSelected = viewModel::setPalette,
                            )
                        }
                    }
                    item {
                        AuraSettingsCard(modifier = Modifier.padding(top = 10.dp)) {
                            SettingsCardHeader(
                                title = stringResource(R.string.settings_preview_title),
                                subtitle = stringResource(R.string.settings_preview_sub),
                                onAura = true,
                                trailing = {
                                    SettingsStatus(
                                        text = stringResource(R.string.settings_preview_live),
                                        active = true,
                                        onAura = true,
                                    )
                                },
                            )
                            SegmentedControl(
                                options = listOf(
                                    VizStyle.WAVES to stringResource(R.string.viz_waves),
                                    VizStyle.SPECTRUM to stringResource(R.string.viz_spectrum),
                                ),
                                selected = settings.viz,
                                onSelected = viewModel::setViz,
                                modifier = Modifier.fillMaxWidth(),
                                onAura = true,
                            )
                            Waveform(
                                level = 0.55f,
                                active = true,
                                viz = settings.viz,
                                waveColors = listOf(Color.White, colors.recB, colors.recC),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(96.dp)
                                    .padding(top = 10.dp),
                            )
                            Text(
                                text = stringResource(R.string.viz_caption),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0x99FFFFFF),
                                modifier = Modifier.padding(top = 6.dp),
                            )
                        }
                    }
                    item {
                        SettingsFooter(stringResource(R.string.settings_theme_footer))
                    }
                }

                if (current == SettingsTab.RECORD) {
                    item {
                        val builtIn = settings.transcriptionMode == TranscriptionMode.BUILT_IN
                        SettingsCard {
                            SettingsCardHeader(
                                title = stringResource(R.string.settings_mode_title),
                                subtitle = stringResource(R.string.settings_mode_sub),
                                trailing = {
                                    SettingsBadge(
                                        if (builtIn) stringResource(R.string.settings_offline) else "API",
                                    )
                                },
                            )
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
                                text = stringResource(
                                    if (builtIn) {
                                        R.string.settings_mode_builtin_note
                                    } else {
                                        R.string.settings_mode_api_note
                                    },
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.muted,
                                modifier = Modifier.padding(top = 9.dp),
                            )
                        }
                    }
                    item {
                        val apiMode = settings.transcriptionMode == TranscriptionMode.API
                        val localModel = LocalModels.byId(settings.sttModelId)
                        val localState = modelStates[localModel.id]
                        val localReady = localState?.ready == true
                        val speechConn = speechSettings.selected
                        val speechReady = speechConn != null && speechConn.apiKey.isNotBlank()
                        val progress = when {
                            apiMode -> if (speechReady) 1f else 0f
                            localReady -> 1f
                            else -> localState?.progress ?: 0f
                        }
                        AuraSettingsCard(modifier = Modifier.padding(top = 10.dp)) {
                            SettingsCardHeader(
                                title = stringResource(R.string.settings_model_title),
                                subtitle = stringResource(R.string.settings_model_sub),
                                onAura = true,
                                trailing = {
                                    SettingsStatus(
                                        text = stringResource(
                                            when {
                                                apiMode && speechReady -> R.string.settings_model_api_ready
                                                apiMode -> R.string.settings_model_api_not
                                                localReady -> R.string.settings_model_ready
                                                else -> R.string.settings_model_not_ready
                                            },
                                        ),
                                        active = if (apiMode) speechReady else localReady,
                                        onAura = true,
                                    )
                                },
                            )
                            Text(
                                text = if (apiMode) {
                                    speechConn?.name ?: "API"
                                } else {
                                    localModel.name
                                },
                                color = Color.White,
                                fontSize = 22.sp,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                letterSpacing = (-0.5).sp,
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = if (apiMode) {
                                        speechConn?.model ?: stringResource(R.string.settings_model_api_hint)
                                    } else {
                                        stringResource(R.string.model_size, localModel.approxMb) + " · " + if (localModel.livePreview) {
                                            stringResource(R.string.model_live)
                                        } else {
                                            stringResource(R.string.model_no_live)
                                        }
                                    },
                                    color = Color(0xADFFFFFF),
                                    fontSize = 10.5.sp,
                                    modifier = Modifier.weight(1f),
                                )
                                SettingsMeta(
                                    text = if (apiMode) {
                                        "API"
                                    } else {
                                        "${(progress * 100).roundToInt()}%"
                                    },
                                    onAura = true,
                                )
                            }
                            SettingsProgress(
                                progress = progress,
                                modifier = Modifier.padding(top = 9.dp, bottom = 2.dp),
                            )
                        }
                    }
                    item {
                        SettingsCard(modifier = Modifier.padding(top = 10.dp)) {
                            SettingsCardHeader(
                                title = stringResource(R.string.settings_mic_title),
                                subtitle = stringResource(R.string.settings_mic_sub),
                                trailing = {
                                    SettingsMeta(stringResource(R.string.settings_mic_meta))
                                },
                            )
                            Row(
                                verticalAlignment = Alignment.Bottom,
                                modifier = Modifier.padding(top = 2.dp),
                            ) {
                                Text(
                                    text = "×",
                                    color = colors.muted,
                                    fontSize = 14.sp,
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = formatGainMult(settings.micGain),
                                    color = colors.text,
                                    fontSize = 22.sp,
                                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                    letterSpacing = (-0.5).sp,
                                )
                                Spacer(Modifier.width(10.dp))
                                SettingsMeta(stringResource(R.string.settings_mic_live))
                            }
                            val micLabel = stringResource(R.string.settings_mic_title)
                            Slider(
                                value = settings.micGain,
                                onValueChange = viewModel::setMicGain,
                                valueRange = 0.5f..1.5f,
                                steps = 9,
                                colors = androidx.compose.material3.SliderDefaults.colors(
                                    thumbColor = colors.accent,
                                    activeTrackColor = colors.accent,
                                    inactiveTrackColor = colors.line,
                                ),
                                modifier = Modifier.fillMaxWidth().semantics { contentDescription = micLabel },
                            )
                        }
                    }
                    item {
                        val languageText = languageLabel(settings.language, autoLabel, russianLabel)
                        Column(
                            modifier = Modifier.padding(top = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            SettingsPillRow(
                                title = stringResource(R.string.live_text),
                                checked = settings.liveText,
                                onCheckedChange = viewModel::setLiveText,
                            )
                            SettingsPillRow(
                                title = stringResource(R.string.save_audio),
                                checked = settings.saveAudio,
                                onCheckedChange = viewModel::setSaveAudio,
                            )
                            SettingsPillRow(
                                title = stringResource(R.string.auto_title),
                                checked = settings.autoTitle,
                                onCheckedChange = viewModel::setAutoTitle,
                            )
                            SettingsPillRow(
                                icon = Icons.Rounded.Language,
                                title = stringResource(R.string.settings_language_row),
                                trailing = {
                                    SettingsMeta(languageText)
                                },
                                onClick = {
                                    viewModel.setLanguage(
                                        when (settings.language) {
                                            "auto" -> "ru"
                                            "ru" -> "en"
                                            else -> "auto"
                                        },
                                    )
                                },
                            )
                        }
                    }
                    item {
                        SettingsFooter(stringResource(R.string.settings_record_footer))
                    }
                }

                if (current == SettingsTab.AI) {
                    item {
                        SettingsCard {
                            AiSettingsSection(
                                viewModel = viewModel,
                                aiSettings = aiSettings,
                                speech = false,
                            )
                        }
                    }
                    if (settings.transcriptionMode == TranscriptionMode.API) {
                        item {
                            SettingsCard(modifier = Modifier.padding(top = 10.dp)) {
                                AiSettingsSection(
                                    viewModel = viewModel,
                                    aiSettings = speechSettings,
                                    speech = true,
                                    textSettings = aiSettings,
                                )
                            }
                        }
                    }
                    item {
                        SettingsCard(modifier = Modifier.padding(top = 10.dp)) {
                            SettingsCardHeader(
                                title = stringResource(R.string.prompts_section),
                                subtitle = stringResource(R.string.settings_prompts_sub),
                                trailing = { SettingsMeta("3") },
                            )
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
                                color = colors.muted,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        }
                    }
                    item {
                        SettingsFooter(stringResource(R.string.settings_ai_footer))
                    }
                }

                if (current == SettingsTab.DATA) {
                    item {
                        val kb = storageBytes / 1024.0
                        val mb = kb / 1024.0
                        val gb = mb / 1024.0
                        val (number, unit) = when {
                            gb >= 1.0 -> "%.1f".format(gb) to stringResource(R.string.storage_gb)
                            mb >= 1.0 -> "%.0f".format(mb) to stringResource(R.string.storage_mb)
                            else -> maxOf(1, kb.roundToInt()).toString() to stringResource(R.string.storage_kb)
                        }
                        val readyModels = LocalModels.all.count { modelStates[it.id]?.ready == true }
                        AuraSettingsCard {
                            SettingsCardHeader(
                                title = stringResource(R.string.settings_storage_title),
                                subtitle = stringResource(R.string.settings_storage_sub),
                                onAura = true,
                                trailing = {
                                    SettingsMeta(
                                        text = stringResource(
                                            R.string.settings_storage_models,
                                            readyModels,
                                            LocalModels.all.size,
                                        ),
                                        onAura = true,
                                    )
                                },
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Bottom,
                            ) {
                                Text(
                                    text = number,
                                    color = Color.White,
                                    fontSize = 24.sp,
                                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                    letterSpacing = (-0.7).sp,
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = unit,
                                    color = Color(0x9EFFFFFF),
                                    fontSize = 11.sp,
                                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                                    modifier = Modifier.padding(bottom = 3.dp),
                                )
                                Spacer(Modifier.weight(1f))
                                Text(
                                    text = stringResource(R.string.settings_storage_on_device),
                                    color = Color(0x9EFFFFFF),
                                    fontSize = 10.5.sp,
                                    modifier = Modifier.padding(bottom = 3.dp),
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_storage_records, activeSessions.size),
                                    color = Color(0xADFFFFFF),
                                    fontSize = 10.5.sp,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = stringResource(R.string.settings_storage_trash, trashSessions.size),
                                    color = Color(0xADFFFFFF),
                                    fontSize = 10.5.sp,
                                )
                            }
                        }
                    }
                    item {
                        SettingsCard(modifier = Modifier.padding(top = 10.dp)) {
                            val readyModels = LocalModels.all.count { modelStates[it.id]?.ready == true }
                            SettingsCardHeader(
                                title = stringResource(R.string.settings_models_title),
                                subtitle = stringResource(R.string.settings_models_sub),
                                trailing = {
                                    SettingsMeta(
                                        stringResource(
                                            R.string.settings_models_count,
                                            readyModels,
                                            LocalModels.all.size,
                                        ),
                                    )
                                },
                            )
                            BuiltInModelSection(
                                modelManager = modelManager,
                                selectedId = settings.sttModelId,
                                onSelect = viewModel::setSttModel,
                            )
                        }
                    }
                    item {
                        Column(
                            modifier = Modifier.padding(top = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            SettingsPillRow(
                                icon = Icons.Rounded.DeleteOutline,
                                title = stringResource(R.string.trash),
                                onClick = onOpenTrash,
                                trailing = {
                                    if (trashSessions.isNotEmpty()) {
                                        SettingsMeta(
                                            "${trashSessions.size} ${pluralRecords(trashSessions.size)}",
                                        )
                                    }
                                },
                            )
                            SettingsPillRow(
                                icon = Icons.Rounded.DeleteSweep,
                                title = stringResource(R.string.clear_history),
                                onClick = { clearConfirm = true },
                                danger = true,
                            )
                        }
                    }
                    item {
                        SettingsCard(modifier = Modifier.padding(top = 10.dp)) {
                            SettingsCardHeader(
                                title = stringResource(R.string.update_section),
                                subtitle = stringResource(
                                    R.string.settings_updates_version,
                                    BuildConfig.VERSION_NAME,
                                ),
                            )
                            SettingsPillRow(
                                icon = Icons.Rounded.SystemUpdate,
                                title = stringResource(
                                    if (updateState == UpdateState.Checking) {
                                        R.string.update_checking
                                    } else {
                                        R.string.update_check
                                    },
                                ),
                                onClick = updateChecker::check,
                                showChevron = false,
                                trailing = { SettingsMeta(BuildConfig.VERSION_NAME) },
                            )
                            when (val current = updateState) {
                                is UpdateState.Available -> {
                                    val downloading = (installState as? UpdateInstallState.Downloading)
                                        ?.takeIf { it.version == current.info.version }
                                    val failed = (installState as? UpdateInstallState.Failed)
                                        ?.takeIf { it.version == current.info.version }
                                    EchoPrimaryButton(
                                        text = when {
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
                                        onClick = {
                                            if (downloading == null) {
                                                updateInstaller.install(current.info)
                                            }
                                        },
                                        enabled = downloading == null,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 10.dp),
                                    )
                                }

                                UpdateState.UpToDate -> Text(
                                    text = stringResource(R.string.update_latest),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.muted,
                                    modifier = Modifier.padding(top = 9.dp),
                                )

                                is UpdateState.Error -> Text(
                                    text = stringResource(R.string.update_error),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.padding(top = 9.dp),
                                )

                                else -> Unit
                            }
                        }
                    }
                    item {
                        SettingsFooter(stringResource(R.string.settings_data_footer))
                    }
                    item {
                        Text(
                            text = stringResource(R.string.version, BuildConfig.VERSION_NAME),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.dim,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp),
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
                .safeDrawingPadding()
                .padding(bottom = 20.dp),
        )
    }

    if (clearConfirm) {
        EchoDialog(
            onDismissRequest = { clearConfirm = false },
            title = { Text(stringResource(R.string.clear_history_title)) },
            text = { Text(stringResource(R.string.clear_history_text)) },
            confirmButton = {
                DialogButton(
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
                DialogButton(onClick = { clearConfirm = false }) {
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

private fun formatGainMult(gain: Float): String = "%.1f".format(gain)

private fun languageLabel(language: String, auto: String, russian: String): String = when (language) {
    "ru" -> russian
    "en" -> "English"
    else -> auto
}

private fun dirSize(file: File): Long {
    if (!file.exists()) return 0L
    return file.walkTopDown().filter { it.isFile }.sumOf { it.length() }
}

@Composable
private fun PromptEditorRow(
    title: String,
    value: String,
    defaultValue: String,
    onSave: (String) -> Unit,
) {
    val effective = value.ifBlank { defaultValue }
    val colors = LocalEchoesColors.current
    var open by rememberSaveable { mutableStateOf(false) }
    var text by rememberSaveable { mutableStateOf(effective) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button) {
                text = effective
                open = true
            }
            .padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = colors.text,
                fontSize = 13.sp,
                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
            )
            Text(
                text = effective.lineSequence().first(),
                color = colors.muted,
                fontSize = 10.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text = stringResource(R.string.prompt_edit),
            style = MaterialTheme.typography.labelSmall,
            color = colors.accent,
        )
    }
    HorizontalDivider(color = colors.line2)

    if (open) {
        EchoDialog(
            onDismissRequest = { open = false },
            title = { Text(title) },
            text = {
                Column {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        minLines = 3,
                        maxLines = 8,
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
                DialogButton(
                    onClick = {
                        onSave(text.trim().takeIf { it != defaultValue }.orEmpty())
                        open = false
                    },
                ) { Text(stringResource(R.string.save)) }
            },
            dismissButton = {
                FlowRow {
                    DialogButton(
                        onClick = {
                            onSave("")
                            open = false
                        },
                    ) { Text(stringResource(R.string.prompt_reset)) }
                    DialogButton(onClick = { open = false }) {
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
    val colors = LocalEchoesColors.current
    var deleteTarget by remember { mutableStateOf<String?>(null) }

    Column(Modifier.selectableGroup()) {
        LocalModels.all.forEachIndexed { index, model ->
            val state = states[model.id] ?: SttModelState()
            val ready = state.ready
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                maxItemsInEachRow = if (LocalDensity.current.fontScale > 1.25f) 1 else 2,
                itemVerticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            ) {
                Row(
                    Modifier.weight(1f)
                        .selectable(
                            selected = model.id == selectedId,
                            role = Role.RadioButton,
                            onClick = { onSelect(model.id) },
                        )
                        .heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    EchoSwitch(
                        checked = model.id == selectedId,
                        onCheckedChange = null,
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = model.name,
                            color = colors.text,
                            fontSize = 12.5.sp,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                            letterSpacing = (-0.1).sp,
                        )
                        Text(
                            text = stringResource(R.string.model_size, model.approxMb) +
                                if (model.livePreview) " · " + stringResource(R.string.model_live) else "",
                            color = colors.muted,
                            fontSize = 10.sp,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                        if (ready && model.id != LocalModels.GIGAAM.id) {
                            Text(
                                text = stringResource(R.string.stt_model_ready),
                                color = colors.accent,
                                fontSize = 9.5.sp,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                        if (state.downloading) {
                            SettingsProgress(
                                progress = state.progress,
                                onAura = false,
                                modifier = Modifier.padding(top = 6.dp),
                            )
                            Text(
                                text = stringResource(
                                    R.string.gigaam_downloading,
                                    (state.progress * 100).roundToInt(),
                                ),
                                color = colors.muted,
                                fontSize = 9.5.sp,
                                modifier = Modifier.padding(top = 3.dp),
                            )
                        }
                        state.error?.let { error ->
                            Text(
                                text = error,
                                color = colors.danger,
                                fontSize = 9.5.sp,
                                modifier = Modifier.padding(top = 3.dp),
                            )
                        }
                    }
                }
                when {
                    ready -> {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(colors.yellow)
                                .then(
                                    if (model.id == LocalModels.GIGAAM.id) {
                                        Modifier
                                    } else {
                                        Modifier.clickable(role = Role.Button) { deleteTarget = model.id }
                                    },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (model.id == LocalModels.GIGAAM.id) {
                                    Icons.Rounded.Check
                                } else {
                                    Icons.Rounded.DeleteOutline
                                },
                                contentDescription = if (model.id == LocalModels.GIGAAM.id) {
                                    stringResource(R.string.stt_model_ready)
                                } else {
                                    stringResource(R.string.stt_model_delete)
                                },
                                tint = Color(0xFF141310),
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                    state.downloading -> {
                        SettingsMeta("${(state.progress * 100).roundToInt()}%")
                    }
                    else -> {
                        Box(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.verticalGradient(listOf(colors.btnTop, colors.btnBottom)),
                                )
                                .clickable(role = Role.Button) { modelManager.startDownload(model) }
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(
                                    if (state.error != null) {
                                        R.string.gigaam_retry
                                    } else {
                                        R.string.stt_model_download
                                    },
                                ),
                                color = colors.btnInk,
                                fontSize = 11.sp,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
            if (index < LocalModels.all.lastIndex) {
                HorizontalDivider(color = colors.line2)
            }
        }
    }

    deleteTarget?.let { id ->
        val model = LocalModels.byId(id)
        EchoDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(stringResource(R.string.stt_model_delete_title)) },
            text = { Text(stringResource(R.string.stt_model_delete_text)) },
            confirmButton = {
                DialogButton(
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
                DialogButton(onClick = { deleteTarget = null }) {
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
    val columns = if (LocalDensity.current.fontScale > 1.3f) 1 else 2
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Palette.entries.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { palette ->
                    PaletteCard(
                        palette = palette,
                        selected = palette == selected,
                        onClick = { onSelected(palette) },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (row.size < columns) Spacer(Modifier.weight(1f))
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
    val outline by animateColorAsState(
        if (selected) colors.text else Color.Transparent,
        tween(160),
        label = "paletteSelection",
    )
    Box(
        modifier = modifier
            .border(2.dp, outline, ringShape)
            .padding(2.dp)
            .height(60.dp)
            .clip(shape)
            .background(Brush.linearGradient(listOf(ui.accent2, ui.accent, ui.accent3)))
            .selectable(selected, role = Role.RadioButton, onClick = onClick),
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
