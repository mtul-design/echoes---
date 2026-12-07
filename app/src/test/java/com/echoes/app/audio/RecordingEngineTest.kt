package com.echoes.app.audio

import com.echoes.app.core.audio.PcmSource
import com.echoes.app.core.audio.RecordingEngine
import com.echoes.app.core.audio.RecordingState
import com.echoes.app.core.audio.WavPcmSink
import com.echoes.app.core.transcription.StreamingTranscriber
import com.echoes.app.core.transcription.TranscriptionEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class RecordingEngineTest {
    @Test
    fun startPauseResumeStop_keepSegmentsAndAudio() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val file = File.createTempFile("echoes-engine-", ".wav")
        val engine = RecordingEngine(
            sourceFactory = { FakeSource() },
            sinkFactory = { WavPcmSink(it) },
            clock = { System.currentTimeMillis() },
            scope = scope,
        )
        val transcriber = FakeTranscriber()
        try {
            engine.start(file, "ru", transcriber, "t1")
            delay(120)
            assertEquals(RecordingState.Recording, engine.state.value)
            assertTrue(engine.elapsedMs.value > 0)

            engine.pause()
            delay(40)
            assertEquals(RecordingState.Paused, engine.state.value)
            val pausedAt = engine.elapsedMs.value
            delay(60)
            assertEquals(pausedAt, engine.elapsedMs.value)

            engine.resume()
            delay(60)
            assertEquals(RecordingState.Recording, engine.state.value)

            val result = engine.stop()
            assertEquals(RecordingState.Finished, engine.state.value)
            assertTrue(result.durationMs > 0)
            assertTrue(result.segments.isNotEmpty())
            assertTrue(file.length() > 44)
        } finally {
            scope.cancel()
            file.delete()
        }
    }

    private class FakeSource : PcmSource {
        private var stopped = false

        override fun start() {
            stopped = false
        }

        override fun read(buffer: ShortArray): Int {
            if (stopped) return 0
            Thread.sleep(2)
            for (index in buffer.indices) buffer[index] = 1_000
            return buffer.size
        }

        override fun stop() {
            stopped = true
        }

        override fun release() = Unit
    }

    private class FakeTranscriber : StreamingTranscriber {
        private val mutableEvents = MutableSharedFlow<TranscriptionEvent>(extraBufferCapacity = 64)
        override val events: Flow<TranscriptionEvent> = mutableEvents
        private var accepted = 0

        override suspend fun start(language: String) = Unit

        override fun accept(samples: ShortArray) {
            accepted++
            if (accepted % 4 == 0) {
                mutableEvents.tryEmit(
                    TranscriptionEvent.Final(
                        startMs = accepted.toLong(),
                        endMs = accepted.toLong() + 10,
                        text = "сегмент $accepted",
                    ),
                )
            } else {
                mutableEvents.tryEmit(TranscriptionEvent.Partial("процесс $accepted"))
            }
        }

        override suspend fun finish() {
            mutableEvents.tryEmit(TranscriptionEvent.Final(0, accepted.toLong(), "финал"))
        }
    }
}
