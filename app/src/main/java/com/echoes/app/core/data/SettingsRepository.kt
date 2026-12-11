package com.echoes.app.core.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.echoes.app.core.model.Palette
import com.echoes.app.core.model.Settings
import com.echoes.app.core.model.ThemeMode
import com.echoes.app.core.model.TranscriptionMode
import com.echoes.app.core.model.VizStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

interface SettingsRepository {
    val settings: Flow<Settings>

    suspend fun update(transform: (Settings) -> Settings)
}

class DataStoreSettingsRepository(
    private val dataStore: DataStore<Preferences>,
) : SettingsRepository {
    override val settings: Flow<Settings> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { it.toSettings() }

    override suspend fun update(transform: (Settings) -> Settings) {
        dataStore.edit { preferences ->
            preferences.write(transform(preferences.toSettings()))
        }
    }

    private fun Preferences.toSettings(): Settings = Settings(
        theme = this[Keys.theme].toEnum(ThemeMode.SYSTEM),
        palette = this[Keys.palette].toEnum(Palette.LAVENDER),
        language = this[Keys.language] ?: "auto",
        liveText = this[Keys.liveText] ?: true,
        saveAudio = this[Keys.saveAudio] ?: true,
        autoTitle = this[Keys.autoTitle] ?: true,
        viz = this[Keys.viz].toEnum(VizStyle.WAVES),
        micGain = this[Keys.micGain] ?: 1f,
        transcriptionMode = this[Keys.transcriptionMode]
            .toEnum(TranscriptionMode.BUILT_IN),
        audioAsked = this[Keys.audioAsked] ?: false,
        sttModelId = this[Keys.sttModelId] ?: "gigaam-v3",
        summaryPrompt = this[Keys.summaryPrompt] ?: "",
        highlightsPrompt = this[Keys.highlightsPrompt] ?: "",
        normalizePrompt = this[Keys.normalizePrompt] ?: "",
    )

    private fun MutablePreferences.write(settings: Settings) {
        this[Keys.theme] = settings.theme.name
        this[Keys.palette] = settings.palette.name
        this[Keys.language] = settings.language
        this[Keys.liveText] = settings.liveText
        this[Keys.saveAudio] = settings.saveAudio
        this[Keys.autoTitle] = settings.autoTitle
        this[Keys.viz] = settings.viz.name
        this[Keys.micGain] = settings.micGain
        this[Keys.transcriptionMode] = settings.transcriptionMode.name
        this[Keys.audioAsked] = settings.audioAsked
        this[Keys.sttModelId] = settings.sttModelId
        this[Keys.summaryPrompt] = settings.summaryPrompt
        this[Keys.highlightsPrompt] = settings.highlightsPrompt
        this[Keys.normalizePrompt] = settings.normalizePrompt
    }

    private object Keys {
        val theme = stringPreferencesKey("theme")
        val palette = stringPreferencesKey("palette")
        val language = stringPreferencesKey("language")
        val liveText = booleanPreferencesKey("live_text")
        val saveAudio = booleanPreferencesKey("save_audio")
        val autoTitle = booleanPreferencesKey("auto_title")
        val viz = stringPreferencesKey("viz")
        val micGain = floatPreferencesKey("mic_gain")
        val transcriptionMode = stringPreferencesKey("transcription_mode")
        val audioAsked = booleanPreferencesKey("audio_asked")
        val sttModelId = stringPreferencesKey("stt_model_id")
        val summaryPrompt = stringPreferencesKey("summary_prompt")
        val highlightsPrompt = stringPreferencesKey("highlights_prompt")
        val normalizePrompt = stringPreferencesKey("normalize_prompt")
    }
}

private inline fun <reified T : Enum<T>> String?.toEnum(fallback: T): T =
    this?.let { value -> runCatching { enumValueOf<T>(value) }.getOrNull() } ?: fallback
