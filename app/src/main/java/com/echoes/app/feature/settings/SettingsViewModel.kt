package com.echoes.app.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.echoes.app.core.data.SettingsRepository
import com.echoes.app.core.model.Palette
import com.echoes.app.core.model.Settings
import com.echoes.app.core.model.ThemeMode
import com.echoes.app.core.model.VizStyle
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val repository: SettingsRepository,
) : ViewModel() {
    val state = repository.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = Settings(),
    )

    fun setTheme(theme: ThemeMode) = update { it.copy(theme = theme) }

    fun setPalette(palette: Palette) = update { it.copy(palette = palette) }

    fun setLanguage(language: String) = update { it.copy(language = language) }

    fun setLiveText(enabled: Boolean) = update { it.copy(liveText = enabled) }

    fun setSaveAudio(enabled: Boolean) = update { it.copy(saveAudio = enabled) }

    fun setAutoTitle(enabled: Boolean) = update { it.copy(autoTitle = enabled) }

    fun setViz(viz: VizStyle) = update { it.copy(viz = viz) }

    private fun update(transform: (Settings) -> Settings) {
        viewModelScope.launch {
            repository.update(transform)
        }
    }

    companion object {
        fun factory(repository: SettingsRepository) = viewModelFactory {
            initializer { SettingsViewModel(repository) }
        }
    }
}
