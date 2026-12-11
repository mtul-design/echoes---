package com.echoes.app.core.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedOutputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

sealed interface AiResult {
    data class Success(val text: String) : AiResult
    data class Error(val message: String) : AiResult
    data object NotConfigured : AiResult
}

sealed interface SttResult {
    data class Success(val text: String) : SttResult
    data class Error(val message: String) : SttResult
}

class AiClient(private val settingsStore: AiSettingsRepository) : AiModelsRepository {
    override suspend fun fetchModels(
        connection: AiConnection,
        kind: AiModelKind,
    ): AiModelsResult = withContext(Dispatchers.IO) {
        try {
            val type = when {
                connection.isPolza() && kind == AiModelKind.SPEECH -> "?type=stt"
                connection.isPolza() -> "?type=chat"
                else -> ""
            }
            val request = (URL("${connection.baseUrl.trimEnd('/')}/models$type").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 20_000
                readTimeout = 30_000
                applyAuth(connection)
            }
            try {
                val code = request.responseCode
                if (code !in 200..299) {
                    request.errorStream?.close()
                    return@withContext AiModelsResult.Error(friendlyHttpError(code))
                }
                val response = request.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val root = runCatching { JSONObject(response) }.getOrNull()
                val array = root?.optJSONArray("data")
                    ?: runCatching { JSONArray(response) }.getOrNull()
                    ?: JSONArray()
                val models = buildList {
                    for (index in 0 until array.length()) {
                        val item = array.optJSONObject(index) ?: continue
                        val id = item.optString("id").trim()
                        if (id.isBlank()) continue
                        val modelType = item.optString("type").trim()
                        if (!connection.matchesKind(kind, id, modelType)) continue
                        val name = item.optString("display_name").trim()
                            .ifBlank { item.optString("name").trim() }
                            .ifBlank { id }
                        add(AiModel(id = id, name = name))
                    }
                }
                AiModelsResult.Success(
                    models.sortedWith(
                        compareBy<AiModel> { modelRank(kind, it.id) }
                            .thenBy { it.name.lowercase() },
                    ),
                )
            } finally {
                request.disconnect()
            }
        } catch (error: IOException) {
            AiModelsResult.Error("Нет соединения с AI-сервисом. Проверьте интернет.")
        } catch (error: Throwable) {
            AiModelsResult.Error(error.message?.takeIf { it.isNotBlank() } ?: "Не удалось загрузить модели")
        }
    }

