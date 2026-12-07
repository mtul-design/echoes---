package com.echoes.app.feature.settings

import com.echoes.app.core.data.SettingsRepository
import com.echoes.app.core.model.Palette
import com.echoes.app.core.model.Settings
import com.echoes.app.core.model.ThemeMode
import com.echoes.app.core.ai.AiConnection
import com.echoes.app.core.ai.AiSettings
import com.echoes.app.core.ai.AiSettingsRepository
import com.echoes.app.core.ai.AiModel
import com.echoes.app.core.ai.AiModelKind
import com.echoes.app.core.ai.AiModelsRepository
import com.echoes.app.core.ai.AiModelsResult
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
        viewModel = SettingsViewModel(
            FakeSettingsRepository(),
            FakeAiSettingsRepository(),
            FakeAiModelsRepository(),
            FakeAiSettingsRepository(),
            FakeAiModelsRepository(),
        )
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
    override fun add(connection: AiConnection) {
        settings = settings.copy(
            connections = settings.connections + connection,
            selectedId = settings.selectedId ?: connection.id,
        )
    }

    override fun update(connection: AiConnection) {
        settings = settings.copy(
            connections = settings.connections.map { if (it.id == connection.id) connection else it },
        )
    }

    override fun remove(id: String) {
        settings = settings.copy(
            connections = settings.connections.filterNot { it.id == id },
            selectedId = settings.selectedId?.takeIf { it != id },
        )
    }

    override fun select(id: String) {
        settings = settings.copy(selectedId = id)
    }
}

private class FakeAiModelsRepository : AiModelsRepository {
    override suspend fun fetchModels(
        connection: AiConnection,
        kind: AiModelKind,
    ): AiModelsResult = AiModelsResult.Success(
        listOf(AiModel("openai/gpt-4o-mini", "GPT-4o mini")),
    )
}
