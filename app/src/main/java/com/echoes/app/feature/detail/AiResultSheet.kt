package com.echoes.app.feature.detail

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.echoes.app.R
import com.echoes.app.core.ai.AiAction
import com.echoes.app.core.ai.AiClient
import com.echoes.app.core.ai.AiResult

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiResultSheet(
    action: AiAction,
    transcript: String,
    aiClient: AiClient,
    summaryPrompt: String = "",
    highlightsPrompt: String = "",
    normalizePrompt: String = "",
    savedResult: String? = null,
    onSave: ((String) -> Unit)? = null,
    onApply: ((String) -> Unit)? = null,
    onDismiss: () -> Unit,
    onHandoff: () -> Unit,
) {
    val context = LocalContext.current
    var result by remember { mutableStateOf<AiResult?>(null) }
    var attempt by remember { mutableStateOf(0) }
    var fromSaved by remember { mutableStateOf(savedResult != null) }
    var saved by remember { mutableStateOf(false) }
    val copied = stringResource(R.string.ai_result_copied)

    LaunchedEffect(action, transcript, attempt, fromSaved) {
        if (fromSaved) {
            result = savedResult?.let { AiResult.Success(it) }
            return@LaunchedEffect
        }
        result = null
        saved = false
        result = aiClient.generate(
            action = action,
            transcript = transcript,
            summaryPrompt = summaryPrompt,
            highlightsPrompt = highlightsPrompt,
            normalizePrompt = normalizePrompt,
        )
    }

    LaunchedEffect(result, fromSaved) {
        val current = result
        if (!fromSaved && current is AiResult.Success && current.text.isNotBlank() && onSave != null) {
            onSave(current.text)
            saved = true
        }
    }

    ModalBottomSheet(

        modifier = Modifier.heightIn(max = LocalConfiguration.current.screenHeightDp.dp * 0.9f),
        onDismissRequest = onDismiss,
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
                text = stringResource(
                    when (action) {
                        AiAction.SUMMARY -> R.string.ai_summary
                        AiAction.HIGHLIGHTS -> R.string.ai_highlights
                        AiAction.NORMALIZE -> R.string.ai_normalize
                    },
                ),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (fromSaved || saved) {
                Text(
                    text = stringResource(R.string.insight_saved),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }

            when (val current = result) {
                null -> {
                    Row(
                        modifier = Modifier.padding(vertical = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                        )
                        Text(
                            text = stringResource(R.string.ai_thinking),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                is AiResult.Success -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 10.dp),
                    ) {
                        Text(
                            text = current.text,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (onApply != null) {
                            TextButton(
                                onClick = {
                                    onApply(current.text)
                                    onDismiss()
                                },
                            ) { Text(stringResource(R.string.ai_apply)) }
                        }
                        TextButton(
                            onClick = {
                                fromSaved = false
                                attempt++
                            },
                        ) { Text(stringResource(R.string.ai_regenerate)) }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("ECHOES", current.text))
                                Toast.makeText(context, copied, Toast.LENGTH_SHORT).show()
                            },
                        ) { Text(stringResource(R.string.ai_copy_result)) }
                        TextButton(onClick = onDismiss) {
                            Text(stringResource(R.string.ai_close))
                        }
                    }
                }

                is AiResult.Error -> {
                    Text(
                        text = current.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = { attempt++ }) {
                            Text(stringResource(R.string.ai_retry))
                        }
                        TextButton(onClick = onHandoff) {
                            Text(stringResource(R.string.ai_handoff))
                        }
                    }
                }

                AiResult.NotConfigured -> {
                    Text(
                        text = stringResource(R.string.ai_not_configured),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                    TextButton(onClick = onHandoff) {
                        Text(stringResource(R.string.ai_handoff))
                    }
                }
            }
        }
    }
}
