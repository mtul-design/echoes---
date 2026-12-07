package com.echoes.app.core.audio

import java.io.File
import java.io.RandomAccessFile

/**
 * WAV PCM16 is the first MVP sink: simple and crash-safe enough for the device.
 * shortcut: uncompressed audio is ~115 MB/hour, switch to AAC once the recorder is stable.
 */
class WavPcmSink(
    file: File,
    private val sampleRate: Int = 16_000,
    private val channels: Int = 1,
) : PcmSink {
    private val output: RandomAccessFile
    private var dataBytes = 0L
    private var closed = false

    init {
        file.parentFile?.mkdirs()
        output = RandomAccessFile(file, "rw")
        output.setLength(0)
        writeHeader()
    }

    override fun write(samples: ShortArray, count: Int) {
        if (closed || count <= 0) return
        val bytes = ByteArray(count * 2)
        var index = 0
        for (sampleIndex in 0 until count) {
            val value = samples[sampleIndex].toInt()
            bytes[index++] = (value and 0xFF).toByte()
            bytes[index++] = (value shr 8 and 0xFF).toByte()
        }
        output.write(bytes)
        dataBytes += bytes.size
    }

    override fun close() {
        if (closed) return
        closed = true
        runCatching {
            output.seek(4)
            output.writeIntLe((36 + dataBytes).toInt())
            output.seek(40)
            output.writeIntLe(dataBytes.toInt())
        }
        output.close()
    }

    private fun writeHeader() {
        output.seek(0)
        output.writeBytes("RIFF")
        output.writeIntLe(0)
        output.writeBytes("WAVE")
        output.writeBytes("fmt ")
        output.writeIntLe(16)
        output.writeShortLe(1)
        output.writeShortLe(channels)
        output.writeIntLe(sampleRate)
        output.writeIntLe(sampleRate * channels * 2)
        output.writeShortLe(channels * 2)
        output.writeShortLe(16)
        output.writeBytes("data")
        output.writeIntLe(0)
    }

    private fun RandomAccessFile.writeIntLe(value: Int) {
        write(byteArrayOf(
            (value and 0xFF).toByte(),
            (value shr 8 and 0xFF).toByte(),
            (value shr 16 and 0xFF).toByte(),
            (value shr 24 and 0xFF).toByte(),
        ))
    }

    private fun RandomAccessFile.writeShortLe(value: Int) {
        write(byteArrayOf(
            (value and 0xFF).toByte(),
            (value shr 8 and 0xFF).toByte(),
        ))
    }
}
