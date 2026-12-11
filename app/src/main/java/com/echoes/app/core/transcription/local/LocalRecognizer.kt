package com.echoes.app.core.transcription.local

import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineNemoEncDecCtcModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import java.io.File

class LocalRecognizer(
    private val model: LocalSttModel,
    modelDir: File,
    language: String,
) : AutoCloseable {
    private val recognizer = OfflineRecognizer(
        config = OfflineRecognizerConfig(
            featConfig = FeatureConfig(
                sampleRate = SAMPLE_RATE,
                featureDim = model.featureDim,
            ),
            modelConfig = OfflineModelConfig(
                nemo = if (model.family == LocalModelFamily.NEMO_CTC) {
                    OfflineNemoEncDecCtcModelConfig(
                        model = File(modelDir, model.files.first().name).absolutePath,
                    )
                } else {
                    OfflineNemoEncDecCtcModelConfig()
                },
                whisper = if (model.family == LocalModelFamily.WHISPER) {
                    OfflineWhisperModelConfig(
                        encoder = File(modelDir, model.files[0].name).absolutePath,
                        decoder = File(modelDir, model.files[1].name).absolutePath,
                        language = language.takeIf { it.isNotBlank() && it != "auto" } ?: "ru",
                        task = "transcribe",
                    )
                } else {
                    OfflineWhisperModelConfig()
                },
                tokens = File(modelDir, model.tokensFile).absolutePath,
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
    }
}
