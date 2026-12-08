package com.echoes.app.audio

import com.echoes.app.core.audio.WavChunker
import com.echoes.app.core.audio.WavPcmSink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID

class WavChunkerTest {
    @Test
    fun split_cutsNearSilenceAndKeepsChunksUnderLimit() {
        val dir = File(System.getProperty("java.io.tmpdir"), "echoes-chunks-${UUID.randomUUID()}")
        dir.mkdirs()
        val source = File(dir, "source.wav")
        val samples = ShortArray(16_000 * 8)
        for (second in 2 until 4) {
            val start = second * 16_000
            for (index in start until start + 16_000) samples[index] = 5_000
        }
        for (second in 6 until 8) {
            val start = second * 16_000
            for (index in start until start + 16_000) samples[index] = 5_000
        }
        val sink = WavPcmSink(source, 16_000)
        try {
            sink.write(samples, samples.size)
        } finally {
            sink.close()
        }

        try {
            val chunks = WavChunker.split(
                source = source,
                directory = dir,
                maxDurationMs = 5_000,
                minDurationMs = 3_000,
            )

            assertTrue("expected at least 2 chunks", chunks.size >= 2)
            chunks.forEach { chunk ->
                val duration = dataBytes(chunk) / 32_000.0
                assertTrue("chunk too long: $duration", duration <= 5.1)
            }
            val first = chunks.first()
            val firstDuration = dataBytes(first) / 32_000.0
            assertTrue("first chunk too short: $firstDuration", firstDuration >= 3.0)
            assertTrue("first chunk should end near silence", tailIsQuiet(first))
        } finally {
            dir.deleteRecursively()
        }
    }

    private fun dataBytes(file: File): Int =
        ByteBuffer.wrap(file.readBytes(), 40, 4).order(ByteOrder.LITTLE_ENDIAN).int

    private fun tailIsQuiet(file: File): Boolean {
        val bytes = file.readBytes()
        val size = dataBytes(file)
        val start = 44 + size - 320
        if (start < 44) return true
        var sum = 0L
        for (offset in start until start + 320 step 2) {
            val sample = ByteBuffer.wrap(bytes, offset, 2).order(ByteOrder.LITTLE_ENDIAN).short
            sum += kotlin.math.abs(sample.toInt())
        }
        return sum / 160 < 300
    }
}
