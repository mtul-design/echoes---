package com.echoes.app.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.echoes.app.core.data.SessionRepository
import com.echoes.app.core.data.SettingsRepository
import com.echoes.app.core.model.SessionSummary
import com.echoes.app.core.model.SortOrder
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class HomeUiState(
    val lastSession: SessionSummary? = null,
    val language: String = "auto",
    val saveAudio: Boolean = true,
)

class HomeViewModel(
    sessionRepository: SessionRepository,
    settingsRepository: SettingsRepository,
) : ViewModel() {
    val state = combine(
        sessionRepository.observeSessions("", SortOrder.NEWEST).map { it.firstOrNull() },
        settingsRepository.settings,
    ) { lastSession, settings ->
        HomeUiState(
            lastSession = lastSession,
            language = settings.language,
            saveAudio = settings.saveAudio,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState(),
    )

    companion object {
        fun factory(
            sessionRepository: SessionRepository,
            settingsRepository: SettingsRepository,
        ) = viewModelFactory {
            initializer { HomeViewModel(sessionRepository, settingsRepository) }
        }
    }
}
