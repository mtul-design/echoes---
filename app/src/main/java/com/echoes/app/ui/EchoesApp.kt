package com.echoes.app.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.echoes.app.BuildConfig
import com.echoes.app.spike.AsrSpikeScreen
import com.echoes.app.ui.home.EchoesHomePlaceholder

@Composable
fun EchoesApp() {
    var showSpike by rememberSaveable { mutableStateOf(false) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        if (BuildConfig.DEBUG && showSpike) {
            AsrSpikeScreen(onBack = { showSpike = false })
        } else {
            EchoesHomePlaceholder(
                onOpenSpike = if (BuildConfig.DEBUG) {
                    { showSpike = true }
                } else {
                    null
                },
            )
        }
    }
}
