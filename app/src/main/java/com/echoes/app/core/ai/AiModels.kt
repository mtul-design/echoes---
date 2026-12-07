package com.echoes.app.core.ai

data class AiModel(
    val id: String,
    val name: String,
)

enum class AiModelKind {
    TEXT,
    SPEECH,
}

sealed interface AiModelsResult {
    data class Success(val models: List<AiModel>) : AiModelsResult
    data class Error(val message: String) : AiModelsResult
}

interface AiModelsRepository {
    suspend fun fetchModels(
        connection: AiConnection,
        kind: AiModelKind = AiModelKind.TEXT,
    ): AiModelsResult
}
