package com.echoes.app.core.audio

/**
 * Averages groups of samples to convert 48 kHz PCM16 to the 16 kHz stream Vosk expects.
 */
class PcmDownsampler(private val factor: Int) {
    private val pending = ShortArray(factor)
    private var pendingCount = 0

    fun process(input: ShortArray, count: Int): ShortArray {
        if (factor <= 1) return input.copyOf(count)
        val output = ShortArray((pendingCount + count) / factor)
        var outputIndex = 0
        var inputIndex = 0

        while (pendingCount < factor && inputIndex < count) {
            pending[pendingCount++] = input[inputIndex++]
        }
        if (pendingCount == factor) {
            output[outputIndex++] = average(pending, factor)
            pendingCount = 0
        }
        while (inputIndex + factor <= count) {
            var sum = 0
            for (offset in 0 until factor) sum += input[inputIndex + offset]
            output[outputIndex++] = (sum / factor).toShort()
            inputIndex += factor
        }
        while (inputIndex < count) {
            pending[pendingCount++] = input[inputIndex++]
        }

        return if (outputIndex == output.size) output else output.copyOf(outputIndex)
    }

    private fun average(samples: ShortArray, count: Int): Short {
        var sum = 0
        for (index in 0 until count) sum += samples[index]
        return (sum / count).toShort()
    }
}
