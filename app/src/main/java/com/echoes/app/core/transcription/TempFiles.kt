package com.echoes.app.core.transcription

import java.io.File

/** Temporary 16 kHz WAVs and chunks created while transcribing or re-transcribing. */
internal fun isSttTempFile(name: String): Boolean =
    name.contains("_final16k") || name.contains("_retrans16k")

/** Removes leftover STT temp files from a previous killed transcription run. */
internal fun cleanupSttTempFiles(directory: File) {
    directory.listFiles()?.forEach { file ->
        if (file.isFile && isSttTempFile(file.name)) {
            runCatching { file.delete() }
        }
    }
}
