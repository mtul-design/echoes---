package com.echoes.app.core.transcription.gigaam

import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineNemoEncDecCtcModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import java.io.File

class GigaAmRecognizer(modelDir: File) : AutoCloseable {
    private val recognizer = OfflineRecognizer(
        config = OfflineRecognizerConfig(
            featConfig = FeatureConfig(
                sampleRate = SAMPLE_RATE,
                featureDim = FEATURE_DIM,
            ),
            modelConfig = OfflineModelConfig(
                nemo = OfflineNemoEncDecCtcModelConfig(
                    model = File(modelDir, GigaAmModelManager.MODEL_FILE).absolutePath,
                ),
                tokens = File(modelDir, GigaAmModelManager.TOKENS_FILE).absolutePath,
                numThreads = 4,
            ),
            decodingMethod = "greedy_search",
        ),
    )

    fun transcribe(samples: ShortArray): String {
        if (samples.isEmpty()) return ""
        val floats = FloatArray(samples.size) { samples[it] / 32_768f }
        val stream = recognizer.createStream()
        return try {
            stream.acceptWaveform(floats, SAMPLE_RATE)
            recognizer.decode(stream)
            recognizer.getResult(stream).text.trim()
        } finally {
            stream.release()
        }
    }

    override fun close() {
        recognizer.release()
    }

    companion object {
        const val SAMPLE_RATE = 16_000
        private const val FEATURE_DIM = 64
    }
}
