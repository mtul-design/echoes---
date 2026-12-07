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

class AiClient(private val settingsStore: AiSettingsRepository) {
    suspend fun generate(action: AiAction, transcript: String): AiResult = withContext(Dispatchers.IO) {
        val settings = settingsStore.read()
        if (!settings.isConfigured) return@withContext AiResult.NotConfigured

        try {
            val content = request(
                settings = settings,
                prompt = buildAiPrompt(action, transcript),
            )
            if (content.isBlank()) {
                AiResult.Error("Модель вернула пустой ответ. Попробуйте ещё раз.")
            } else {
                AiResult.Success(content)
            }
        } catch (error: IOException) {
            AiResult.Error("Нет соединения с Polza AI. Проверьте интернет.")
        } catch (error: Throwable) {
            AiResult.Error(error.message?.takeIf { it.isNotBlank() } ?: "Не удалось получить ответ")
        }
    }

    private fun request(settings: AiSettings, prompt: String): String {
        val body = JSONObject()
            .put("model", settings.model.ifBlank { AiSettings.DEFAULT_MODEL })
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

        val connection = (URL("$BASE_URL/chat/completions").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 60_000
            doOutput = true
            setRequestProperty("Authorization", "Bearer ${settings.apiKey}")
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }

        try {
            connection.outputStream.use { output ->
                output.write(body.toString().toByteArray(Charsets.UTF_8))
            }
            val code = connection.responseCode
            if (code !in 200..299) {
                connection.errorStream?.close()
                throw IllegalStateException(friendlyError(code))
            }
            val response = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val root = JSONObject(response)
            return root.optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content")
                .orEmpty()
                .trim()
        } finally {
            connection.disconnect()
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

    companion object {
        private const val BASE_URL = "https://polza.ai/api/v1"
        private const val SYSTEM_PROMPT =
            "Ты — ассистент ECHOES. Отвечай по-русски, только по предоставленной транскрибации, " +
                "не добавляй факты, которых в ней нет."
    }
}
