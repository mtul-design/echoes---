package com.echoes.app.core.update

import com.echoes.app.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(
    val version: String,
    val apkUrl: String?,
    val pageUrl: String,
    val apkSize: Long? = null,
    val apkDigest: String? = null,
)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class Available(val info: UpdateInfo) : UpdateState
    data object UpToDate : UpdateState
    data class Error(val message: String) : UpdateState
}

class UpdateChecker(
    private val scope: CoroutineScope,
    private val currentVersion: String = BuildConfig.VERSION_NAME,
) {
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    fun check() {
        if (_state.value == UpdateState.Checking) return
        _state.value = UpdateState.Checking
        scope.launch {
            _state.value = withContext(Dispatchers.IO) { fetch() }
        }
    }

    private fun fetch(): UpdateState {
        val connection = runCatching {
            (URL(RELEASE_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 15_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "ECHOES-Android/$currentVersion")
            }
        }.getOrElse { return UpdateState.Error(it.message ?: "Нет соединения") }

        return try {
            if (connection.responseCode !in 200..299) {
                return UpdateState.Error("GitHub ответил ${connection.responseCode}")
            }
            val root = JSONObject(
                connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() },
            )
            val tag = root.optString("tag_name").trim().removePrefix("v").removePrefix("V")
            val pageUrl = root.optString("html_url").ifBlank { RELEASES_PAGE }
            if (tag.isBlank()) return UpdateState.Error("Релиз без тега")
            if (!isNewer(tag, currentVersion)) return UpdateState.UpToDate

            val assets = root.optJSONArray("assets")
            var apkUrl: String? = null
            var apkSize: Long? = null
            var apkDigest: String? = null
            if (assets != null) {
                for (index in 0 until assets.length()) {
                    val asset = assets.optJSONObject(index) ?: continue
                    val name = asset.optString("name").lowercase()
                    if (name.endsWith(".apk")) {
                        apkUrl = asset.optString("browser_download_url").ifBlank { null }
                        apkSize = asset.optLong("size", 0L).takeIf { it > 0L }
                        apkDigest = asset.optString("digest")
                            .trim()
                            .substringAfter(':')
                            .takeIf { it.isNotBlank() }
                            ?.lowercase()
                        break
                    }
                }
            }
            UpdateState.Available(UpdateInfo(tag, apkUrl, pageUrl, apkSize, apkDigest))
        } catch (error: Throwable) {
            UpdateState.Error(error.message?.takeIf { it.isNotBlank() } ?: "Не удалось проверить")
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        private const val RELEASE_URL =
            "https://api.github.com/repos/mtul-design/echoes---/releases/latest"
        const val RELEASES_PAGE = "https://github.com/mtul-design/echoes---/releases"
    }
}

fun isNewer(candidate: String, current: String): Boolean {
    fun parts(value: String) = value
        .split('.', '-', '+')
        .mapNotNull { it.takeWhile(Char::isDigit).toIntOrNull() }
    val left = parts(candidate)
    val right = parts(current)
    for (index in 0 until maxOf(left.size, right.size)) {
        val a = left.getOrElse(index) { 0 }
        val b = right.getOrElse(index) { 0 }
        if (a != b) return a > b
    }
    return false
}
