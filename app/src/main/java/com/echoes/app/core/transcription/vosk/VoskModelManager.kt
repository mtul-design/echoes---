package com.echoes.app.core.transcription.vosk

import android.content.Context
import android.os.StatFs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

class VoskModelManager(private val context: Context) {
    private val modelsRoot = File(context.filesDir, "models")
    val modelDir = File(modelsRoot, MODEL_NAME)

    fun isReady(): Boolean = File(modelDir, "conf").isDirectory

    suspend fun ensureModel(onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        if (isReady()) return@withContext modelDir

        val freeBytes = StatFs(context.filesDir.absolutePath).availableBytes
        if (freeBytes < MIN_FREE_BYTES) {
            error("Недостаточно места для модели: нужно около 300 МБ")
        }

        modelsRoot.mkdirs()
        if (modelDir.exists()) modelDir.deleteRecursively()

        onProgress(0f)
        context.assets.open("models/$MODEL_NAME.zip").use { asset ->
            unzip(BufferedInputStream(asset), modelsRoot)
        }
        onProgress(1f)

        if (!isReady()) error("Модель распаковалась не полностью")
        modelDir
    }

    private fun unzip(input: InputStream, destinationRoot: File) {
        val canonicalRoot = destinationRoot.canonicalPath + File.separator
        ZipInputStream(input).use { archive ->
            var entry = archive.nextEntry
            while (entry != null) {
                val output = File(destinationRoot, entry.name)
                if (!output.canonicalPath.startsWith(canonicalRoot)) {
                    error("Архив модели повреждён")
                }
                if (entry.isDirectory) {
                    output.mkdirs()
                } else {
                    output.parentFile?.mkdirs()
                    FileOutputStream(output).use { archive.copyTo(it) }
                }
                archive.closeEntry()
                entry = archive.nextEntry
            }
        }
    }

    companion object {
        const val MODEL_NAME = "vosk-model-small-ru-0.22"
        private const val MIN_FREE_BYTES = 300L * 1024 * 1024
    }
}
