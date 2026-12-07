package com.echoes.app.core.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

sealed interface AiResult {
    data class Success(val text: String) : AiResult
    data class Error(val message: String) : AiResult
    data object NotConfigured : AiResult
}

class AiClient(private val settingsStore: AiSettingsRepository) : AiModelsRepository {
    override suspend fun fetchModels(connection: AiConnection): AiModelsResult = withContext(Dispatchers.IO) {
        try {
            val connectionUrl = "${connection.baseUrl.trimEnd('/')}/models?type=chat"
            val connectionRequest = (URL(connectionUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 20_000
                readTimeout = 30_000
                if (connection.apiKey.isNotBlank()) {
                    setRequestProperty("Authorization", "Bearer ${connection.apiKey}")
                }
            }
            try {
                val code = connectionRequest.responseCode
                if (code !in 200..299) {
                    connectionRequest.errorStream?.close()
                    return@withContext AiModelsResult.Error(friendlyModelsError(code))
                }
                val response = connectionRequest.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val root = runCatching { JSONObject(response) }.getOrNull()
                val array = root?.optJSONArray("data")
                    ?: runCatching { JSONArray(response) }.getOrNull()
                    ?: JSONArray()
                val models = buildList {
                    for (index in 0 until array.length()) {
                        val item = array.optJSONObject(index) ?: continue
                        val id = item.optString("id").trim()
                        if (id.isBlank()) continue
                        val type = item.optString("type")
                        if (type.isNotBlank() && type != "chat") continue
                        val name = item.optString("name").trim().ifBlank { id }
                        add(AiModel(id = id, name = name))
                    }
                }
                AiModelsResult.Success(models)
            } finally {
                connectionRequest.disconnect()
            }
        } catch (error: IOException) {
            AiModelsResult.Error("Нет соединения с AI-сервисом. Проверьте интернет.")
        } catch (error: Throwable) {
            AiModelsResult.Error(error.message?.takeIf { it.isNotBlank() } ?: "Не удалось загрузить модели")
        }
    }

    suspend fun generate(action: AiAction, transcript: String): AiResult = withContext(Dispatchers.IO) {
        val connection = settingsStore.read().selected
        if (connection == null || connection.apiKey.isBlank()) return@withContext AiResult.NotConfigured

        try {
            val content = request(
                connection = connection,
                prompt = buildAiPrompt(action, transcript),
            )
            if (content.isBlank()) {
                AiResult.Error("Модель вернула пустой ответ. Попробуйте ещё раз.")
            } else {
                AiResult.Success(content)
            }
        } catch (error: IOException) {
            AiResult.Error("Нет соединения с AI-сервисом. Проверьте интернет.")
        } catch (error: Throwable) {
            AiResult.Error(error.message?.takeIf { it.isNotBlank() } ?: "Не удалось получить ответ")
        }
    }

    private fun request(connection: AiConnection, prompt: String): String {
        val body = JSONObject()
            .put("model", connection.model.ifBlank { AiSettings.DEFAULT_MODEL })
            .put("temperature", 0.2)
            .put("max_tokens", 1_200)
            .put(
                "messages",
                JSONArray()
                    .put(
                        JSONObject()
                            .put("role", "system")
                            .put("content", SYSTEM_PROMPT),
                    )
                    .put(
                        JSONObject()
                            .put("role", "user")
                            .put("content", prompt),
                    ),
            )

        val connectionUrl = "${connection.baseUrl.trimEnd('/')}/chat/completions"
        val connectionRequest = (URL(connectionUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 60_000
            doOutput = true
            setRequestProperty("Authorization", "Bearer ${connection.apiKey}")
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }

        try {
            connectionRequest.outputStream.use { output ->
                output.write(body.toString().toByteArray(Charsets.UTF_8))
            }
            val code = connectionRequest.responseCode
            if (code !in 200..299) {
                connectionRequest.errorStream?.close()
                throw IllegalStateException(friendlyError(code))
            }
            val response = connectionRequest.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val root = JSONObject(response)
            return root.optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content")
                .orEmpty()
                .trim()
        } finally {
            connectionRequest.disconnect()
        }
    }

    private fun friendlyError(code: Int): String = when (code) {
        401, 403 -> "Ключ Polza AI не подошёл или доступ запрещён."
        402 -> "На балансе Polza AI недостаточно средств."
        408 -> "Polza AI не ответил вовремя. Попробуйте ещё раз."
        413 -> "Текст слишком длинный для выбранной модели."
        429 -> "Слишком много запросов. Попробуйте через минуту."
        500, 502, 503 -> "Сервис AI временно недоступен."
        else -> "Не удалось получить ответ. Проверьте ключ и модель."
    }

    private fun friendlyModelsError(code: Int): String = when (code) {
        401, 403 -> "Ключ Polza AI не подошёл или доступ запрещён."
        429 -> "Слишком много запросов. Попробуйте через минуту."
        500, 502, 503 -> "Сервис Polza AI временно недоступен."
        else -> "Не удалось загрузить список моделей."
    }

    companion object {
        private const val SYSTEM_PROMPT =
            "Ты — ассистент ECHOES. Отвечай по-русски, только по предоставленной транскрибации, " +
                "не добавляй факты, которых в ней нет."
    }
}
