package com.echoes.app.core.transcription.gigaam

import com.echoes.app.core.transcription.StreamingTranscriber
import com.echoes.app.core.transcription.TranscriptionEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

/**
 * GigaAM is a non-streaming model: it decodes whole chunks. Live preview uses
 * short 6-10 s chunks for low latency; the final text is re-decoded in 30 s
 * chunks after the recording stops.
 */
class GigaAmStreamingTranscriber(
    private val modelDir: File,
    private val scope: CoroutineScope,
) : StreamingTranscriber {
    private val mutableEvents = MutableSharedFlow<TranscriptionEvent>(
        extraBufferCapacity = 32,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    override val events: Flow<TranscriptionEvent> = mutableEvents.asSharedFlow()

    private val lock = Any()
    private var buffer = ShortArray(MAX_SAMPLES)
    private var count = 0
    private var processedSamples = 0L
    @Volatile
    private var closed = false
    private var recognizer: GigaAmRecognizer? = null
    private var worker: Job? = null

    override suspend fun start(language: String) {
        recognizer = withContext(Dispatchers.Default) {
            GigaAmRecognizer(modelDir)
        }
        closed = false
        worker = scope.launch(Dispatchers.Default) {
            while (isActive && !closed) {
                val chunk = takeChunk()
                if (chunk == null) {
                    delay(200)
                    continue
                }
                val text = runCatching { recognizer?.transcribe(chunk.samples) }
                    .getOrNull()
                    ?.trim()
                if (!text.isNullOrEmpty()) {
                    mutableEvents.tryEmit(
                        TranscriptionEvent.Final(
                            startMs = chunk.startMs,
                            endMs = chunk.endMs,
                            text = text,
                        ),
                    )
                }
            }
        }
    }

    override fun accept(samples: ShortArray) {
        if (closed || samples.isEmpty()) return
        synchronized(lock) {
            if (count + samples.size > buffer.size) {
                buffer = buffer.copyOf(maxOf(buffer.size * 2, count + samples.size))
            }
            samples.copyInto(buffer, count)
            count += samples.size
        }
    }

    override suspend fun finish() {
        closed = true
        worker?.join()
        worker = null
        val chunk = synchronized(lock) {
            if (count <= 0) return@synchronized null
            val samples = buffer.copyOf(count)
            val start = processedSamples
            processedSamples += count
            count = 0
            Chunk(
                samples = samples,
                startMs = start * 1000 / SAMPLE_RATE,
                endMs = processedSamples * 1000 / SAMPLE_RATE,
            )
        }
        if (chunk != null) {
            val text = runCatching { recognizer?.transcribe(chunk.samples) }
                .getOrNull()
                ?.trim()
            if (!text.isNullOrEmpty()) {
                mutableEvents.tryEmit(
                    TranscriptionEvent.Final(chunk.startMs, chunk.endMs, text),
                )
            }
        }
        recognizer?.close()
        recognizer = null
    }

    private fun takeChunk(): Chunk? {
        synchronized(lock) {
            if (count < MIN_SAMPLES) return null
            val cut = findCut(buffer, count)
            val samples = buffer.copyOf(cut)
            val start = processedSamples
            processedSamples += cut
            System.arraycopy(buffer, cut, buffer, 0, count - cut)
            count -= cut
            return Chunk(
                samples = samples,
                startMs = start * 1000 / SAMPLE_RATE,
                endMs = processedSamples * 1000 / SAMPLE_RATE,
            )
        }
    }

    private fun findCut(samples: ShortArray, size: Int): Int {
        val frame = 320
        val window = 15
        val start = MIN_SAMPLES
        val end = minOf(MAX_SAMPLES, size)
        if (end - start < window * frame) return end
        var bestStart = end
        var bestRms = Double.MAX_VALUE
        var sum = 0.0
        var index = start
        val values = DoubleArray(window)
        var valuesIndex = 0
        var valuesCount = 0

        while (index + frame <= end) {
            var energy = 0.0
            for (offset in 0 until frame) {
                val value = samples[index + offset].toDouble()
                energy += value * value
            }
            val rms = kotlin.math.sqrt(energy / frame)
            if (valuesCount < window) {
                values[valuesCount++] = rms
                sum += rms
            } else {
                sum += rms - values[valuesIndex]
                values[valuesIndex] = rms
                valuesIndex = (valuesIndex + 1) % window
            }
            if (valuesCount == window) {
                val average = sum / window
                if (average < bestRms) {
                    bestRms = average
                    bestStart = index + frame - window * frame
                }
            }
            index += frame
        }
        return if (bestRms < Double.MAX_VALUE) {
            (bestStart + window * frame / 2).coerceIn(start, end)
        } else {
            end
        }
    }

    private data class Chunk(
        val samples: ShortArray,
        val startMs: Long,
        val endMs: Long,
    )

    companion object {
        private const val SAMPLE_RATE = 16_000
        private const val MIN_SECONDS = 4
        private const val MAX_SECONDS = 6
        private const val MIN_SAMPLES = MIN_SECONDS * SAMPLE_RATE
        private const val MAX_SAMPLES = MAX_SECONDS * SAMPLE_RATE
    }
}
