package com.echoes.app.core.transcription.gigaam

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class GigaAmModelState(
    val ready: Boolean = false,
    val downloading: Boolean = false,
    val progress: Float = 0f,
    val error: String? = null,
)

class GigaAmModelManager(
    context: Context,
    private val scope: CoroutineScope,
) {
    private val modelsRoot = File(context.filesDir, "models")
    val modelDir = File(modelsRoot, "gigaam-v3")
    val modelFile = File(modelDir, MODEL_FILE)
    val tokensFile = File(modelDir, TOKENS_FILE)
    private val mutex = Mutex()

    private val _state = MutableStateFlow(
        GigaAmModelState(ready = isReady()),
    )
    val state: StateFlow<GigaAmModelState> = _state.asStateFlow()

    init {
        // Remove the previous bundled Vosk model left in app storage.
        File(modelsRoot, "vosk-model-small-ru-0.22").deleteRecursively()
    }

    fun isReady(): Boolean =
        modelFile.length() == MODEL_BYTES && tokensFile.length() == TOKENS_BYTES

    fun startDownload() {
        if (_state.value.downloading || isReady()) return
        scope.launch {
            runCatching { ensureModel() }
        }
    }

    suspend fun ensureModel(): File = mutex.withLock {
        if (isReady()) {
            _state.value = GigaAmModelState(ready = true)
            return modelDir
        }
        _state.value = GigaAmModelState(downloading = true, progress = 0f)
        try {
            withContext(Dispatchers.IO) {
                modelDir.mkdirs()
                val modelTemp = File(modelDir, "$MODEL_FILE.part")
                val tokensTemp = File(modelDir, "$TOKENS_FILE.part")
                modelTemp.delete()
                tokensTemp.delete()
                download(MODEL_URL, modelTemp, 0L, "Не удалось скачать модель GigaAM")
                download(
                    TOKENS_URL,
                    tokensTemp,
                    MODEL_BYTES,
                    "Не удалось скачать словарь GigaAM",
                )
                check(modelTemp.length() == MODEL_BYTES) {
                    "Модель GigaAM скачалась не полностью"
                }
                check(tokensTemp.length() == TOKENS_BYTES) {
                    "Словарь GigaAM скачался не полностью"
                }
                modelFile.delete()
                tokensFile.delete()
                modelTemp.renameTo(modelFile)
                tokensTemp.renameTo(tokensFile)
            }
            _state.value = GigaAmModelState(ready = true, progress = 1f)
            modelDir
        } catch (error: Throwable) {
            File(modelDir, "$MODEL_FILE.part").delete()
            File(modelDir, "$TOKENS_FILE.part").delete()
            _state.value = GigaAmModelState(
                error = error.message?.takeIf { it.isNotBlank() }
                    ?: "Не удалось скачать модель GigaAM",
            )
            throw error
        }
    }

    private fun download(url: String, target: File, baseBytes: Long, errorText: String) {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 30_000
            readTimeout = 120_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "ECHOES-Android/1.0")
        }
        try {
            if (connection.responseCode !in 200..299) {
                connection.errorStream?.close()
                error(errorText)
            }
            val total = MODEL_BYTES + TOKENS_BYTES
            var written = 0L
            target.outputStream().buffered().use { output ->
                connection.inputStream.use { input ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val count = input.read(buffer)
                        if (count <= 0) break
                        output.write(buffer, 0, count)
                        written += count
                        _state.value = GigaAmModelState(
                            downloading = true,
                            progress = ((baseBytes + written).toFloat() / total).coerceIn(0f, 1f),
                        )
                    }
                }
            }
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        const val MODEL_FILE = "model.int8.onnx"
        const val TOKENS_FILE = "tokens.txt"
        const val MODEL_BYTES = 224_893_668L
        const val TOKENS_BYTES = 2_007L
        private const val MODEL_URL =
            "https://huggingface.co/nocmt/GigaAM-v3-E2E-CTC-int8-ONNX/resolve/main/model.int8.onnx"
        private const val TOKENS_URL =
            "https://huggingface.co/nocmt/GigaAM-v3-E2E-CTC-int8-ONNX/resolve/main/tokens.txt"
    }
}
