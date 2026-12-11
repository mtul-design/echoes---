package com.echoes.app.core.audio

import android.content.Context
import com.echoes.app.core.ai.AiSettingsRepository
import com.echoes.app.core.ai.SttClient
import com.echoes.app.core.ai.SttResult
import com.echoes.app.core.data.SessionRepository
import com.echoes.app.core.data.SettingsRepository
import com.echoes.app.core.model.Segment
import com.echoes.app.core.model.Session
import com.echoes.app.core.model.SessionStatus
import com.echoes.app.core.model.SessionTake
import com.echoes.app.core.model.Transcript
import com.echoes.app.core.model.TranscriptionMode
import com.echoes.app.core.transcription.local.LocalFileTranscriber
import com.echoes.app.core.transcription.local.LocalModels
import com.echoes.app.core.transcription.local.LocalSttModel
import com.echoes.app.core.transcription.local.LocalStreamingTranscriber
import com.echoes.app.core.transcription.local.SttModelManager
import com.echoes.app.service.RecordingService
import com.echoes.app.ui.autoTitle
import com.echoes.app.ui.formatDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

class RecordingController(
    private val context: Context,
    private val sessionRepository: SessionRepository,
    private val settingsRepository: SettingsRepository,
    private val speechRepository: AiSettingsRepository,
    private val sttClient: SttClient,
    private val modelManager: SttModelManager,
    private val scope: CoroutineScope,
) {
    private val engine = RecordingEngine(scope = scope)

    val state: StateFlow<RecordingState> = engine.state
    val partial: StateFlow<String> = engine.partial
    val segments: StateFlow<List<Segment>> = engine.segments
    val elapsedMs: StateFlow<Long> = engine.elapsedMs
    val level: StateFlow<Float> = engine.level

    private val _preparing = MutableStateFlow(false)
    val preparing: StateFlow<Boolean> = _preparing.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _transcribing = MutableStateFlow(false)
    val transcribing: StateFlow<Boolean> = _transcribing.asStateFlow()

    private val _finishSheet = MutableStateFlow(false)
    val finishSheet: StateFlow<Boolean> = _finishSheet.asStateFlow()

    private val _sttProgress = MutableStateFlow<String?>(null)
    val sttProgress: StateFlow<String?> = _sttProgress.asStateFlow()

    private val _sessionId = MutableStateFlow<String?>(null)
    val sessionId: StateFlow<String?> = _sessionId.asStateFlow()

    private val _createdAt = MutableStateFlow(0L)
    val createdAt: StateFlow<Long> = _createdAt.asStateFlow()

    private var draftTranscript: Transcript? = null
    private var audioFile: File? = null
    private var localModel: LocalSttModel = LocalModels.GIGAAM
    private var sessionLanguage: String = "auto"
    private var draftTakeId: String? = null
    private var appendTarget: String? = null
    private var persistJob: Job? = null

    suspend fun start(
        language: String,
        micGain: Float = 1f,
        useLocalModel: Boolean = true,
        modelId: String = LocalModels.GIGAAM.id,
        appendTo: String? = null,
    ) {
        if (engine.state.value == RecordingState.Recording || engine.state.value == RecordingState.Paused) return
        _error.value = null
        _preparing.value = true
        val model = LocalModels.byId(modelId)
        localModel = model
        sessionLanguage = language
        val existing = appendTo?.let { sessionRepository.getSession(it) }
        val id = existing?.id ?: UUID.randomUUID().toString()
        val takeId = UUID.randomUUID().toString()
        val file = File(context.filesDir, "recordings/$takeId.wav")
        val now = System.currentTimeMillis()
        val revision = (existing?.revision ?: 0) + 1
        val transcript = Transcript(
            id = "$takeId-t1",
            sessionId = id,
            revision = revision,
            engineId = model.id,
            modelId = model.id,
            language = language,
            createdAt = now,
            status = SessionStatus.DRAFT,
        )
        val session = Session(
            id = id,
            title = existing?.title ?: "Запись ${formatDate(now)}",
            createdAt = existing?.createdAt ?: now,
            durationMs = existing?.durationMs ?: 0,
            audioPath = existing?.audioPath ?: file.absolutePath,
            status = SessionStatus.DRAFT,
            language = language,
            engine = "Черновик · локально",
            revision = existing?.revision ?: 1,
            text = existing?.text.orEmpty(),
        )
        _sessionId.value = id
        _createdAt.value = now
        draftTranscript = transcript
        draftTakeId = takeId
        appendTarget = existing?.id
        audioFile = file
        val previous = existing?.takes.orEmpty()
        val take = SessionTake(
            id = takeId,
            sessionId = id,
            index = previous.size + 1,
            audioPath = file.absolutePath,
            durationMs = 0,
            text = "",
            createdAt = now,
        )

        try {
            if (existing == null) {
                sessionRepository.createDraft(session, transcript, emptyList())
            } else if (previous.isEmpty()) {
                sessionRepository.upsertTake(
                    SessionTake(
                        id = "${existing.id}-take0",
                        sessionId = id,
                        index = 0,
                        audioPath = existing.audioPath,
                        durationMs = existing.durationMs,
                        text = existing.text,
                        createdAt = existing.createdAt,
                    ),
                )
            }
            sessionRepository.upsertTake(take)
            RecordingService.start(context)
            val modelDir = if (useLocalModel) modelManager.ensureModel(model) else null
            val transcriber = if (useLocalModel && model.livePreview && modelDir != null) {
                LocalStreamingTranscriber(model, modelDir, scope)
            } else {
                null
            }
            engine.start(file, language, transcriber, transcript.id, micGain)
            _preparing.value = false
            startPersistence()
        } catch (throwable: Throwable) {
            _preparing.value = false
            _error.value = throwable.message ?: "Не удалось начать запись"
            RecordingService.stop(context)
            if (appendTarget == null) {
                runCatching { sessionRepository.trash(id) }
            } else {
                draftTakeId?.let { runCatching { sessionRepository.deleteTake(id, it) } }
            }
            file.delete()
            reset()
        }
    }

    fun pause() = engine.pause()

    fun resume() {
        _finishSheet.value = false
        engine.resume()
    }

    fun requestFinish() {
        val state = engine.state.value
        if (state != RecordingState.Recording && state != RecordingState.Paused) return
        if (state == RecordingState.Recording) engine.pause()
        _finishSheet.value = true
    }

    fun cancelFinish() {
        _finishSheet.value = false
        if (engine.state.value == RecordingState.Paused) engine.resume()
    }

    suspend fun stop() {
        persistJob?.cancel()
        persistJob = null
        _preparing.value = false
        _transcribing.value = true
        _sttProgress.value = "Расшифровываем локально…"
        val result = engine.stop()
        persistDraft(result.durationMs, result.segments, result.audioFile)
        RecordingService.stop(context)
        _transcribing.value = false
        _sttProgress.value = null
        _finishSheet.value = true
    }

    suspend fun saveFinished(): String? {
        stop()
        return save()
    }

    suspend fun save(): String? {
        val id = _sessionId.value ?: return null
        val settings = settingsRepository.settings.first()
        val localText = segments.value.joinToString(" ") { it.text }.trim()
        val audio = audioFile
        val connection = speechRepository.read().selected
        var cloudError: String? = null
        var finalText = localText

        if (
            settings.transcriptionMode == TranscriptionMode.API &&
            connection != null &&
            connection.apiKey.isNotBlank() &&
            audio?.exists() == true
        ) {
            _transcribing.value = true
            val tempUpload = File(audio.parentFile, "${audio.nameWithoutExtension}_16k.wav")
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
                    _sttProgress.value = if (chunks.size > 1) {
                        "Расшифровываем ${index + 1}/${chunks.size}…"
                    } else {
                        null
                    }
                    var result = sttClient.transcribe(connection, chunk, settings.language)
                    if (result is SttResult.Error) {
                        result = sttClient.transcribe(connection, chunk, settings.language)
                    }
                    when (result) {
                        is SttResult.Success -> texts += result.text
                        is SttResult.Error -> {
                            cloudError = result.message
                            break
                        }
                    }
                }
                if (cloudError == null && texts.isNotEmpty()) {
                    finalText = texts.joinToString(" ").replace(Regex("\\s+"), " ").trim()
                    val transcript = draftTranscript
                    if (transcript != null) {
                        val durationMs = engine.elapsedMs.value
                        persistFinal(
                            id = id,
                            text = finalText,
                            transcript = transcript.copy(
                                engineId = "Облако · ${connection.name}",
                                modelId = connection.model,
                            ),
                            segments = listOf(
                                Segment(
                                    id = "${transcript.id}-cloud",
                                    transcriptId = transcript.id,
                                    startMs = 0,
                                    endMs = durationMs,
                                    text = finalText,
                                ),
                            ),
                        )
                    }
                } else {
                    saveLocalFinal(id, localText)
                }
            } finally {
                _transcribing.value = false
                _sttProgress.value = null
                tempUpload.delete()
                chunks.forEach { chunk -> if (chunk != audio) chunk.delete() }
            }
        } else {
            finalText = if (modelManager.isReady(localModel) && audio != null) {
                _transcribing.value = true
                try {
                    localFinalText(audio, localText)
                } finally {
                    _transcribing.value = false
                    _sttProgress.value = null
                }
            } else {
                localText
            }
            saveLocalFinal(id, finalText)
        }

        val title = if (settings.autoTitle && appendTarget == null) autoTitle(finalText) else null
        if (!title.isNullOrBlank()) sessionRepository.rename(id, title)
        if (!settings.saveAudio && audio != null) {
            val takeId = draftTakeId
            if (takeId == null) {
                sessionRepository.clearAudio(id)
            } else {
                sessionRepository.clearTakeAudio(id, takeId)
                runCatching { audio.delete() }
            }
        }
        engine.discard()
        reset()
        return cloudError
    }

    suspend fun discard() {
        val id = _sessionId.value
        val takeId = draftTakeId
        persistJob?.cancel()
        persistJob = null
        _finishSheet.value = false
        if (id != null) {
            if (appendTarget == null) {
                sessionRepository.trash(id)
            } else if (takeId != null) {
                sessionRepository.deleteTake(id, takeId)
            }
            audioFile?.delete()
        }
        engine.discard()
        RecordingService.stop(context)
        reset()
    }

    suspend fun overwrite(
        language: String,
        micGain: Float,
        useLocalModel: Boolean,
        modelId: String,
        appendTo: String? = null,
    ) {
        discard()
        start(language, micGain, useLocalModel, modelId, appendTo)
    }

    private suspend fun localFinalText(audio: File, fallback: String): String {
        val temp = File(audio.parentFile, "${audio.nameWithoutExtension}_final16k.wav")
        return try {
            if (!Wav16kExporter.export(audio, temp)) {
                fallback
            } else {
                LocalFileTranscriber.transcribe(
                    model = localModel,
                    modelDir = modelManager.modelDir(localModel),
                    wav = temp,
                    language = language(),
                ) { done, total ->
                    _sttProgress.value = "Уточняем локально $done/$total…"
                }.ifBlank { fallback }
            }
        } catch (error: Throwable) {
            fallback
        } finally {
            temp.delete()
        }
    }

    private fun language(): String = sessionLanguage

    private suspend fun saveLocalFinal(id: String, text: String) {
        val transcript = draftTranscript
        val takeId = draftTakeId
        if (text.isBlank() || transcript == null) {
            if (takeId != null && appendTarget != null) {
                sessionRepository.finishTake(id, takeId, engine.elapsedMs.value)
            } else {
                sessionRepository.markDraftOnly(id, "Черновик · локально")
            }
            return
        }
        val durationMs = engine.elapsedMs.value
        persistFinal(
            id = id,
            text = text,
            transcript = transcript.copy(
                engineId = "${localModel.name} · локально",
                modelId = localModel.id,
            ),
            segments = listOf(
                Segment(
                    id = "${transcript.id}-final",
                    transcriptId = transcript.id,
                    startMs = 0,
                    endMs = durationMs,
                    text = text,
                ),
            ),
        )
    }

    private suspend fun persistFinal(
        id: String,
        text: String,
        transcript: Transcript,
        segments: List<Segment>,
    ) {
        val takeId = draftTakeId
        if (takeId == null) {
            sessionRepository.saveFinal(
                sessionId = id,
                finalTranscript = transcript,
                segments = segments,
            )
        } else {
            sessionRepository.saveTakeFinal(
                sessionId = id,
                takeId = takeId,
                takeText = text,
                takeDurationMs = engine.elapsedMs.value,
                finalTranscript = transcript,
                segments = segments,
            )
        }
    }

    private fun startPersistence() {
        persistJob?.cancel()
        persistJob = scope.launch {
            while (isActive) {
                delay(2_500)
                persistDraft(engine.elapsedMs.value, engine.segments.value, audioFile?.absolutePath)
            }
        }
    }

    private suspend fun persistDraft(durationMs: Long, currentSegments: List<Segment>, path: String?) {
        val id = _sessionId.value ?: return
        val transcript = draftTranscript ?: return
        val text = currentSegments.joinToString(" ") { it.text }.trim()
        sessionRepository.updateDraft(
            sessionId = id,
            text = text,
            durationMs = durationMs,
            audioPath = path,
            transcript = transcript,
            segments = currentSegments,
            takeId = draftTakeId,
        )
    }

    private fun reset() {
        _sessionId.value = null
        _createdAt.value = 0
        _error.value = null
        _preparing.value = false
        _transcribing.value = false
        _finishSheet.value = false
        _sttProgress.value = null
        draftTranscript = null
        draftTakeId = null
        appendTarget = null
        audioFile = null
    }
}
