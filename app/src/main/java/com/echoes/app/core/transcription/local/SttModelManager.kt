package com.echoes.app.core.transcription.local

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

data class SttModelState(
    val ready: Boolean = false,
    val downloading: Boolean = false,
    val progress: Float = 0f,
    val error: String? = null,
)

class SttModelManager(
    context: Context,
    private val scope: CoroutineScope,
) {
    private val root = File(context.filesDir, "models")
    private val mutex = Mutex()

    private val _states = MutableStateFlow(snapshot())
    val states: StateFlow<Map<String, SttModelState>> = _states.asStateFlow()

    fun isReady(model: LocalSttModel): Boolean = model.isReady(root)

    fun modelDir(model: LocalSttModel): File = model.dir(root)

    fun startDownload(model: LocalSttModel) {
        if (isReady(model) || _states.value[model.id]?.downloading == true) return
        scope.launch { runCatching { ensureModel(model) } }
    }

    fun delete(model: LocalSttModel) {
        if (_states.value[model.id]?.downloading == true) return
        model.dir(root).deleteRecursively()
        _states.value = snapshot()
    }

    suspend fun ensureModel(model: LocalSttModel): File = mutex.withLock {
        if (isReady(model)) {
            update(model.id) { it.copy(ready = true, error = null) }
            return model.dir(root)
        }
        update(model.id) { SttModelState(downloading = true) }
        try {
            withContext(Dispatchers.IO) {
                val dir = model.dir(root)
                dir.mkdirs()
                var done = 0L
                for (file in model.files) {
                    val target = File(dir, file.name)
                    val temp = File(dir, "${file.name}.part")
                    temp.delete()
                    download(file.url, temp, model.totalBytes, done, model.id)
                    check(temp.length() == file.bytes) {
                        "Файл ${file.name} скачался не полностью"
                    }
                    target.delete()
                    check(temp.renameTo(target)) { "Не удалось сохранить ${file.name}" }
                    done += file.bytes
                }
            }
            update(model.id) { SttModelState(ready = true, progress = 1f) }
            model.dir(root)
        } catch (error: Throwable) {
            model.files.forEach { File(model.dir(root), "${it.name}.part").delete() }
            update(model.id) {
                SttModelState(
                    error = error.message?.takeIf { it.isNotBlank() }
                        ?: "Не удалось скачать модель",
                )
            }
            throw error
        }
    }

    private fun download(
        url: String,
        target: File,
        totalBytes: Long,
        doneBytes: Long,
        modelId: String,
    ) {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 30_000
            readTimeout = 120_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "ECHOES-Android/1.0")
        }
        try {
            if (connection.responseCode !in 200..299) {
                connection.errorStream?.close()
                error("Не удалось скачать модель")
            }
            var written = 0L
            target.outputStream().buffered().use { output ->
                connection.inputStream.use { input ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val count = input.read(buffer)
                        if (count <= 0) break
                        output.write(buffer, 0, count)
                        written += count
                        update(modelId) {
                            it.copy(
                                downloading = true,
                                progress = ((doneBytes + written).toFloat() / totalBytes)
                                    .coerceIn(0f, 1f),
                            )
                        }
                    }
                }
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun snapshot(): Map<String, SttModelState> =
        LocalModels.all.associate { it.id to SttModelState(ready = it.isReady(root)) }

    private fun update(modelId: String, transform: (SttModelState) -> SttModelState) {
        val current = _states.value[modelId] ?: SttModelState()
        _states.value = _states.value.toMutableMap().apply {
            put(modelId, transform(current))
        }
    }
}
