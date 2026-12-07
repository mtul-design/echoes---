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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.echoes.app.R
import com.echoes.app.core.ai.AiConnection
import com.echoes.app.core.ai.AiSettings
import com.echoes.app.ui.components.EchoPrimaryButton
import com.echoes.app.ui.components.GlassSurface

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiSettingsSection(
    viewModel: SettingsViewModel,
    aiSettings: AiSettings,
) {
    var expandedId by remember { mutableStateOf(aiSettings.selected?.id) }
    var editorOpen by remember { mutableStateOf(false) }
    var editorTarget by remember { mutableStateOf<AiConnection?>(null) }
    var modelsTarget by remember { mutableStateOf<AiConnection?>(null) }
    var deleteTarget by remember { mutableStateOf<AiConnection?>(null) }
    val modelsState by viewModel.models.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 22.dp),
    ) {
        Text(
            text = stringResource(R.string.ai_settings_title),
            style = MaterialTheme.typography.labelLarge,
            letterSpacing = 1.2.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = stringResource(R.string.ai_settings_hint),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
        Spacer(Modifier.width(4.dp))

        GlassSurface(
            onClick = {
                editorTarget = null
                editorOpen = true
            },
            shape = RoundedCornerShape(14.dp),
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
                    text = stringResource(R.string.ai_add_connection),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
        }

        if (aiSettings.connections.isEmpty()) {
            Text(
                text = stringResource(R.string.ai_no_connections),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 12.dp),
            )
        } else {
            aiSettings.connections.forEach { connection ->
                AiConnectionCard(
                    connection = connection,
                    selected = aiSettings.selected?.id == connection.id,
                    expanded = expandedId == connection.id,
                    onToggle = {
                        expandedId = if (expandedId == connection.id) null else connection.id
                    },
                    onSelect = { viewModel.selectConnection(connection.id) },
                    onEdit = {
                        editorTarget = connection
                        editorOpen = true
                    },
                    onModels = {
                        modelsTarget = connection
                        viewModel.loadModels(connection)
                    },
                    onDelete = { deleteTarget = connection },
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }

    if (editorOpen) {
        AiConnectionEditorSheet(
            target = editorTarget,
            onDismiss = { editorOpen = false },
            onSave = { name, baseUrl, key, model ->
                if (editorTarget == null) {
                    viewModel.addConnection(name, baseUrl, key, model)
                } else {
                    viewModel.updateConnection(editorTarget!!.id, name, baseUrl, key, model)
                }
                editorOpen = false
            },
        )
    }

    modelsTarget?.let { connection ->
        AiModelsPickerSheet(
            connection = connection,
            state = modelsState,
            onRetry = { viewModel.loadModels(connection) },
            onSelect = { modelId ->
                viewModel.updateConnection(connection.id, connection.name, connection.baseUrl, "", modelId)
                modelsTarget = null
            },
            onDismiss = { modelsTarget = null },
        )
    }

    deleteTarget?.let { connection ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(stringResource(R.string.ai_delete_title)) },
            text = { Text(stringResource(R.string.ai_delete_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.removeConnection(connection.id)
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
                TextButton(onClick = { deleteTarget = null }) {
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
    onModels: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(14.dp)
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
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = connection.model,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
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

            if (expanded) {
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
                Row(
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
                    TextButton(onClick = onModels) {
                        Text(stringResource(R.string.ai_models))
                    }
                    TextButton(onClick = onEdit) {
                        Text(stringResource(R.string.ai_edit))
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AiConnectionEditorSheet(
    target: AiConnection?,
    onDismiss: () -> Unit,
    onSave: (name: String, baseUrl: String, key: String, model: String) -> Unit,
) {
    var name by remember(target) { mutableStateOf(target?.name ?: "Polza AI") }
    var baseUrl by remember(target) { mutableStateOf(target?.baseUrl ?: AiSettings.DEFAULT_BASE_URL) }
    var key by remember(target) { mutableStateOf("") }
    var model by remember(target) { mutableStateOf(target?.model ?: AiSettings.DEFAULT_MODEL) }
    val canSave = name.isNotBlank() && baseUrl.isNotBlank() && model.isNotBlank() &&
        (target != null || key.isNotBlank())

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 18.dp),
        ) {
            Text(
                text = stringResource(
                    if (target == null) R.string.ai_add_connection else R.string.ai_edit_connection,
                ),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.ai_name)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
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
                        Text(stringResource(R.string.ai_key_keep_hint))
                    }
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
            Text(
                text = stringResource(R.string.ai_presets),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 10.dp),
            )
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
            ) {
                items(MODEL_PRESETS) { preset ->
                    FilterChip(
                        selected = model == preset.id,
                        onClick = { model = preset.id },
                        label = { Text(preset.label) },
                    )
                }
            }
            Text(
                text = stringResource(R.string.ai_key_security),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AiModelsPickerSheet(
    connection: AiConnection,
    state: AiModelsUiState,
    onRetry: () -> Unit,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 18.dp),
        ) {
            Text(
                text = "Модели ${connection.name}",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            when (state) {
                AiModelsUiState.Idle -> {
                    TextButton(onClick = onRetry) {
                        Text(stringResource(R.string.ai_load_models))
                    }
                }
                AiModelsUiState.Loading -> {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
                    )
                }
                is AiModelsUiState.Error -> {
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                    TextButton(onClick = onRetry) {
                        Text(stringResource(R.string.ai_retry))
                    }
                }
                is AiModelsUiState.Loaded -> {
                    Text(
                        text = stringResource(R.string.ai_available_count, state.models.size),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text(stringResource(R.string.ai_search)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                    )
                    val filtered = state.models.filter {
                        query.isBlank() ||
                            it.id.contains(query, ignoreCase = true) ||
                            it.name.contains(query, ignoreCase = true)
                    }
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 380.dp)
                            .padding(top = 6.dp),
                    ) {
                        items(filtered, key = { it.id }) { aiModel ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelect(aiModel.id) }
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = aiModel.name,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = aiModel.id,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (aiModel.id == connection.model) {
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
                }
            }
        }
    }
}

private data class ModelPreset(val label: String, val id: String)

private val MODEL_PRESETS = listOf(
    ModelPreset("Claude Sonnet", "anthropic/claude-sonnet-4-5-20250929"),
    ModelPreset("Claude Haiku", "anthropic/claude-3-5-haiku"),
    ModelPreset("GPT-4o mini", "openai/gpt-4o-mini"),
    ModelPreset("Gemini Flash", "google/gemini-2.5-flash"),
)
