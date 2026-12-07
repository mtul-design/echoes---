package com.echoes.app.core.transcription.vosk

import com.echoes.app.core.transcription.StreamingTranscriber
import com.echoes.app.core.transcription.TranscriptionEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer

class VoskStreamingTranscriber(
    private val model: Model,
    private val sampleRate: Float = 16_000f,
) : StreamingTranscriber {

    private val mutableEvents = MutableSharedFlow<TranscriptionEvent>(
        extraBufferCapacity = 128,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    override val events: Flow<TranscriptionEvent> = mutableEvents.asSharedFlow()

    private var recognizer: Recognizer? = null

    override suspend fun start(language: String) {
        withContext(Dispatchers.Default) {
            recognizer?.close()
            recognizer = Recognizer(model, sampleRate)
        }
    }

    override fun accept(samples: ShortArray) {
        if (samples.isEmpty()) return
        synchronized(this) {
            val current = recognizer ?: return
            val bytes = ByteArray(samples.size * 2)
            var index = 0
            for (sample in samples) {
                bytes[index++] = (sample.toInt() and 0xFF).toByte()
                bytes[index++] = (sample.toInt() shr 8 and 0xFF).toByte()
            }
            if (current.acceptWaveForm(bytes, bytes.size)) {
                parseFinal(current.result)?.let(mutableEvents::tryEmit)
            } else {
                val partial = JSONObject(current.partialResult).optString("partial").trim()
                if (partial.isNotEmpty()) mutableEvents.tryEmit(TranscriptionEvent.Partial(partial))
            }
        }
    }

    override suspend fun finish() {
        val final = synchronized(this) {
            val current = recognizer ?: return
            val event = parseFinal(current.finalResult)
            current.close()
            recognizer = null
            event
        }
        final?.let(mutableEvents::tryEmit)
    }

    fun close() {
        synchronized(this) {
            recognizer?.close()
            recognizer = null
        }
    }

    private fun parseFinal(json: String): TranscriptionEvent.Final? {
        val root = JSONObject(json)
        val text = root.optString("text").trim()
        if (text.isEmpty()) return null
        val words = root.optJSONArray("result")
        val startMs = if (words != null && words.length() > 0) {
            (words.getJSONObject(0).optDouble("start", 0.0) * 1000).toLong()
        } else 0L
        val endMs = if (words != null && words.length() > 0) {
            (words.getJSONObject(words.length() - 1).optDouble("end", 0.0) * 1000).toLong()
        } else 0L
        return TranscriptionEvent.Final(startMs, endMs, text)
    }
}
