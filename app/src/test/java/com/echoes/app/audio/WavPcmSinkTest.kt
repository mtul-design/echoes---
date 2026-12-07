package com.echoes.app.audio

import com.echoes.app.core.audio.WavPcmSink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class WavPcmSinkTest {
    @Test
    fun writesValidWavHeaderAndPcm() {
        val file = File.createTempFile("echoes-wav-", ".wav")
        try {
            val sink = WavPcmSink(file)
            sink.write(shortArrayOf(1, -1, 0, 100), 4)
            sink.close()

            val bytes = file.readBytes()
            assertTrue(String(bytes, 0, 4) == "RIFF")
            assertTrue(String(bytes, 8, 4) == "WAVE")
            assertEquals(16_000, readInt(bytes, 24))
            assertEquals(8, readInt(bytes, 40))
            assertEquals(bytes.size, 44 + 8)
        } finally {
            file.delete()
        }
    }

    private fun readInt(bytes: ByteArray, offset: Int): Int =
        ByteBuffer.wrap(bytes, offset, 4).order(ByteOrder.LITTLE_ENDIAN).int
}
