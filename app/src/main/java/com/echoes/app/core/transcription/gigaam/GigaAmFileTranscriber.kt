package com.echoes.app.core.transcription.gigaam

import com.echoes.app.core.audio.WavChunker
import com.echoes.app.core.audio.WavPcmReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Final offline pass: 30 s chunks give GigaAM more context than the live preview.
 */
object GigaAmFileTranscriber {
    suspend fun transcribe(
        modelDir: File,
        wav: File,
        onProgress: (done: Int, total: Int) -> Unit,
    ): String = withContext(Dispatchers.Default) {
        val parts = WavChunker.split(
            source = wav,
            directory = wav.parentFile ?: File("."),
            maxDurationMs = 30_000,
            minDurationMs = 20_000,
        )
        val recognizer = GigaAmRecognizer(modelDir)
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
