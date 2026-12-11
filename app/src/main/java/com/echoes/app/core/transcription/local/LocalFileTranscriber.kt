package com.echoes.app.core.transcription.local

import com.echoes.app.core.audio.WavChunker
import com.echoes.app.core.audio.WavPcmReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Final offline pass: 30 s chunks give local models more context than the live preview.
 */
object LocalFileTranscriber {
    suspend fun transcribe(
        model: LocalSttModel,
        modelDir: File,
        wav: File,
        language: String,
        onProgress: (done: Int, total: Int) -> Unit,
    ): String = withContext(Dispatchers.Default) {
        val parts = WavChunker.split(
            source = wav,
            directory = wav.parentFile ?: File("."),
            maxDurationMs = 30_000,
            minDurationMs = 20_000,
        )
        val recognizer = LocalRecognizer(model, modelDir, language)
        try {
            val texts = mutableListOf<String>()
            parts.forEachIndexed { index, part ->
                onProgress(index + 1, parts.size)
                val samples = WavPcmReader.read(part)
                if (samples.isNotEmpty()) {
                    val text = recognizer.transcribe(samples).trim()
                    if (text.isNotEmpty()) texts += text
                }
            }
            texts.joinToString(" ").replace(Regex("\\s+"), " ").trim()
        } finally {
            recognizer.close()
            parts.forEach { part -> if (part != wav) part.delete() }
        }
    }
}
