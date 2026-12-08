package com.echoes.app.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.echoes.app.core.ai.AiSettingsRepository
import com.echoes.app.core.data.SessionRepository
import com.echoes.app.core.data.SettingsRepository
import com.echoes.app.core.model.Palette
import com.echoes.app.core.model.ThemeMode
import com.echoes.app.core.model.TranscriptionMode
import com.echoes.app.core.model.VizStyle
import com.echoes.app.core.transcription.gigaam.GigaAmModelManager
import com.echoes.app.ui.components.EchoPrimaryButton
import com.echoes.app.ui.components.GlassIconButton
import com.echoes.app.ui.components.GlassSurface
import com.echoes.app.ui.components.SegmentedControl
import com.echoes.app.ui.components.SwitchRow
import com.echoes.app.ui.theme.toUiPalette
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    settingsRepository: SettingsRepository,
    sessionRepository: SessionRepository,
    aiSettingsRepository: AiSettingsRepository,
    aiModelsRepository: AiModelsRepository,
    speechSettingsRepository: AiSettingsRepository,
    speechModelsRepository: AiModelsRepository,
    modelManager: GigaAmModelManager,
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
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var clearConfirm by remember { mutableStateOf(false) }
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
                Text(
                    text = stringResource(R.string.settings),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 30.dp),
            ) {
                item {
                    SectionTitle(stringResource(R.string.appearance))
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
                    Text(
                        text = stringResource(R.string.viz_caption),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 9.dp),
                    )
                }

                item {
                    AiSettingsSection(viewModel = viewModel, aiSettings = aiSettings, speech = false)
                }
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
                        BuiltInModelSection(modelManager)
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
private fun BuiltInModelSection(modelManager: GigaAmModelManager) {
    val state by modelManager.state.collectAsStateWithLifecycle()
    GlassSurface(
        shape = RoundedCornerShape(16.dp),
        contentPadding = PaddingValues(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp),
    ) {
        Text(
            text = stringResource(R.string.gigaam_title),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = stringResource(R.string.gigaam_subtitle),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp),
        )
        when {
            state.ready -> {
                Text(
                    text = stringResource(R.string.gigaam_ready),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }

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

            else -> {
                Text(
                    text = state.error ?: stringResource(R.string.gigaam_download_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (state.error != null) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.padding(top = 6.dp),
                )
                TextButton(
                    onClick = modelManager::startDownload,
                    modifier = Modifier.padding(top = 2.dp),
                ) {
                    Text(
                        stringResource(
                            if (state.error != null) R.string.gigaam_retry else R.string.gigaam_download,
                        ),
                    )
                }
            }
        }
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
    val shape = RoundedCornerShape(15.dp)
    val border = if (selected) {
        Modifier.border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f), shape)
    } else {
        Modifier
    }
    Box(modifier = modifier.then(border)) {
        GlassSurface(
            onClick = onClick,
            shape = shape,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            val ui = palette.toUiPalette()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(ui.accent2, ui.accent))),
                )
                Spacer(Modifier.width(9.dp))
                Text(
                    text = palette.name.lowercase().replaceFirstChar { it.uppercase() },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.weight(1f))
                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp),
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
