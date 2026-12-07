package com.echoes.app.core.ai

data class AiModel(
    val id: String,
    val name: String,
)

sealed interface AiModelsResult {
    data class Success(val models: List<AiModel>) : AiModelsResult
    data class Error(val message: String) : AiModelsResult
}

interface AiModelsRepository {
    suspend fun fetchModels(connection: AiConnection): AiModelsResult
}
