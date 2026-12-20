package com.echoes.app.ui

import android.app.Application
import android.os.Looper
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import com.echoes.app.R
import com.echoes.app.ui.components.EchoGhostButton
import com.echoes.app.ui.components.RecordingChip
import com.echoes.app.ui.components.SegmentedControl
import com.echoes.app.ui.theme.EchoesTheme
import com.google.common.truth.Truth.assertThat
import java.time.Duration
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [31], qualifiers = "ru-rRU-w320dp-h640dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AuraLayoutTest {
    @Test
    fun largeFontWrapsTabsAndKeepsControlsTouchable() {
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        try {
            var tabs = IntSize.Zero
            var chip = IntSize.Zero
            var button = IntSize.Zero
            val activity = controller.get()
            activity.setContent {
                CompositionLocalProvider(LocalDensity provides Density(1f, 2f)) {
                    EchoesTheme {
                        Column {
                            SegmentedControl(
                                options = listOf(
                                    R.string.settings_tab_look,
                                    R.string.settings_tab_record,
                                    R.string.settings_tab_ai,
                                    R.string.settings_tab_data,
                                ).map { it to stringResource(it) },
                                selected = R.string.settings_tab_record,
                                onSelected = {},
                                modifier = Modifier.fillMaxWidth().onSizeChanged { tabs = it },
                            )
                            RecordingChip(4_275_000, {}, Modifier.onSizeChanged { chip = it })
                            EchoGhostButton(
                                text = stringResource(R.string.continue_recording),
                                onClick = {},
                                modifier = Modifier.fillMaxWidth().onSizeChanged { button = it },
                            )
                        }
                    }
                }
            }
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(250))
            val root = activity.findViewById<View>(android.R.id.content)
            root.measure(
                View.MeasureSpec.makeMeasureSpec(288, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY),
            )
            root.layout(0, 0, 288, 600)

            assertThat(tabs.width).isEqualTo(288)
            assertThat(tabs.height).isAtLeast(2 * 48)
            for (size in listOf(chip, button)) {
                assertThat(size.width).isAtLeast(48)
                assertThat(size.height).isAtLeast(48)
            }
        } finally {
            controller.pause().stop().destroy()
        }
    }
}
