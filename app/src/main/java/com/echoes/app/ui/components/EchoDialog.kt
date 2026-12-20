package com.echoes.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog

/** One scroll range keeps the title, fields and actions accessible with the IME open. */
@Composable
fun EchoDialog(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable DialogActions.() -> Unit,
    dismissButton: (@Composable DialogActions.() -> Unit)? = null,
) {
    val visibility = remember { MutableTransitionState(false).apply { targetState = true } }
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    val actions = DialogActions { action ->
        if (pending == null) {
            pending = action
            visibility.targetState = false
        }
    }
    if (pending != null && visibility.isIdle && !visibility.currentState) {
        LaunchedEffect(Unit) { pending?.invoke() }
    }
    Dialog(onDismissRequest = { actions.close(onDismissRequest) }) {
        AnimatedVisibility(
            visibleState = visibility,
            enter = fadeIn(tween(160)) + scaleIn(tween(180), initialScale = 0.96f),
            exit = fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.98f),
        ) {
            Surface(
                modifier = Modifier.imePadding().widthIn(max = 520.dp).fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
            ) {
                Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Column(Modifier.semantics { heading() }) {
                        ProvideTextStyle(MaterialTheme.typography.titleLarge, title)
                    }
                    ProvideTextStyle(MaterialTheme.typography.bodyMedium, text)
                    FlowRow(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        dismissButton?.invoke(actions)
                        confirmButton(actions)
                    }
                }
            }
        }
    }
}

class DialogActions internal constructor(internal val close: (() -> Unit) -> Unit) {
    @Composable
    fun DialogButton(
        onClick: () -> Unit,
        enabled: Boolean = true,
        content: @Composable RowScope.() -> Unit,
    ) {
        TextButton(onClick = { close(onClick) }, enabled = enabled, content = content)
    }
}

@Composable
internal fun Modifier.sheetHeight(): Modifier {
    val height = LocalWindowInfo.current.containerSize.height
    return heightIn(max = with(LocalDensity.current) { height.toDp() * 0.9f })
}
