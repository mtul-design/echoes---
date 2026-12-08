package com.echoes.app.core.audio

import java.io.File
import java.io.FileInputStream

object WavPcmReader {
    fun read(file: File): ShortArray {
        val length = file.length()
        if (length <= HEADER_SIZE) return ShortArray(0)
        val bytes = ByteArray((length - HEADER_SIZE).toInt())
        FileInputStream(file).use { input ->
            input.skip(HEADER_SIZE.toLong())
            var offset = 0
            while (offset < bytes.size) {
                val read = input.read(bytes, offset, bytes.size - offset)
                if (read <= 0) break
                offset += read
            }
            if (offset < bytes.size) return ShortArray(0)
        }
        val samples = ShortArray(bytes.size / 2)
        for (index in samples.indices) {
            samples[index] = ((bytes[index * 2].toInt() and 0xFF) or
                (bytes[index * 2 + 1].toInt() shl 8)).toShort()
        }
        return samples
    }

    private const val HEADER_SIZE = 44
}
