package com.echoes.app.core.transcription.local

import java.io.File

enum class LocalModelFamily {
    NEMO_CTC,
    WHISPER,
}

data class LocalModelFile(
    val name: String,
    val url: String,
    val bytes: Long,
)

data class LocalSttModel(
    val id: String,
    val name: String,
    val description: String,
    val approxMb: Int,
    val family: LocalModelFamily,
    val featureDim: Int,
    val dirName: String,
    val files: List<LocalModelFile>,
    val livePreview: Boolean = true,
) {
    val tokensFile: String
        get() = files.last().name

    fun dir(root: File): File = File(root, dirName)

    fun isReady(root: File): Boolean {
        val dir = dir(root)
        return files.all { File(dir, it.name).length() == it.bytes }
    }

    val totalBytes: Long
        get() = files.sumOf { it.bytes }
}

object LocalModels {
    private const val HF = "https://huggingface.co/csukuangfj"

    val GIGAAM = LocalSttModel(
        id = "gigaam-v3",
        name = "GigaAM-v3",
        description = "Русская модель Sber. Лучшее качество для русского, работает офлайн.",
        approxMb = 215,
        family = LocalModelFamily.NEMO_CTC,
        featureDim = 64,
        dirName = "gigaam-v3",
        files = listOf(
            LocalModelFile(
                name = "model.int8.onnx",
                url = "https://huggingface.co/nocmt/GigaAM-v3-E2E-CTC-int8-ONNX/resolve/main/model.int8.onnx",
                bytes = 224_893_668L,
            ),
            LocalModelFile(
                name = "tokens.txt",
                url = "https://huggingface.co/nocmt/GigaAM-v3-E2E-CTC-int8-ONNX/resolve/main/tokens.txt",
                bytes = 2_007L,
            ),
        ),
    )

    val WHISPER_TINY = LocalSttModel(
        id = "whisper-tiny",
        name = "Whisper tiny",
        description = "Быстрая мультиязычная модель. Русский текст заметно проще GigaAM, зато ~2× меньше.",
        approxMb = 104,
        family = LocalModelFamily.WHISPER,
        featureDim = 80,
        dirName = "whisper-tiny",
        livePreview = false,
        files = listOf(
            LocalModelFile(
                name = "tiny-encoder.int8.onnx",
                url = "$HF/sherpa-onnx-whisper-tiny/resolve/main/tiny-encoder.int8.onnx",
                bytes = 12_937_772L,
            ),
            LocalModelFile(
                name = "tiny-decoder.int8.onnx",
                url = "$HF/sherpa-onnx-whisper-tiny/resolve/main/tiny-decoder.int8.onnx",
                bytes = 89_855_401L,
            ),
            LocalModelFile(
                name = "tiny-tokens.txt",
                url = "$HF/sherpa-onnx-whisper-tiny/resolve/main/tiny-tokens.txt",
                bytes = 816_730L,
            ),
        ),
    )

    val WHISPER_BASE = LocalSttModel(
        id = "whisper-base",
        name = "Whisper base",
        description = "Точнее tiny, но медленнее. Хорошо понимает другие языки, русский — средне.",
        approxMb = 161,
        family = LocalModelFamily.WHISPER,
        featureDim = 80,
        dirName = "whisper-base",
        livePreview = false,
        files = listOf(
            LocalModelFile(
                name = "base-encoder.int8.onnx",
                url = "$HF/sherpa-onnx-whisper-base/resolve/main/base-encoder.int8.onnx",
                bytes = 29_120_534L,
            ),
            LocalModelFile(
                name = "base-decoder.int8.onnx",
                url = "$HF/sherpa-onnx-whisper-base/resolve/main/base-decoder.int8.onnx",
                bytes = 130_672_026L,
            ),
            LocalModelFile(
                name = "base-tokens.txt",
                url = "$HF/sherpa-onnx-whisper-base/resolve/main/base-tokens.txt",
                bytes = 816_730L,
            ),
        ),
    )

    val all: List<LocalSttModel> = listOf(GIGAAM, WHISPER_TINY, WHISPER_BASE)

    fun byId(id: String): LocalSttModel = all.firstOrNull { it.id == id } ?: GIGAAM
}
