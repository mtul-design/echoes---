package com.echoes.app.feature.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.echoes.app.core.ai.AiAction
import com.echoes.app.core.ai.buildInsight
import com.echoes.app.core.data.SessionRepository
import com.echoes.app.core.model.Session
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

class DetailViewModel(
    private val repository: SessionRepository,
    private val sessionId: String,
) : ViewModel() {
    val session = repository.observeSession(sessionId).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = null,
    )

    fun rename(title: String) {
        if (title.isBlank()) return
        viewModelScope.launch { repository.rename(sessionId, title.trim()) }
    }

    fun delete() {
        viewModelScope.launch { repository.trash(sessionId) }
    }

    fun saveInsight(action: AiAction, text: String) {
        val source = session.value?.text.orEmpty()
        val insight = buildInsight(
            action = action,
            sessionId = sessionId,
            text = text,
            sourceHash = source.hashCode().toString(),
        ) ?: return
        viewModelScope.launch { repository.saveInsight(insight) }
    }

    fun applyNormalizedText(text: String) {
        if (text.isBlank()) return
        viewModelScope.launch { repository.updateText(sessionId, text.trim()) }
    }

    fun deleteAudio(onDeleted: () -> Unit = {}) {
        val path = session.value?.audioPath
        viewModelScope.launch {
            repository.clearAudio(sessionId)
            if (path != null) runCatching { File(path).delete() }
            onDeleted()
        }
    }

    companion object {
        fun factory(repository: SessionRepository, sessionId: String) = viewModelFactory {
            initializer { DetailViewModel(repository, sessionId) }
        }
    }
}
