package com.echoes.app.core.audio

import com.echoes.app.core.model.Segment
import com.echoes.app.core.transcription.StreamingTranscriber
import com.echoes.app.core.transcription.TranscriptionEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.sqrt

class RecordingEngine(
    private val sourceFactory: () -> PcmSource = { AudioRecordPcmSource() },
    private val sinkFactory: (File) -> PcmSink = {
        WavPcmSink(it, AudioRecordPcmSource.SAMPLE_RATE)
    },
    private val clock: () -> Long = System::currentTimeMillis,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow<RecordingState>(RecordingState.Idle)
    val state: StateFlow<RecordingState> = _state.asStateFlow()

    private val _partial = MutableStateFlow("")
    val partial: StateFlow<String> = _partial.asStateFlow()

    private val _segments = MutableStateFlow<List<Segment>>(emptyList())
    val segments: StateFlow<List<Segment>> = _segments.asStateFlow()

    private val _elapsedMs = MutableStateFlow(0L)
    val elapsedMs: StateFlow<Long> = _elapsedMs.asStateFlow()

    private val _level = MutableStateFlow(0f)
    val level: StateFlow<Float> = _level.asStateFlow()

    private var source: PcmSource? = null
    private var sink: PcmSink? = null
    private var transcriber: StreamingTranscriber? = null
    private var transcriptId: String = ""
    private var audioFile: File? = null
    private var readJob: Job? = null
    private var collectJob: Job? = null
    private var timerJob: Job? = null
    private var recording = false
    private var paused = false
    private var baseMs = 0L
    private var startedAt = 0L
    private var micGain = 1f
    private var downsampler: PcmDownsampler? = null

    suspend fun start(
        audioFile: File,
        language: String,
        transcriber: StreamingTranscriber?,
        transcriptId: String,
        micGain: Float = 1f,
    ) {
        check(_state.value == RecordingState.Idle || _state.value is RecordingState.Error)
        _state.value = RecordingState.Preparing
        _partial.value = ""
        _segments.value = emptyList()
        _elapsedMs.value = 0
        _level.value = 0f
        baseMs = 0
        this.audioFile = audioFile
        this.transcriptId = transcriptId
        this.micGain = micGain.coerceIn(0.5f, 1.5f)
        this.downsampler = PcmDownsampler(
            (AudioRecordPcmSource.SAMPLE_RATE / TARGET_SAMPLE_RATE).coerceAtLeast(1),
        )

        try {
            withContext(Dispatchers.IO) {
                val newSource = sourceFactory()
                val newSink = sinkFactory(audioFile)
                transcriber?.start(language)
                newSource.start()
                source = newSource
                sink = newSink
                this@RecordingEngine.transcriber = transcriber
            }
            recording = true
            paused = false
            startedAt = clock()
            _state.value = RecordingState.Recording
            collectJob = scope.launch { collectEvents() }
            launchReader()
            launchTimer()
        } catch (error: Throwable) {
            cleanup()
            _state.value = RecordingState.Error(
                error.message ?: "Не удалось начать запись",
            )
            throw error
        }
    }

    fun pause() {
        if (_state.value != RecordingState.Recording) return
        baseMs = currentElapsed()
        _elapsedMs.value = baseMs
        paused = true
        readJob?.cancel()
        readJob = null
        runCatching { source?.stop() }
        _partial.value = ""
        _state.value = RecordingState.Paused
    }

    fun resume() {
        if (_state.value != RecordingState.Paused) return
        paused = false
        startedAt = clock()
        runCatching { source?.start() }
        _state.value = RecordingState.Recording
        launchReader()
    }

    suspend fun stop(): RecordingResult {
        if (!recording) {
            return RecordingResult(audioFile?.absolutePath, _elapsedMs.value, _segments.value)
        }
        baseMs = currentElapsed()
        _elapsedMs.value = baseMs
        recording = false
        paused = false
        readJob?.cancel()
        readJob = null
        runCatching { source?.stop() }
        runCatching { source?.release() }
        source = null

        runCatching { transcriber?.finish() }
        delay(120)
        collectJob?.cancel()
        collectJob = null
        timerJob?.cancel()
        timerJob = null
        transcriber = null

        runCatching { sink?.close() }
        sink = null
        _partial.value = ""
        _state.value = RecordingState.Finished
        return RecordingResult(audioFile?.absolutePath, baseMs, _segments.value)
    }

    fun discard() {
        recording = false
        paused = false
        readJob?.cancel()
        readJob = null
        collectJob?.cancel()
        collectJob = null
        timerJob?.cancel()
        timerJob = null
        runCatching { source?.stop() }
        runCatching { source?.release() }
        runCatching { sink?.close() }
        source = null
        sink = null
        transcriber = null
        _partial.value = ""
        _segments.value = emptyList()
        _elapsedMs.value = 0
        _level.value = 0f
        _state.value = RecordingState.Idle
    }

    private fun launchReader() {
        readJob?.cancel()
        readJob = scope.launch(Dispatchers.IO) {
            val buffer = ShortArray(3_200)
            while (isActive && recording && !paused) {
                val count = runCatching { source?.read(buffer) ?: 0 }.getOrDefault(0)
                if (count > 0) {
                    applyGain(buffer, count)
                    sink?.write(buffer, count)
                    val voskSamples = downsampler?.process(buffer, count)
                        ?: buffer.copyOf(count)
                    transcriber?.accept(voskSamples)
                    updateLevel(buffer, count)
                } else {
                    delay(5)
                }
            }
        }
    }

    private fun launchTimer() {
        timerJob?.cancel()
        timerJob = scope.launch {
            while (isActive && recording) {
                _elapsedMs.value = currentElapsed()
                delay(200)
            }
        }
    }

    private suspend fun collectEvents() {
        val events = transcriber?.events ?: return
        events.collect { event ->
            when (event) {
                is TranscriptionEvent.Partial -> _partial.value = event.text
                is TranscriptionEvent.Final -> {
                    val text = event.text.trim()
                    if (text.isNotEmpty()) {
                        val segment = Segment(
                            id = "$transcriptId-${_segments.value.size + 1}",
                            transcriptId = transcriptId,
                            startMs = event.startMs,
                            endMs = event.endMs,
                            text = text,
                        )
                        _segments.value = _segments.value + segment
                    }
                    _partial.value = ""
                }
            }
        }
    }

    private fun applyGain(buffer: ShortArray, count: Int) {
        if (micGain == 1f) return
        for (index in 0 until count) {
            buffer[index] = (buffer[index] * micGain)
                .toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }
    }

    private fun updateLevel(buffer: ShortArray, count: Int) {
        var sum = 0.0
        for (index in 0 until count) {
            val value = buffer[index] / 32_768.0
            sum += value * value
        }
        val rms = sqrt(sum / count).toFloat().coerceIn(0f, 1f)
        _level.value = (_level.value * 0.7f + rms * 0.3f).coerceIn(0f, 1f)
    }

    private fun currentElapsed(): Long =
        if (recording && !paused) baseMs + (clock() - startedAt) else baseMs

    companion object {
        private const val TARGET_SAMPLE_RATE = 16_000
    }

    private fun cleanup() {
        recording = false
        readJob?.cancel()
        collectJob?.cancel()
        timerJob?.cancel()
        runCatching { source?.stop() }
        runCatching { source?.release() }
        runCatching { sink?.close() }
        source = null
        sink = null
        transcriber = null
    }
}
