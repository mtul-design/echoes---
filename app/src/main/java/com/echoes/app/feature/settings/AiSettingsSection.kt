package com.echoes.app.feature.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.echoes.app.R
import com.echoes.app.core.ai.AiConnection
import com.echoes.app.core.ai.AiSettings
import com.echoes.app.ui.components.EchoDialog
import com.echoes.app.ui.components.EchoPrimaryButton
import com.echoes.app.ui.components.GlassSurface
import com.echoes.app.ui.components.SettingsCardHeader
import com.echoes.app.ui.components.sheetHeight

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiSettingsSection(
    viewModel: SettingsViewModel,
    aiSettings: AiSettings,
    speech: Boolean,
    textSettings: AiSettings? = null,
    showHeader: Boolean = true,
) {
    var expandedId by remember { mutableStateOf(aiSettings.selected?.id) }
    var editorOpen by remember { mutableStateOf(false) }
    var editorTarget by remember { mutableStateOf<AiConnection?>(null) }
    var deleteTarget by remember { mutableStateOf<AiConnection?>(null) }
    val textModels by viewModel.models.collectAsStateWithLifecycle()
    val speechModels by viewModel.speechModels.collectAsStateWithLifecycle()
    val modelsState = if (speech) speechModels else textModels

    val openEditor: (AiConnection?) -> Unit = { target ->
        editorTarget = target
        editorOpen = true
        if (speech) viewModel.resetSpeechModels() else viewModel.resetModels()
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
    ) {
        if (showHeader) {
            SettingsCardHeader(
                title = stringResource(if (speech) R.string.stt_settings_title else R.string.ai_settings_title),
                subtitle = stringResource(if (speech) R.string.stt_settings_hint else R.string.ai_settings_hint),
            )
        }

        GlassSurface(
            onClick = { openEditor(null) },
            shape = RoundedCornerShape(28.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(17.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    text = stringResource(
                        if (speech) R.string.stt_add_connection else R.string.ai_add_connection,
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
        }

        if (aiSettings.connections.isEmpty()) {
            Text(
                text = stringResource(
                    if (speech) R.string.stt_no_connections else R.string.ai_no_connections,
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 12.dp),
            )
            val textConnection = textSettings?.selected
            if (
                speech &&
                textConnection != null &&
                textConnection.apiKey.isNotBlank() &&
                !textConnection.baseUrl.contains("anthropic.com", ignoreCase = true)
            ) {
                GlassSurface(
                    onClick = {
                        viewModel.addSpeechConnection(
                            name = "${textConnection.name} · STT",
                            baseUrl = textConnection.baseUrl,
                            apiKey = textConnection.apiKey,
                            model = defaultSpeechModel(textConnection.baseUrl),
                        )
                    },
                    shape = RoundedCornerShape(28.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Link,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(17.dp),
                        )
                        Spacer(Modifier.width(9.dp))
                        Text(
                            text = stringResource(R.string.stt_use_text_api),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.stt_use_text_api_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        } else {
            aiSettings.connections.forEach { connection ->
                AiConnectionCard(
                    connection = connection,
                    selected = aiSettings.selected?.id == connection.id,
                    expanded = expandedId == connection.id,
                    onToggle = {
                        expandedId = if (expandedId == connection.id) null else connection.id
                    },
                    onSelect = {
                        if (speech) {
                            viewModel.selectSpeechConnection(connection.id)
                        } else {
                            viewModel.selectConnection(connection.id)
                        }
                    },
                    onEdit = { openEditor(connection) },
                    onDelete = { deleteTarget = connection },
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }

    if (editorOpen) {
        AiConnectionEditorSheet(
            target = editorTarget,
            speech = speech,
            state = modelsState,
            onLoadModels = { connection ->
                if (speech) {
                    viewModel.loadSpeechModels(connection)
                } else {
                    viewModel.loadModels(connection)
                }
            },
            onDismiss = { editorOpen = false },
            onSave = { name, baseUrl, key, model ->
                val target = editorTarget
                if (target == null) {
                    if (speech) {
                        viewModel.addSpeechConnection(name, baseUrl, key, model)
                    } else {
                        viewModel.addConnection(name, baseUrl, key, model)
                    }
                } else {
                    if (speech) {
                        viewModel.updateSpeechConnection(target.id, name, baseUrl, key, model)
                    } else {
                        viewModel.updateConnection(target.id, name, baseUrl, key, model)
                    }
                }
                editorOpen = false
            },
        )
    }

    deleteTarget?.let { connection ->
        EchoDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(stringResource(R.string.ai_delete_title)) },
            text = { Text(stringResource(R.string.ai_delete_text)) },
            confirmButton = {
                DialogButton(
                    onClick = {
                        if (speech) {
                            viewModel.removeSpeechConnection(connection.id)
                        } else {
                            viewModel.removeConnection(connection.id)
                        }
                        deleteTarget = null
                    },
                ) {
                    Text(
                        text = stringResource(R.string.delete),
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
private fun AiConnectionCard(
    connection: AiConnection,
    selected: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(16.dp)
    val border = if (selected) {
        Modifier.border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f), shape)
    } else {
        Modifier
    }
    Box(modifier = modifier.then(border)) {
        GlassSurface(
            onClick = onToggle,
            shape = shape,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.ChatBubbleOutline,
                    contentDescription = null,
                    tint = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(9.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = connection.name,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = connection.model,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn(tween(160)) + expandVertically(tween(200)),
                exit = fadeOut(tween(110)) + shrinkVertically(tween(160)),
            ) {
                Column {
                    Text(
                        text = connection.baseUrl,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    Text(
                        text = stringResource(
                            if (connection.apiKey.isNotBlank()) R.string.ai_key_saved else R.string.ai_key_missing,
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        if (!selected) {
                            TextButton(onClick = onSelect) {
                                Text(stringResource(R.string.ai_select))
                            }
                        }
                        TextButton(onClick = onEdit) {
                            Text(stringResource(R.string.ai_models))
                        }
                        TextButton(onClick = onDelete) {
                            Text(
                                text = stringResource(R.string.delete),
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AiConnectionEditorSheet(
    target: AiConnection?,
    speech: Boolean,
    state: AiModelsUiState,
    onLoadModels: (AiConnection) -> Unit,
    onDismiss: () -> Unit,
    onSave: (name: String, baseUrl: String, key: String, model: String) -> Unit,
) {
    val presets = if (speech) SPEECH_PRESETS else TEXT_PRESETS
    val default = presets.first()
    var name by remember(target, speech) { mutableStateOf(target?.name ?: default.name) }
    var baseUrl by remember(target, speech) {
        mutableStateOf(target?.baseUrl ?: default.baseUrl)
    }
    var key by remember(target, speech) { mutableStateOf("") }
    var model by remember(target, speech) { mutableStateOf(target?.model ?: default.model) }
    var query by remember { mutableStateOf("") }
    val canSave = name.isNotBlank() && baseUrl.isNotBlank() && model.isNotBlank() &&
        (target != null || key.isNotBlank())

    fun currentConnection() = AiConnection(
        id = target?.id.orEmpty(),
        name = name,
        baseUrl = baseUrl,
        apiKey = key.ifBlank { target?.apiKey.orEmpty() },
        model = model,
    )

    ModalBottomSheet(
        modifier = Modifier.sheetHeight(),
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 18.dp),
        ) {
            Text(
                text = stringResource(
                    if (target == null) {
                        if (speech) R.string.stt_add_connection else R.string.ai_add_connection
                    } else {
                        R.string.ai_edit_connection
                    },
                ),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.ai_provider_presets),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
            ) {
                items(presets) { preset ->
                    FilterChip(
                        modifier = Modifier.heightIn(min = 48.dp),
                        selected = name == preset.name && baseUrl == preset.baseUrl,
                        onClick = {
                            name = preset.name
                            baseUrl = preset.baseUrl
                            model = preset.model
                        },
                        label = { Text(preset.label) },
                    )
                }
            }
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.ai_name)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
            )
            OutlinedTextField(
                value = baseUrl,
                onValueChange = { baseUrl = it },
                label = { Text(stringResource(R.string.ai_base_url)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
            )
            OutlinedTextField(
                value = key,
                onValueChange = { key = it },
                label = { Text(stringResource(R.string.ai_api_key)) },
                placeholder = {
                    if (target?.apiKey?.isNotBlank() == true) {
                        Text("••••••••••••")
                    }
                },
                supportingText = if (target?.apiKey?.isNotBlank() == true) {
                    {
                        Text(
                            stringResource(
                                R.string.ai_key_saved_mask,
                                maskKey(target.apiKey),
                            ),
                        )
                    }
                } else {
                    null
                },
                trailingIcon = if (target?.apiKey?.isNotBlank() == true) {
                    {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                } else {
                    null
                },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
            )
            OutlinedTextField(
                value = model,
                onValueChange = { model = it },
                label = { Text(stringResource(R.string.ai_model)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
            )
            TextButton(
                onClick = { onLoadModels(currentConnection()) },
                enabled = baseUrl.isNotBlank() && state !is AiModelsUiState.Loading,
            ) {
                Text(stringResource(R.string.ai_load_models))
            }
            when (state) {
                AiModelsUiState.Idle -> Unit
                AiModelsUiState.Loading -> {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                is AiModelsUiState.Error -> {
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                is AiModelsUiState.Loaded -> {
                    Text(
                        text = stringResource(R.string.ai_choose_one),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (baseUrl.contains("polza.ai", ignoreCase = true)) {
                        Text(
                            text = stringResource(R.string.ai_models_catalog_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text(stringResource(R.string.ai_search)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                    )
                    val filtered = state.models.filter {
                        query.isBlank() ||
                            it.id.contains(query, ignoreCase = true) ||
                            it.name.contains(query, ignoreCase = true)
                    }
                    val visible = if (query.isBlank()) filtered.take(30) else filtered
                    LazyColumn(modifier = Modifier.height(220.dp)) {
                        items(visible, key = { it.id }) { aiModel ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .selectable(aiModel.id == model, role = Role.RadioButton) { model = aiModel.id }
                                    .heightIn(min = 48.dp)
                                    .padding(vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = aiModel.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = aiModel.id,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (aiModel.id == model) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(15.dp),
                                    )
                                }
                            }
                        }
                    }
                    if (filtered.isEmpty()) {
                        Text(
                            text = stringResource(R.string.ai_no_models_found),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 12.dp),
                        )
                    } else if (query.isBlank() && filtered.size > visible.size) {
                        Text(
                            text = stringResource(R.string.ai_models_capped),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
            }
            Text(
                text = stringResource(R.string.ai_key_security),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
            EchoPrimaryButton(
                text = stringResource(R.string.save),
                onClick = { onSave(name, baseUrl, key, model) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                enabled = canSave,
            )
        }
    }
}

private data class ProviderPreset(
    val label: String,
    val name: String,
    val baseUrl: String,
    val model: String,
)

private fun defaultSpeechModel(baseUrl: String): String = when {
    baseUrl.contains("polza.ai", ignoreCase = true) -> "ai-sage/gigaam-v3"
    baseUrl.contains("groq.com", ignoreCase = true) -> "whisper-large-v3-turbo"
    else -> "whisper-1"
}

private fun maskKey(key: String): String =
    if (key.length <= 10) "••••••••" else key.take(4) + "••••••••" + key.takeLast(4)

private val TEXT_PRESETS = listOf(
    ProviderPreset("Polza AI", "Polza AI", "https://polza.ai/api/v1", "openai/gpt-4o"),
    ProviderPreset("OpenAI", "OpenAI", "https://api.openai.com/v1", "gpt-4o-mini"),
    ProviderPreset(
        "Anthropic",
        "Anthropic",
        "https://api.anthropic.com/v1",
        "claude-sonnet-4-5-20250929",
    ),
)

private val SPEECH_PRESETS = listOf(
    ProviderPreset(
        "GigaAM (RU)",
        "GigaAM",
        "https://polza.ai/api/v1",
        "ai-sage/gigaam-v3",
    ),
    ProviderPreset(
        "Polza AI",
        "Polza AI",
        "https://polza.ai/api/v1",
        "openai/whisper-large-v3-turbo",
    ),
    ProviderPreset("OpenAI", "OpenAI", "https://api.openai.com/v1", "whisper-1"),
    ProviderPreset(
        "Groq",
        "Groq",
        "https://api.groq.com/openai/v1",
        "whisper-large-v3-turbo",
    ),
)
