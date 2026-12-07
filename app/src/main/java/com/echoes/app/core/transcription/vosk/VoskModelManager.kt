package com.echoes.app.core.transcription.vosk

import android.content.Context
import android.os.StatFs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

class VoskModelManager(private val context: Context) {
    private val modelsRoot = File(context.getExternalFilesDir(null) ?: context.filesDir, "models")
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

        val zip = File(context.cacheDir, "$MODEL_NAME.zip")
        try {
            download(zip, onProgress)
            unzip(zip, modelsRoot)
        } finally {
            zip.delete()
        }

        if (!isReady()) error("Модель распаковалась не полностью")
        modelDir
    }

    private fun download(destination: File, onProgress: (Float) -> Unit) {
        val connection = (URL(MODEL_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000
            readTimeout = 60_000
            instanceFollowRedirects = true
        }
        try {
            connection.connect()
            if (connection.responseCode !in 200..299) {
                error("Сервер модели ответил ${connection.responseCode}")
            }
            val total = connection.contentLengthLong
            var read = 0L
            connection.inputStream.use { input ->
                FileOutputStream(destination).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        read += count
                        if (total > 0) onProgress((read.toFloat() / total).coerceIn(0f, 1f))
                    }
                }
            }
            if (destination.length() < 1_000_000L) error("Файл модели скачался не полностью")
        } finally {
            connection.disconnect()
        }
    }

    private fun unzip(zip: File, destinationRoot: File) {
        val canonicalRoot = destinationRoot.canonicalPath + File.separator
        ZipInputStream(BufferedInputStream(FileInputStream(zip))).use { input ->
            var entry = input.nextEntry
            while (entry != null) {
                val output = File(destinationRoot, entry.name)
                if (!output.canonicalPath.startsWith(canonicalRoot)) {
                    error("Архив модели повреждён")
                }
                if (entry.isDirectory) {
                    output.mkdirs()
                } else {
                    output.parentFile?.mkdirs()
                    FileOutputStream(output).use { input.copyTo(it) }
                }
                input.closeEntry()
                entry = input.nextEntry
            }
        }
    }

    companion object {
        const val MODEL_NAME = "vosk-model-small-ru-0.22"
        private const val MODEL_URL = "https://alphacephei.com/vosk/models/$MODEL_NAME.zip"
        private const val MIN_FREE_BYTES = 300L * 1024 * 1024
    }
}
