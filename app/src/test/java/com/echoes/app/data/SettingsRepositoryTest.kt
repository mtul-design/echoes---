package com.echoes.app.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import com.echoes.app.core.data.DataStoreSettingsRepository
import com.echoes.app.core.model.Palette
import com.echoes.app.core.model.ThemeMode
import com.echoes.app.core.model.VizStyle
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsRepositoryTest {
    private lateinit var scope: TestScope
    private lateinit var file: File
    private lateinit var repository: DataStoreSettingsRepository

    @Before
    fun setUp() {
        scope = TestScope(UnconfinedTestDispatcher())
        file = File(
            System.getProperty("java.io.tmpdir"),
            "echoes-settings-${UUID.randomUUID()}.preferences_pb",
        )
        val dataStore: DataStore<Preferences> = PreferenceDataStoreFactory.create(
            scope = scope,
            produceFile = { file },
        )
        repository = DataStoreSettingsRepository(dataStore)
    }

    @After
    fun tearDown() {
        scope.cancel()
        file.delete()
    }

    @Test
    fun defaults_matchMvp() = runTest {
        val settings = repository.settings.first()

        assertEquals(ThemeMode.SYSTEM, settings.theme)
        assertEquals(Palette.LAVENDER, settings.palette)
        assertEquals("auto", settings.language)
        assertTrue(settings.liveText)
        assertTrue(settings.saveAudio)
        assertTrue(settings.autoTitle)
        assertEquals(VizStyle.WAVES, settings.viz)
        assertEquals(1f, settings.micGain, 0.001f)
        assertFalse(settings.audioAsked)
    }

    @Test
    fun update_persistsValues() = runTest {
        repository.update {
            it.copy(
                theme = ThemeMode.LIGHT,
                palette = Palette.SUNSET,
                liveText = false,
                micGain = 1.5f,
                audioAsked = true,
            )
        }

        val settings = repository.settings.first()
        assertEquals(ThemeMode.LIGHT, settings.theme)
        assertEquals(Palette.SUNSET, settings.palette)
        assertFalse(settings.liveText)
        assertEquals(1.5f, settings.micGain, 0.001f)
        assertTrue(settings.audioAsked)
    }
}