    suspend fun generate(
        action: AiAction,
        transcript: String,
        summaryPrompt: String = "",
        highlightsPrompt: String = "",
        normalizePrompt: String = "",
    ): AiResult = withContext(Dispatchers.IO) {
        val connection = settingsStore.read().selected
        if (connection == null || connection.apiKey.isBlank()) return@withContext AiResult.NotConfigured

        try {
            val content = request(
                connection = connection,
                prompt = buildAiPrompt(
                    action = action,
                    transcript = transcript,
                    summaryPrompt = summaryPrompt,
                    highlightsPrompt = highlightsPrompt,
                    normalizePrompt = normalizePrompt,
                ),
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
        if (connection.isAnthropic()) {
            return requestAnthropic(connection, prompt)
        }
        val body = JSONObject()
            .put("model", connection.model.ifBlank { AiSettings.DEFAULT_MODEL })
            .put("temperature", 0.2)
            .put("max_tokens", 8_192)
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
        if (connection.isPolza() && connection.model.startsWith("deepseek/")) {
            body.put("reasoning_effort", "none")
        }

        val request = (URL("${connection.baseUrl.trimEnd('/')}/chat/completions").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 120_000
            doOutput = true
            applyAuth(connection)
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }

        try {
            request.outputStream.use { output ->
                output.write(body.toString().toByteArray(Charsets.UTF_8))
            }
            val code = request.responseCode
            if (code !in 200..299) {
                request.errorStream?.close()
                throw IllegalStateException(friendlyHttpError(code))
            }
            val response = request.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            return extractText(JSONObject(response))
        } finally {
            request.disconnect()
        }
    }

    private fun extractText(root: JSONObject): String {
        val choice = root.optJSONArray("choices")?.optJSONObject(0) ?: return ""
        val message = choice.optJSONObject("message")
        val content = message?.opt("content")
        val text = when (content) {
            is String -> content
            is JSONArray -> buildString {
                for (index in 0 until content.length()) {
                    append(content.optJSONObject(index)?.optString("text").orEmpty())
                }
            }
            else -> ""
        }.trim()
        return text.ifEmpty { choice.optString("text").trim() }
    }

    private fun requestAnthropic(connection: AiConnection, prompt: String): String {
        val body = JSONObject()
            .put("model", connection.model)
            .put("max_tokens", 8_192)
            .put("temperature", 0.2)
            .put("system", SYSTEM_PROMPT)
            .put(
                "messages",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("content", prompt),
                ),
            )

        val request = (URL("${connection.baseUrl.trimEnd('/')}/messages").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 120_000
            doOutput = true
            applyAuth(connection)
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }

        try {
            request.outputStream.use { output ->
                output.write(body.toString().toByteArray(Charsets.UTF_8))
            }
            val code = request.responseCode
            if (code !in 200..299) {
                request.errorStream?.close()
                throw IllegalStateException(friendlyHttpError(code))
            }
            val response = request.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val content = JSONObject(response).optJSONArray("content") ?: return ""
            return buildString {
                for (index in 0 until content.length()) {
                    val block = content.optJSONObject(index) ?: continue
                    if (block.optString("type") == "text") append(block.optString("text"))
                }
            }.trim()
        } finally {
            request.disconnect()
        }
    }

    private fun HttpURLConnection.applyAuth(connection: AiConnection) {
        if (connection.isAnthropic()) {
            setRequestProperty("x-api-key", connection.apiKey)
            setRequestProperty("anthropic-version", "2023-06-01")
        } else {
            setRequestProperty("Authorization", "Bearer ${connection.apiKey}")
        }
    }

    private fun String.allowedFor(kind: AiModelKind): Boolean = when (kind) {
        AiModelKind.TEXT -> this == "chat" || this == "model"
        AiModelKind.SPEECH ->
            this == "stt" || this == "audio" || this == "transcription" ||
                this == "speech" || this == "model"
    }

    private fun AiConnection.matchesKind(
        kind: AiModelKind,
        id: String,
        type: String,
    ): Boolean {
        if (kind == AiModelKind.SPEECH && (id.startsWith("aiesa/") || id.contains("diarize"))) {
            return false
        }
        if (type.isNotBlank() && !type.allowedFor(kind)) return false
        if (!isOpenAi() && !isGroq()) return true
        val lower = id.lowercase()
        return when (kind) {
            AiModelKind.TEXT -> !lower.containsAny(
                "whisper", "tts", "dall-e", "embedding", "moderation",
            )

            AiModelKind.SPEECH -> lower.containsAny(
                "whisper", "transcribe", "stt", "asr",
            )
        }
    }

    private fun String.containsAny(vararg parts: String): Boolean =
        parts.any { contains(it) }

    private fun modelRank(kind: AiModelKind, id: String): Int {
        val lower = id.lowercase()
        return when (kind) {
            AiModelKind.TEXT -> when {
                lower.startsWith("openai/gpt-4o") -> 0
                lower.startsWith("anthropic/claude") -> 1
                lower.startsWith("google/gemini") -> 2
                lower.startsWith("openai/") -> 3
                lower.startsWith("deepseek/") -> 4
                lower.startsWith("qwen/") -> 5
                lower.startsWith("mistralai/") -> 6
                else -> 10
            }

            AiModelKind.SPEECH -> when {
                lower.startsWith("ai-sage/gigaam") -> 0
                lower.startsWith("openai/whisper-large-v3") -> 1
                lower.startsWith("openai/whisper") -> 2
                lower.contains("whisper") -> 3
                lower.contains("transcribe") -> 4
                else -> 5
            }
        }
    }

    private fun friendlyHttpError(code: Int): String = when (code) {
        401, 403 -> "Ключ не подошёл или доступ запрещён."
        402 -> "На балансе провайдера недостаточно средств."
        408 -> "Сервис не ответил вовремя. Попробуйте ещё раз."
        413 -> "Текст слишком длинный для выбранной модели."
        429 -> "Слишком много запросов. Попробуйте через минуту."
        500, 502, 503 -> "Сервис AI временно недоступен."
        else -> "Не удалось получить ответ. Проверьте ключ и модель."
    }

    companion object {
        private const val SYSTEM_PROMPT =
            "Ты — ассистент ECHOES. Отвечай по-русски, только по предоставленной транскрибации, " +
                "не добавляй факты, которых в ней нет."
    }
}

class SttClient(private val settingsStore: AiSettingsRepository) {
    suspend fun transcribe(
        connection: AiConnection,
        file: File,
        language: String,
    ): SttResult = withContext(Dispatchers.IO) {
        if (!file.exists()) {
            return@withContext SttResult.Error("Аудиофайл не найден.")
        }
        if (file.length() > MAX_BYTES) {
            return@withContext SttResult.Error(
                "Аудио слишком длинное для облачной расшифровки (лимит ~15 МБ). " +
                    "Сохранён текст встроенной модели.",
            )
        }
        try {
            val boundary = "Echoes${UUID.randomUUID().toString().replace("-", "")}"
            val request = (URL("${connection.baseUrl.trimEnd('/')}/audio/transcriptions").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 20_000
                readTimeout = 180_000
                doOutput = true
                setRequestProperty("Authorization", "Bearer ${connection.apiKey}")
                setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            }
            try {
                DataOutputStream(BufferedOutputStream(request.outputStream)).use { output ->
                    output.writeField(boundary, "model", connection.model)
                    output.writeField(boundary, "response_format", "json")
                    val effectiveLanguage = language
                        .takeIf { it.isNotBlank() && it != "auto" }
                        ?: "ru"
                    output.writeField(boundary, "language", effectiveLanguage)
                    if (effectiveLanguage == "ru") {
                        output.writeField(
                            boundary,
                            "prompt",
                            "Русская речь. Расшифруй дословно по-русски, сохраняя числа и имена.",
                        )
                    }
                    output.writeFile(boundary, "file", file)
                    output.writeBytes("--$boundary--\r\n")
                    output.flush()
                }
                val code = request.responseCode
                if (code !in 200..299) {
                    request.errorStream?.close()
                    return@withContext SttResult.Error(
                        "Не удалось соединиться с сервером транскрибации. " +
                            "Сохранён текст встроенной модели.",
                    )
                }
                val response = request.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val text = runCatching { JSONObject(response).optString("text") }
                    .getOrElse { response }
                    .trim()
                if (text.isBlank()) {
                    SttResult.Error(
                        "Сервер транскрибации вернул пустой текст. Сохранён текст встроенной модели.",
                    )
                } else {
                    SttResult.Success(text)
                }
            } finally {
                request.disconnect()
            }
        } catch (error: IOException) {
            SttResult.Error(
                "Не удалось соединиться с сервером транскрибации. Сохранён текст встроенной модели.",
            )
        } catch (error: Throwable) {
            SttResult.Error(
                (error.message?.takeIf { it.isNotBlank() }
                    ?: "Ошибка облачной транскрибации") +
                    ". Сохранён текст встроенной модели.",
            )
        }
    }

    private fun DataOutputStream.writeField(boundary: String, name: String, value: String) {
        writeBytes("--$boundary\r\n")
        writeBytes("Content-Disposition: form-data; name=\"$name\"\r\n\r\n")
        writeBytes("$value\r\n")
    }

    private fun DataOutputStream.writeFile(boundary: String, name: String, file: File) {
        writeBytes("--$boundary\r\n")
        writeBytes("Content-Disposition: form-data; name=\"$name\"; filename=\"${file.name}\"\r\n")
        writeBytes("Content-Type: audio/wav\r\n\r\n")
        file.inputStream().use { input -> input.copyTo(this) }
        writeBytes("\r\n")
    }

    companion object {
        private const val MAX_BYTES = 15L * 1024 * 1024
    }
}

internal fun AiConnection.isAnthropic(): Boolean =
    baseUrl.contains("anthropic.com", ignoreCase = true)

internal fun AiConnection.isPolza(): Boolean =
    baseUrl.contains("polza.ai", ignoreCase = true)

internal fun AiConnection.isOpenAi(): Boolean =
    baseUrl.contains("api.openai.com", ignoreCase = true)

internal fun AiConnection.isGroq(): Boolean =
    baseUrl.contains("groq.com", ignoreCase = true)
