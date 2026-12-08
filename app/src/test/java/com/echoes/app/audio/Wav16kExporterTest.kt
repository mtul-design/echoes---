package com.echoes.app.audio

import com.echoes.app.core.audio.Wav16kExporter
import com.echoes.app.core.audio.WavPcmSink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class Wav16kExporterTest {
    @Test
    fun export_downmixes48kTo16k() {
        val source = File.createTempFile("echoes-48k-", ".wav")
        val target = File.createTempFile("echoes-16k-", ".wav")
        try {
            val sink = WavPcmSink(source, sampleRate = 48_000)
            try {
                sink.write(shortArrayOf(300, 300, 300, 600, 600, 600), 6)
            } finally {
                sink.close()
            }

            assertTrue(Wav16kExporter.export(source, target))

            val bytes = target.readBytes()
            assertEquals(16_000, readInt(bytes, 24))
            assertEquals(4, readInt(bytes, 40))
            assertEquals(300, readShort(bytes, 44).toInt())
            assertEquals(600, readShort(bytes, 46).toInt())
        } finally {
            source.delete()
            target.delete()
        }
    }

    private fun readInt(bytes: ByteArray, offset: Int): Int =
        ByteBuffer.wrap(bytes, offset, 4).order(ByteOrder.LITTLE_ENDIAN).int

    private fun readShort(bytes: ByteArray, offset: Int): Short =
        ByteBuffer.wrap(bytes, offset, 2).order(ByteOrder.LITTLE_ENDIAN).short
}
