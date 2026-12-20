package com.echoes.app.feature.detail

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.echoes.app.R
import com.echoes.app.core.ai.AiAction
import com.echoes.app.core.ai.buildAiPrompt

private data class AiApp(val label: String, val packageName: String)

private val KNOWN_AI_APPS = listOf(
    AiApp("Claude", "com.anthropic.claude"),
    AiApp("ChatGPT", "com.openai.chatgpt"),
    AiApp("Qwen", "com.tongyi.intl"),
    AiApp("Qwen", "ai.qwenlm.chat.android"),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiHandoffSheet(
    action: AiAction,
    transcript: String,
    summaryPrompt: String = "",
    highlightsPrompt: String = "",
    normalizePrompt: String = "",
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val packageManager = context.packageManager
    val actionLabel = stringResource(
        when (action) {
            AiAction.SUMMARY -> R.string.ai_summary
            AiAction.HIGHLIGHTS -> R.string.ai_highlights
            AiAction.NORMALIZE -> R.string.ai_normalize
        },
    )
    val installed = remember {
        KNOWN_AI_APPS
            .filter { packageManager.getLaunchIntentForPackage(it.packageName) != null }
            .distinctBy { it.label }
    }
    val prompt = remember(action, transcript, summaryPrompt, highlightsPrompt, normalizePrompt) {
        buildAiPrompt(
            action = action,
            transcript = transcript,
            summaryPrompt = summaryPrompt,
            highlightsPrompt = highlightsPrompt,
            normalizePrompt = normalizePrompt,
        )
    }
    val copiedMessage = stringResource(R.string.ai_copied)

    fun copyPrompt() {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("ECHOES", prompt))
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
                .padding(bottom = 18.dp),
        ) {
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.ai_sheet_title),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 2.dp),
            )
            Text(
                text = stringResource(R.string.ai_sheet_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
            )

            installed.forEach { app ->
                AiSheetAction(
                    icon = Icons.Rounded.ChatBubbleOutline,
                    text = app.label,
                ) {
                    copyPrompt()
                    openAiApp(context, app.packageName, prompt)
                    Toast.makeText(context, copiedMessage, Toast.LENGTH_SHORT).show()
                    onDismiss()
                }
            }

            AiSheetAction(
                icon = Icons.Rounded.MoreHoriz,
                text = stringResource(R.string.ai_other_app),
            ) {
                copyPrompt()
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, prompt)
                }
                context.startActivity(Intent.createChooser(send, actionLabel))
                Toast.makeText(context, copiedMessage, Toast.LENGTH_SHORT).show()
                onDismiss()
            }

            AiSheetAction(
                icon = Icons.Rounded.ContentCopy,
                text = stringResource(R.string.ai_copy),
            ) {
                copyPrompt()
                Toast.makeText(context, copiedMessage, Toast.LENGTH_SHORT).show()
                onDismiss()
            }
        }
    }
}

@Composable
private fun AiSheetAction(
    icon: ImageVector,
    text: String,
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
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.width(4.dp))
        }
    }
}

private fun openAiApp(context: Context, packageName: String, prompt: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, prompt)
        setPackage(packageName)
    }
    val resolved = context.packageManager.resolveActivity(send, 0)
    if (resolved != null) {
        runCatching { context.startActivity(send) }
            .onFailure { launchApp(context, packageName) }
    } else {
        launchApp(context, packageName)
    }
}

private fun launchApp(context: Context, packageName: String) {
    val launch = context.packageManager.getLaunchIntentForPackage(packageName)
    if (launch != null) {
        context.startActivity(launch)
    } else {
        Toast.makeText(context, context.getString(R.string.app_missing), Toast.LENGTH_SHORT).show()
    }
}
