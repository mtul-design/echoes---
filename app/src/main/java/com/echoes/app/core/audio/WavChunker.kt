package com.echoes.app.core.audio

import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import kotlin.math.sqrt

/**
 * Splits a 16 kHz WAV into chunks under the speech API size limit.
 * Cuts near the quietest 300 ms window after the minimum chunk length.
 */
object WavChunker {
    private const val HEADER_SIZE = 44
    private const val SAMPLE_RATE = 16_000
    private const val FRAME_SAMPLES = 320
    private const val SILENCE_FRAMES = 15

    fun split(
        source: File,
        directory: File,
        maxDurationMs: Int = 360_000,
        minDurationMs: Int = 300_000,
    ): List<File> {
        val header = ByteArray(HEADER_SIZE)
        FileInputStream(source).use { input ->
            if (!readFully(input, header, HEADER_SIZE)) return listOf(source)
        }
        if (String(header, 0, 4) != "RIFF" || String(header, 8, 4) != "WAVE") return listOf(source)
        if (readIntLe(header, 24) != SAMPLE_RATE) return listOf(source)

        val maxSamples = maxDurationMs / 1_000 * SAMPLE_RATE
        val minSamples = minDurationMs / 1_000 * SAMPLE_RATE
        if (maxSamples <= 0) return listOf(source)

        directory.listFiles { file ->
            file != source &&
                file.name.startsWith("${source.nameWithoutExtension}_part") &&
                file.extension == "wav"
        }?.forEach { it.delete() }

        val buffer = ShortArray(maxSamples + FRAME_SAMPLES)
        val frames = DoubleArray(SILENCE_FRAMES)
        var frameIndex = 0
        var frameCount = 0
        var frameSum = 0.0
        var bestRms = Double.MAX_VALUE
        var bestCut = -1
        var count = 0
        var chunkIndex = 0
        val files = ArrayList<File>()
        val byteBuffer = ByteArray(FRAME_SAMPLES * 2)

        BufferedInputStream(FileInputStream(source), 64 * 1024).use { input ->
            input.skip(HEADER_SIZE.toLong())
            while (true) {
                val read = readUpTo(input, byteBuffer)
                val samples = read / 2
                if (samples <= 0) break
                var sum = 0.0
                for (index in 0 until samples) {
                    val value = (byteBuffer[index * 2].toInt() and 0xFF) or
                        (byteBuffer[index * 2 + 1].toInt() shl 8)
                    val sample = value.toShort()
                    buffer[count + index] = sample
                    sum += sample.toDouble() * sample
                }
                count += samples
                val rms = sqrt(sum / samples)

                if (frameCount < SILENCE_FRAMES) {
                    frames[frameCount++] = rms
                    frameSum += rms
                } else {
                    frameSum += rms - frames[frameIndex]
                    frames[frameIndex] = rms
                    frameIndex = (frameIndex + 1) % SILENCE_FRAMES
                }
                if (count >= minSamples && frameCount == SILENCE_FRAMES) {
                    val average = frameSum / SILENCE_FRAMES
                    if (average < bestRms) {
                        bestRms = average
                        bestCut = count - SILENCE_FRAMES * FRAME_SAMPLES
                    }
                }

                if (count >= maxSamples) {
                    val cut = if (bestCut in 1 until count) {
                        (bestCut + SILENCE_FRAMES / 2 * FRAME_SAMPLES).coerceAtMost(count)
                    } else {
                        count
                    }
                    if (cut > 0) {
                        files += writeChunk(buffer, cut, directory, source, chunkIndex++)
                    }
                    System.arraycopy(buffer, cut, buffer, 0, count - cut)
                    count -= cut
                    frameIndex = 0
                    frameCount = 0
                    frameSum = 0.0
                    bestRms = Double.MAX_VALUE
                    bestCut = -1
                }
            }
        }
        if (count > 0) {
            files += writeChunk(buffer, count, directory, source, chunkIndex)
        }
        return files.ifEmpty { listOf(source) }
    }

    private fun writeChunk(
        samples: ShortArray,
        count: Int,
        directory: File,
        source: File,
        index: Int,
    ): File {
        val file = File(directory, "${source.nameWithoutExtension}_part${index + 1}.wav")
        val sink = WavPcmSink(file, SAMPLE_RATE)
        try {
            sink.write(samples, count)
        } finally {
            sink.close()
        }
        return file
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
