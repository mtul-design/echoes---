package com.echoes.app.core.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

sealed interface UpdateInstallState {
    data object Idle : UpdateInstallState
    data class Downloading(val version: String, val percent: Int) : UpdateInstallState
    data class Failed(val version: String, val message: String) : UpdateInstallState
}

/**
 * Downloads the release APK into the app cache, validates it and hands it to
 * the system package installer. Validating before install avoids the
 * "package is corrupted" error caused by a truncated browser download.
 */
class UpdateInstaller(
    private val context: Context,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow<UpdateInstallState>(UpdateInstallState.Idle)
    val state: StateFlow<UpdateInstallState> = _state.asStateFlow()

    private var job: Job? = null

    fun install(info: UpdateInfo) {
        if (job?.isActive == true) return
        val url = info.apkUrl
        if (url.isNullOrBlank()) {
            openPage(info.pageUrl)
            return
        }

        _state.value = UpdateInstallState.Downloading(info.version, 0)
        job = scope.launch {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            updatesDir.listFiles()?.forEach { it.delete() }
            val safeVersion = info.version.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val target = File(updatesDir, "ECHOES-$safeVersion-debug.apk")
            val part = File(updatesDir, target.name + ".part")
            try {
                val error = withContext(Dispatchers.IO) { downloadAndValidate(url, part, info) }
                if (error != null) {
                    part.delete()
                    _state.value = UpdateInstallState.Failed(info.version, error)
                    return@launch
                }
                if (!part.renameTo(target)) {
                    part.copyTo(target, overwrite = true)
                    part.delete()
                }
                withContext(Dispatchers.Main) {
                    openInstaller(target)
                    _state.value = UpdateInstallState.Idle
                }
            } catch (error: Throwable) {
                part.delete()
                _state.value = UpdateInstallState.Failed(
                    info.version,
                    error.message?.takeIf { it.isNotBlank() } ?: "Не удалось скачать обновление",
                )
            }
        }
    }

    private fun downloadAndValidate(
        url: String,
        part: File,
        info: UpdateInfo,
    ): String? {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 60_000
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/vnd.android.package-archive")
            setRequestProperty("User-Agent", "ECHOES-Android/${info.version}")
        }

        try {
            if (connection.responseCode !in 200..299) {
                return "GitHub ответил ${connection.responseCode}"
            }
            val total = connection.contentLengthLong.takeIf { it > 0 } ?: info.apkSize ?: -1L
            val digest = MessageDigest.getInstance("SHA-256")
            var received = 0L
            var lastPercent = -1
            connection.inputStream.use { input ->
                FileOutputStream(part).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        received += read
                        if (total > 0) {
                            val percent = (received * 100 / total).toInt().coerceIn(0, 100)
                            if (percent != lastPercent) {
                                lastPercent = percent
                                _state.value = UpdateInstallState.Downloading(info.version, percent)
                            }
                        }
                    }
                }
            }
            if (total > 0 && received != total) {
                return "Файл скачан не полностью ($received из $total байт)"
            }
            if (info.apkSize != null && part.length() != info.apkSize) {
                return "Размер файла не совпадает с релизом"
            }
            val actualDigest = digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
            if (info.apkDigest != null && !actualDigest.equals(info.apkDigest, ignoreCase = true)) {
                return "Контрольная сумма файла не совпадает"
            }
            return validateApk(part)
        } finally {
            connection.disconnect()
        }
    }

    private fun validateApk(file: File): String? {
        val packageManager = context.packageManager
        val archive = packageManager.getPackageArchiveInfo(
            file.absolutePath,
            PackageManager.GET_SIGNING_CERTIFICATES,
        ) ?: return "Скачанный APK повреждён"

        if (archive.packageName != context.packageName) {
            return "APK относится к другому приложению"
        }

        val installed = packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_SIGNING_CERTIFICATES,
        )
        if (archive.longVersionCode <= installed.longVersionCode) {
            return "Эта версия уже установлена"
        }

        val installedSigners = installed.signingInfo?.apkContentsSigners
            ?.map { it.toCharsString() }
            ?.toSet()
            .orEmpty()
        val archiveSigners = archive.signingInfo?.apkContentsSigners
            ?.map { it.toCharsString() }
            ?.toSet()
            .orEmpty()
        if (installedSigners.isNotEmpty() && archiveSigners.isNotEmpty() &&
            installedSigners != archiveSigners
        ) {
            return "Подпись APK не совпадает с установленной версией"
        }
        return null
    }

    private fun openInstaller(file: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    private fun openPage(pageUrl: String) {
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(pageUrl))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }
}
