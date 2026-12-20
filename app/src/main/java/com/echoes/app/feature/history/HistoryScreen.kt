package com.echoes.app.feature.history

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.echoes.app.R
import com.echoes.app.core.audio.RecordingController
import com.echoes.app.core.audio.RecordingState
import com.echoes.app.core.data.SessionRepository
import com.echoes.app.core.model.Session
import com.echoes.app.core.model.SessionSummary
import com.echoes.app.core.model.SortOrder
import com.echoes.app.feature.detail.ExportSheet
import com.echoes.app.ui.components.AuraSurface
import com.echoes.app.ui.components.DotMatrixText
import com.echoes.app.ui.components.EchoChip
import com.echoes.app.ui.components.EchoDialog
import com.echoes.app.ui.components.EmptyState
import com.echoes.app.ui.components.GlassIconButton
import com.echoes.app.ui.components.GlassSurface
import com.echoes.app.ui.components.RecordingChip
import com.echoes.app.ui.components.sheetHeight
import com.echoes.app.ui.formatDate
import com.echoes.app.ui.formatDuration
import com.echoes.app.ui.pluralRecords
import com.echoes.app.ui.theme.LocalEchoesColors
import com.echoes.app.ui.theme.auraForDuration
import com.echoes.app.ui.theme.auraStyle
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    sessionRepository: SessionRepository,
    recordingController: RecordingController,
    onBack: () -> Unit,
    onOpenSession: (String) -> Unit,
    onReturnToRecording: () -> Unit,
) {
    val viewModel: HistoryViewModel = viewModel(
        factory = HistoryViewModel.factory(sessionRepository, recordingController.sessionId),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val recordingState by recordingController.state.collectAsStateWithLifecycle()
    val recordingPreparing by recordingController.preparing.collectAsStateWithLifecycle()
    val recordingElapsed by recordingController.elapsedMs.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = LocalEchoesColors.current
    val recordingActive = recordingPreparing ||
        recordingState is RecordingState.Recording ||
        recordingState is RecordingState.Paused

    var more by remember { mutableStateOf<SessionSummary?>(null) }
    var exportTarget by remember { mutableStateOf<Session?>(null) }
    var renameTarget by remember { mutableStateOf<SessionSummary?>(null) }
    var renameText by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<SessionSummary?>(null) }

    val copied = stringResource(R.string.copied)
    val toTrash = stringResource(R.string.to_trash)
    val renameDone = stringResource(R.string.rename_done)

    val scale = LocalDensity.current.fontScale
    val editing = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val sortLabel = stringResource(
        if (state.sort == SortOrder.NEWEST) R.string.sort_newest else R.string.sort_oldest,
    )
    Box(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 16.dp),
        ) {
            if (!editing) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlassIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.back),
                        onClick = onBack,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.history_title),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.5).sp,
                            fontSize = 20.sp,
                        ),
                        color = colors.text,
                        modifier = Modifier.weight(1f),
                    )
                    if (recordingActive && scale <= 1.1f) {
                        RecordingChip(
                            elapsedMs = recordingElapsed,
                            onClick = onReturnToRecording,
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    GlassIconButton(
                        icon = Icons.Rounded.SwapVert,
                        contentDescription = stringResource(R.string.history_sort),
                        onClick = viewModel::toggleSort,
                        modifier = Modifier.semantics { stateDescription = sortLabel },
                    )
                }
                if (recordingActive && scale > 1.1f) {
                    RecordingChip(
                        elapsedMs = recordingElapsed,
                        onClick = onReturnToRecording,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }
            }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(154.dp * scale.coerceAtLeast(1f)),
                contentPadding = PaddingValues(bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    SearchField(
                        query = state.query,
                        onQueryChange = viewModel::setQuery,
                    )
                }
                if (state.items.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        if (state.query.isBlank()) {
                            EmptyState(
                                icon = Icons.Rounded.Mic,
                                title = stringResource(R.string.history_empty_title),
                                subtitle = stringResource(R.string.history_empty_subtitle),
                                actionLabel = stringResource(R.string.history_start),
                                onAction = onBack,
                            )
                        } else {
                            EmptyState(
                                icon = Icons.Rounded.Search,
                                title = stringResource(R.string.empty_search),
                                subtitle = stringResource(R.string.empty_search_hint),
                                actionLabel = stringResource(R.string.clear_search),
                                onAction = { viewModel.setQuery("") },
                            )
                        }
                    }
                } else {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Row {
                            EchoChip(
                                text = "${state.items.size} ${pluralRecords(state.items.size)} · ${formatDuration(state.items.sumOf { it.durationMs })}",
                                dot = true,
                            )
                        }
                    }
                    items(state.items, key = { it.id }) { session ->
                        HistoryCard(
                            modifier = Modifier.animateItem(
                                fadeInSpec = tween(160),
                                placementSpec = tween(220),
                                fadeOutSpec = tween(120),
                            ),
                            session = session,
                            onClick = { onOpenSession(session.id) },
                            onMore = { more = session },
                        )
                    }
                }
            }
        }
    }

    more?.let { session ->
        ModalBottomSheet(
            modifier = Modifier.sheetHeight(),
            onDismissRequest = { more = null },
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
                Text(
                    text = session.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${formatDate(session.createdAt)} · ${formatDuration(session.durationMs)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
                )
                SheetAction(Icons.Rounded.Edit, stringResource(R.string.rename)) {
                    renameTarget = session
                    renameText = session.title
                    more = null
                }
                SheetAction(Icons.Rounded.ContentCopy, stringResource(R.string.copy)) {
                    more = null
                    scope.launch {
                        val full = sessionRepository.observeSession(session.id).first()
                        copyText(context, full?.text ?: session.snippet)
                        Toast.makeText(context, copied, Toast.LENGTH_SHORT).show()
                    }
                }
                SheetAction(Icons.Rounded.Share, stringResource(R.string.share)) {
                    more = null
                    scope.launch {
                        val full = sessionRepository.observeSession(session.id).first()
                        shareText(
                            context,
                            full?.title ?: session.title,
                            full?.text ?: session.snippet,
                        )
                    }
                }
                SheetAction(Icons.Rounded.Download, stringResource(R.string.export)) {
                    more = null
                    scope.launch {
                        val session = sessionRepository.observeSession(session.id).first()
                        if (session != null) exportTarget = session
                    }
                }
                SheetAction(Icons.Rounded.DeleteOutline, stringResource(R.string.delete), danger = true) {
                    deleteTarget = session
                    more = null
                }
            }
        }
    }

    exportTarget?.let { session ->
        ExportSheet(
            title = session.title,
            text = session.text,
            createdAt = session.createdAt,
            durationMs = session.durationMs,
            onDismiss = { exportTarget = null },
        )
    }

    renameTarget?.let { session ->
        EchoDialog(
            onDismissRequest = { renameTarget = null },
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
                        viewModel.rename(session.id, renameText)
                        Toast.makeText(context, renameDone, Toast.LENGTH_SHORT).show()
                        renameTarget = null
                    },
                ) { Text(stringResource(R.string.save)) }
            },
            dismissButton = {
                DialogButton(onClick = { renameTarget = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    deleteTarget?.let { session ->
        EchoDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(stringResource(R.string.delete_title)) },
            text = { Text(stringResource(R.string.delete_text)) },
            confirmButton = {
                DialogButton(
                    onClick = {
                        viewModel.delete(session.id)
                        Toast.makeText(context, toTrash, Toast.LENGTH_SHORT).show()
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
private fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalEchoesColors.current
    val focus = LocalFocusManager.current
    val hint = stringResource(R.string.history_search)
    GlassSurface(
        shape = CircleShape,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = colors.dim,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(9.dp))
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.text),
                cursorBrush = SolidColor(colors.accent),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = hint }
                    .padding(vertical = 12.dp),
                decorationBox = { innerTextField ->
                    if (query.isEmpty()) {
                        Text(
                            text = hint,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.dim,
                        )
                    }
                    innerTextField()
                },
            )
            if (query.isNotEmpty()) {
                IconButton(
                    onClick = { onQueryChange("") },
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.clear_search),
                        tint = colors.muted,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryCard(
    modifier: Modifier,
    session: SessionSummary,
    onClick: () -> Unit,
    onMore: () -> Unit,
) {
    val kind = auraForDuration(session.durationMs)
    val style = auraStyle(kind)
    AuraSurface(
        kind = kind,
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        contentPadding = PaddingValues(start = 13.dp, end = 5.dp, top = 5.dp, bottom = 12.dp),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 104.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 80.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
            ) {
                Text(
                    text = session.title,
                    color = style.title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.2).sp,
                    lineHeight = 18.5.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(top = 8.dp),
                )
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = onMore),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = stringResource(R.string.history_more),
                        tint = style.title.copy(alpha = 0.75f),
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp, end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = formatDate(session.createdAt),
                    color = style.day,
                    fontSize = 10.5.sp,
                    lineHeight = 14.sp,
                )
                DotMatrixText(
                    text = formatDuration(session.durationMs),
                    height = 16.dp,
                    color = style.ink,
                    modifier = Modifier.align(Alignment.End),
                )
            }
        }
    }
}

@Composable
private fun SheetAction(
    icon: ImageVector,
    text: String,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = text,
                color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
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
