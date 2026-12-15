package com.echoes.app.core.transcription

import com.echoes.app.core.ai.AiSettingsRepository
import com.echoes.app.core.ai.SttClient
import com.echoes.app.core.ai.SttResult
import com.echoes.app.core.audio.Wav16kExporter
import com.echoes.app.core.audio.WavChunker
import com.echoes.app.core.data.SessionRepository
import com.echoes.app.core.data.SettingsRepository
import com.echoes.app.core.model.Segment
import com.echoes.app.core.model.SessionStatus
import com.echoes.app.core.model.Transcript
import com.echoes.app.core.model.TranscriptionMode
import com.echoes.app.core.transcription.local.LocalFileTranscriber
import com.echoes.app.core.transcription.local.LocalModels
import com.echoes.app.core.transcription.local.SttModelManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import java.io.File
import java.util.UUID

sealed interface RetranscribeResult {
    data object Success : RetranscribeResult
    data class Error(val message: String) : RetranscribeResult
}

/**
 * Re-runs speech recognition over an existing saved WAV recording using the
 * current STT settings (local model or cloud API) and replaces the transcript.
 */
class SessionRetranscriber(
    private val sessionRepository: SessionRepository,
    private val settingsRepository: SettingsRepository,
    private val speechRepository: AiSettingsRepository,
    private val sttClient: SttClient,
    private val modelManager: SttModelManager,
) {
    suspend fun retranscribe(
        sessionId: String,
        onProgress: (String?) -> Unit = {},
    ): RetranscribeResult {
        val session = sessionRepository.getSession(sessionId)
            ?: return RetranscribeResult.Error("Запись не найдена")
        val audioPath = session.audioPath
        val audio = audioPath?.let(::File)
        if (audio == null || !audio.exists()) {
            return RetranscribeResult.Error("Аудио не найдено — перерасшифровка недоступна")
        }
        if (session.takes.size > 1) {
            return RetranscribeResult.Error("Перерасшифровка записей из нескольких частей пока недоступна")
        }

        val settings = settingsRepository.settings.first()
        val connection = speechRepository.read().selected
        val api = settings.transcriptionMode == TranscriptionMode.API
        if (api) {
            if (connection == null || connection.apiKey.isBlank()) {
                return RetranscribeResult.Error("API распознавания не настроен")
            }
        } else {
            val model = LocalModels.byId(settings.sttModelId)
            if (!modelManager.isReady(model)) {
                return RetranscribeResult.Error("Модель распознавания не скачана")
            }
        }

        val previousStatus = session.status
        val previousEngine = session.engine
        sessionRepository.markRefining(sessionId)
        try {
            val text: String
            val engine: String
            val modelId: String

            if (api && connection != null) {
                val tempUpload = File(audio.parentFile, "${audio.nameWithoutExtension}_retrans16k.wav")
                val uploadBase = if (Wav16kExporter.export(audio, tempUpload)) {
                    tempUpload
                } else {
                    tempUpload.delete()
                    audio
                }
                val chunks = WavChunker.split(uploadBase, audio.parentFile)
                try {
                    val texts = mutableListOf<String>()
                    for ((index, chunk) in chunks.withIndex()) {
                        onProgress(
                            if (chunks.size > 1) {
                                "Расшифровываем ${index + 1}/${chunks.size}…"
                            } else {
                                "Расшифровываем…"
                            },
                        )
                        var result = sttClient.transcribe(connection, chunk, settings.language)
                        if (result is SttResult.Error) {
                            result = sttClient.transcribe(connection, chunk, settings.language)
                        }
                        when (result) {
                            is SttResult.Success -> texts += result.text
                            is SttResult.Error -> {
                                restore(sessionId, previousStatus, previousEngine)
                                return RetranscribeResult.Error(result.message)
                            }
                        }
                    }
                    text = texts.joinToString(" ").replace(Regex("\\s+"), " ").trim()
                    engine = "Облако · ${connection.name}"
                    modelId = connection.model
                } finally {
                    tempUpload.delete()
                    chunks.forEach { chunk -> if (chunk != audio) chunk.delete() }
                }
            } else {
                val model = LocalModels.byId(settings.sttModelId)
                val temp = File(audio.parentFile, "${audio.nameWithoutExtension}_retrans16k.wav")
                try {
                    if (!Wav16kExporter.export(audio, temp)) {
                        restore(sessionId, previousStatus, previousEngine)
                        return RetranscribeResult.Error("Не удалось подготовить аудио")
                    }
                    onProgress("Расшифровываем локально…")
                    text = LocalFileTranscriber.transcribe(
                        model = model,
                        modelDir = modelManager.modelDir(model),
                        wav = temp,
                        language = settings.language,
                    ) { done, total ->
                        onProgress("Расшифровываем локально $done/$total…")
                    }
                    engine = "${model.name} · локально"
                    modelId = model.id
                } finally {
                    temp.delete()
                }
            }

            if (text.isBlank()) {
                restore(sessionId, previousStatus, previousEngine)
                return RetranscribeResult.Error("Не удалось распознать текст")
            }
            val now = System.currentTimeMillis()
            val transcriptId = session.transcript?.id ?: "$sessionId-retranscribe"
            val transcript = Transcript(
                id = transcriptId,
                sessionId = sessionId,
                revision = session.revision + 1,
                engineId = engine,
                modelId = modelId,
                language = settings.language,
                createdAt = now,
                status = SessionStatus.FINAL,
            )
            sessionRepository.saveFinal(
                sessionId = sessionId,
                finalTranscript = transcript,
                segments = listOf(
                    Segment(
                        id = "$transcriptId-retranscribed-${UUID.randomUUID()}",
                        transcriptId = transcriptId,
                        startMs = 0,
                        endMs = session.durationMs,
                        text = text,
                    ),
                ),
            )
            if (session.takes.size == 1) {
                sessionRepository.updateText(sessionId, text)
            }
            return RetranscribeResult.Success
        } catch (cancelled: CancellationException) {
            restore(sessionId, previousStatus, previousEngine)
            throw cancelled
        } catch (error: Throwable) {
            restore(sessionId, previousStatus, previousEngine)
            return RetranscribeResult.Error(
                error.message?.takeIf { it.isNotBlank() } ?: "Не удалось перерасшифровать запись",
            )
        }
    }

    private suspend fun restore(sessionId: String, status: SessionStatus, engine: String) {
        runCatching { sessionRepository.setStatusAndEngine(sessionId, status, engine) }
    }
}
