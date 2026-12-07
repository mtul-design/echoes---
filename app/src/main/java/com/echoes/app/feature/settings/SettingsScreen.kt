package com.echoes.app.feature.settings

import android.widget.Toast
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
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
import com.echoes.app.core.ai.AiSettingsRepository
import com.echoes.app.core.data.SettingsRepository
import com.echoes.app.core.model.Palette
import com.echoes.app.core.model.ThemeMode
import com.echoes.app.core.model.VizStyle
import com.echoes.app.ui.components.EchoPrimaryButton
import com.echoes.app.ui.components.GlassIconButton
import com.echoes.app.ui.components.GlassSurface
import com.echoes.app.ui.components.SegmentedControl
import com.echoes.app.ui.components.SwitchRow
import com.echoes.app.ui.theme.toUiPalette
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    settingsRepository: SettingsRepository,
    aiSettingsRepository: AiSettingsRepository,
    onBack: () -> Unit,
    onOpenSpike: (() -> Unit)?,
) {
    val viewModel: SettingsViewModel = viewModel(
        factory = SettingsViewModel.factory(settingsRepository, aiSettingsRepository),
    )
    val settings by viewModel.state.collectAsStateWithLifecycle()
    val aiSettings by viewModel.ai.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val soon = stringResource(R.string.coming_soon)
    val autoLabel = stringResource(R.string.language_auto).substringBefore("-")
    val russianLabel = stringResource(R.string.language_ru)
    val context = LocalContext.current
    val keySaved = stringResource(R.string.ai_key_saved_toast)
    val keyRemoved = stringResource(R.string.ai_key_removed_toast)
    var aiKeyInput by remember { mutableStateOf("") }
    var aiModelInput by remember { mutableStateOf("") }

    LaunchedEffect(aiSettings.model) {
        if (aiModelInput.isBlank()) aiModelInput = aiSettings.model
    }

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
                    Spacer(Modifier.height(10.dp))
                    PalettePreview()
                    Text(
                        text = stringResource(R.string.preview_caption),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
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
                    SectionTitle(stringResource(R.string.ai_settings_title))
                    Text(
                        text = stringResource(R.string.ai_settings_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (aiSettings.isConfigured) {
                        Text(
                            text = stringResource(R.string.ai_key_saved),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                    OutlinedTextField(
                        value = aiKeyInput,
                        onValueChange = { aiKeyInput = it },
                        label = { Text(stringResource(R.string.ai_key_label)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp),
                    )
                    OutlinedTextField(
                        value = aiModelInput,
                        onValueChange = { aiModelInput = it },
                        label = { Text(stringResource(R.string.ai_model_label)) },
                        singleLine = true,
                        supportingText = { Text(stringResource(R.string.ai_model_hint)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                    )
                    Text(
                        text = stringResource(R.string.ai_key_security),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    EchoPrimaryButton(
                        text = stringResource(R.string.save),
                        onClick = {
                            viewModel.saveAi(aiKeyInput, aiModelInput)
                            aiKeyInput = ""
                            Toast.makeText(context, keySaved, Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp),
                    )
                    if (aiSettings.isConfigured) {
                        TextButton(
                            onClick = {
                                viewModel.clearAiKey()
                                Toast.makeText(context, keyRemoved, Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = stringResource(R.string.ai_key_remove),
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }

                item {
                    SectionTitle(stringResource(R.string.data_section))
                    DataRow(
                        icon = Icons.Rounded.DeleteOutline,
                        title = stringResource(R.string.trash),
                        onClick = { scope.launch { snackbar.showSnackbar(soon) } },
                    )
                    DataRow(
                        icon = Icons.Rounded.DeleteSweep,
                        title = stringResource(R.string.clear_history),
                        onClick = { scope.launch { snackbar.showSnackbar(soon) } },
                    )
                }

                if (BuildConfig.DEBUG && onOpenSpike != null) {
                    item {
                        SectionTitle("Debug")
                        DataRow(
                            icon = Icons.Rounded.Mic,
                            title = stringResource(R.string.debug_asr),
                            onClick = onOpenSpike,
                        )
                    }
                }

                item {
                    Text(
                        text = stringResource(R.string.version),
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
}

@Composable
private fun SectionTitle(text: String) {
    Text(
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
private fun PalettePreview() {
    GlassSurface(
        shape = RoundedCornerShape(16.dp),
        contentPadding = PaddingValues(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        val primary = MaterialTheme.colorScheme.primary
        val secondary = MaterialTheme.colorScheme.secondary
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(secondary, primary))),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Mic,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PreviewLine(fraction = 0.7f)
                PreviewLine(fraction = 1f, accent = true)
                PreviewLine(fraction = 0.45f)
            }
        }
    }
}

@Composable
private fun PreviewLine(fraction: Float, accent: Boolean = false) {
    Box(
        modifier = Modifier
            .fillMaxWidth(fraction)
            .height(7.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(
                if (accent) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
                } else {
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                },
            ),
    )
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
