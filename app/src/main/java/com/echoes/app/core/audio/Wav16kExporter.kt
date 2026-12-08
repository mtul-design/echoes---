package com.echoes.app.core.audio

import java.io.File
import java.io.FileInputStream
import java.io.InputStream

/**
 * Creates a 16 kHz copy of our 48 kHz WAV for speech APIs with upload size limits.
 */
object Wav16kExporter {
    private const val HEADER_SIZE = 44
    private const val TARGET_RATE = 16_000

    fun export(source: File, target: File): Boolean {
        val header = ByteArray(HEADER_SIZE)
        FileInputStream(source).use { input ->
            if (!readFully(input, header, HEADER_SIZE)) return false
        }
        if (String(header, 0, 4) != "RIFF" || String(header, 8, 4) != "WAVE") return false
        val sourceRate = readIntLe(header, 24)
        val factor = sourceRate / TARGET_RATE
        if (factor < 2) return false
        val groupBytes = factor * 2
        val chunkBytes = groupBytes * 2_048
        val buffer = ByteArray(chunkBytes)
        val sink = WavPcmSink(target, TARGET_RATE)
        var success = false

        try {
            FileInputStream(source).use { input ->
                input.skip(HEADER_SIZE.toLong())
                while (true) {
                    val read = readUpTo(input, buffer)
                    if (read <= 0) break
                    val usable = read - read % groupBytes
                    if (usable == 0) break
                    val groups = usable / groupBytes
                    val out = ShortArray(groups)
                    for (group in 0 until groups) {
                        var sum = 0
                        for (sample in 0 until factor) {
                            val index = group * groupBytes + sample * 2
                            val value = (buffer[index].toInt() and 0xFF) or
                                (buffer[index + 1].toInt() shl 8)
                            sum += value.toShort()
                        }
                        out[group] = (sum / factor).toShort()
                    }
                    sink.write(out, groups)
                    if (read < chunkBytes) break
                }
            }
            success = true
        } finally {
            sink.close()
            if (!success) target.delete()
        }
        return success
    }

    private fun readFully(input: InputStream, buffer: ByteArray, length: Int): Boolean {
        var offset = 0
        while (offset < length) {
            val read = input.read(buffer, offset, length - offset)
            if (read <= 0) return false
            offset += read
        }
        return true
    }

    private fun readUpTo(input: InputStream, buffer: ByteArray): Int {
        var offset = 0
        while (offset < buffer.size) {
            val read = input.read(buffer, offset, buffer.size - offset)
            if (read <= 0) break
            offset += read
        }
        return offset
    }

    private fun readIntLe(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 3].toInt() and 0xFF) shl 24)
}
