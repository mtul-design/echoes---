package com.echoes.app.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.echoes.app.core.ai.AiConnection
import com.echoes.app.core.ai.AiModel
import com.echoes.app.core.ai.AiModelKind
import com.echoes.app.core.ai.AiModelsRepository
import com.echoes.app.core.ai.AiModelsResult
import com.echoes.app.core.ai.AiSettings
import com.echoes.app.core.ai.AiSettingsRepository
import com.echoes.app.core.data.SettingsRepository
import com.echoes.app.core.model.Palette
import com.echoes.app.core.model.Settings
import com.echoes.app.core.model.ThemeMode
import com.echoes.app.core.model.TranscriptionMode
import com.echoes.app.core.model.VizStyle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

class SettingsViewModel(
    private val repository: SettingsRepository,
    private val aiRepository: AiSettingsRepository,
    private val aiModelsRepository: AiModelsRepository,
    private val speechRepository: AiSettingsRepository,
    private val speechModelsRepository: AiModelsRepository,
) : ViewModel() {
    val state = repository.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = Settings(),
    )

    private val _ai = MutableStateFlow(aiRepository.read())
    val ai: StateFlow<AiSettings> = _ai.asStateFlow()

    private val _models = MutableStateFlow<AiModelsUiState>(AiModelsUiState.Idle)
    val models: StateFlow<AiModelsUiState> = _models.asStateFlow()

    private val _speech = MutableStateFlow(speechRepository.read())
    val speech: StateFlow<AiSettings> = _speech.asStateFlow()

    private val _speechModels = MutableStateFlow<AiModelsUiState>(AiModelsUiState.Idle)
    val speechModels: StateFlow<AiModelsUiState> = _speechModels.asStateFlow()

    fun loadModels(connection: AiConnection) =
        loadModels(aiModelsRepository, _models, connection, AiModelKind.TEXT)

    fun loadSpeechModels(connection: AiConnection) =
        loadModels(speechModelsRepository, _speechModels, connection, AiModelKind.SPEECH)

    fun resetModels() {
        _models.value = AiModelsUiState.Idle
    }

    fun resetSpeechModels() {
        _speechModels.value = AiModelsUiState.Idle
    }

    private fun loadModels(
        repository: AiModelsRepository,
        target: MutableStateFlow<AiModelsUiState>,
        connection: AiConnection,
        kind: AiModelKind,
    ) {
        if (target.value is AiModelsUiState.Loading) return
        target.value = AiModelsUiState.Loading
        viewModelScope.launch {
            target.value = when (val result = repository.fetchModels(connection, kind)) {
                is AiModelsResult.Success -> AiModelsUiState.Loaded(result.models)
                is AiModelsResult.Error -> AiModelsUiState.Error(result.message)
            }
        }
    }

    fun setTheme(theme: ThemeMode) = update { it.copy(theme = theme) }

    fun setPalette(palette: Palette) = update { it.copy(palette = palette) }

    fun setLanguage(language: String) = update { it.copy(language = language) }

    fun setLiveText(enabled: Boolean) = update { it.copy(liveText = enabled) }

    fun setSaveAudio(enabled: Boolean) = update { it.copy(saveAudio = enabled) }

    fun setAutoTitle(enabled: Boolean) = update { it.copy(autoTitle = enabled) }

    fun setViz(viz: VizStyle) = update { it.copy(viz = viz) }

    fun setTranscriptionMode(mode: TranscriptionMode) =
        update { it.copy(transcriptionMode = mode) }

    fun setSttModel(id: String) = update { it.copy(sttModelId = id) }

    fun setMicGain(gain: Float) = update { it.copy(micGain = gain.coerceIn(0.5f, 1.5f)) }

    fun setSummaryPrompt(value: String) = update { it.copy(summaryPrompt = value) }

    fun setHighlightsPrompt(value: String) = update { it.copy(highlightsPrompt = value) }

    fun setNormalizePrompt(value: String) = update { it.copy(normalizePrompt = value) }

    fun addConnection(name: String, baseUrl: String, apiKey: String, model: String) =
        addConnection(aiRepository, _ai, name, baseUrl, apiKey, model)

    fun addSpeechConnection(name: String, baseUrl: String, apiKey: String, model: String) =
        addConnection(speechRepository, _speech, name, baseUrl, apiKey, model)

    private fun addConnection(
        repository: AiSettingsRepository,
        target: MutableStateFlow<AiSettings>,
        name: String,
        baseUrl: String,
        apiKey: String,
        model: String,
    ) {
        val connection = AiConnection(
            id = UUID.randomUUID().toString(),
            name = name.trim().ifBlank { "AI" },
            baseUrl = baseUrl.trim().ifBlank { AiSettings.DEFAULT_BASE_URL },
            apiKey = apiKey.trim(),
            model = model.trim().ifBlank { AiSettings.DEFAULT_MODEL },
        )
        if (connection.apiKey.isBlank()) return
        repository.add(connection)
        target.value = repository.read()
    }

    fun updateConnection(id: String, name: String, baseUrl: String, apiKey: String, model: String) =
        updateConnection(aiRepository, _ai, id, name, baseUrl, apiKey, model)

    fun updateSpeechConnection(id: String, name: String, baseUrl: String, apiKey: String, model: String) =
        updateConnection(speechRepository, _speech, id, name, baseUrl, apiKey, model)

    private fun updateConnection(
        repository: AiSettingsRepository,
        target: MutableStateFlow<AiSettings>,
        id: String,
        name: String,
        baseUrl: String,
        apiKey: String,
        model: String,
    ) {
        val existing = repository.read().connections.firstOrNull { it.id == id } ?: return
        val connection = existing.copy(
            name = name.trim().ifBlank { existing.name },
            baseUrl = baseUrl.trim().ifBlank { existing.baseUrl },
            apiKey = apiKey.trim().ifBlank { existing.apiKey },
            model = model.trim().ifBlank { existing.model },
        )
        repository.update(connection)
        target.value = repository.read()
    }

    fun removeConnection(id: String) {
        aiRepository.remove(id)
        _ai.value = aiRepository.read()
    }

    fun removeSpeechConnection(id: String) {
        speechRepository.remove(id)
        _speech.value = speechRepository.read()
    }

    fun selectConnection(id: String) {
        aiRepository.select(id)
        _ai.value = aiRepository.read()
    }

    fun selectSpeechConnection(id: String) {
        speechRepository.select(id)
        _speech.value = speechRepository.read()
    }

    private fun update(transform: (Settings) -> Settings) {
        viewModelScope.launch {
            repository.update(transform)
        }
    }

    companion object {
        fun factory(
            repository: SettingsRepository,
            aiRepository: AiSettingsRepository,
            aiModelsRepository: AiModelsRepository,
            speechRepository: AiSettingsRepository,
            speechModelsRepository: AiModelsRepository,
        ) = viewModelFactory {
            initializer {
                SettingsViewModel(
                    repository,
                    aiRepository,
                    aiModelsRepository,
                    speechRepository,
                    speechModelsRepository,
                )
            }
        }
    }
}

sealed interface AiModelsUiState {
    data object Idle : AiModelsUiState
    data object Loading : AiModelsUiState
    data class Loaded(val models: List<AiModel>) : AiModelsUiState
    data class Error(val message: String) : AiModelsUiState
}
