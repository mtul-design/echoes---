package com.echoes.app.feature.settings

import com.echoes.app.core.data.SettingsRepository
import com.echoes.app.core.model.Palette
import com.echoes.app.core.model.Settings
import com.echoes.app.core.model.ThemeMode
import com.echoes.app.core.ai.AiSettings
import com.echoes.app.core.ai.AiSettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private lateinit var viewModel: SettingsViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        viewModel = SettingsViewModel(FakeSettingsRepository(), FakeAiSettingsRepository())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun setThemeAndPalette_updatesState() = runTest {
        viewModel.setTheme(ThemeMode.LIGHT)
        viewModel.setPalette(Palette.SUNSET)

        val state = viewModel.state.first {
            it.theme == ThemeMode.LIGHT && it.palette == Palette.SUNSET
        }

        assertEquals(ThemeMode.LIGHT, state.theme)
        assertEquals(Palette.SUNSET, state.palette)
    }
}

private class FakeSettingsRepository(
    initial: Settings = Settings(),
) : SettingsRepository {
    private val state = MutableStateFlow(initial)
    override val settings: Flow<Settings> = state

    override suspend fun update(transform: (Settings) -> Settings) {
        state.value = transform(state.value)
    }
}

private class FakeAiSettingsRepository : AiSettingsRepository {
    private var settings = AiSettings()
    override fun read(): AiSettings = settings
    override fun save(apiKey: String, model: String) {
        settings = AiSettings(apiKey, model)
    }

    override fun clearKey() {
        settings = settings.copy(apiKey = "")
    }
}
