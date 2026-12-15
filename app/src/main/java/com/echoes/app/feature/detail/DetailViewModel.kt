package com.echoes.app.feature.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.echoes.app.core.ai.AiAction
import com.echoes.app.core.ai.buildInsight
import com.echoes.app.core.data.SessionRepository
import com.echoes.app.core.transcription.RetranscribeResult
import com.echoes.app.core.transcription.SessionRetranscriber
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class DetailViewModel(
    private val repository: SessionRepository,
    private val sessionId: String,
    private val retranscriber: SessionRetranscriber,
) : ViewModel() {
    val session = repository.observeSession(sessionId).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = null,
    )

    private val _retranscribing = MutableStateFlow(false)
    val retranscribing: StateFlow<Boolean> = _retranscribing.asStateFlow()

    private val _retranscribeProgress = MutableStateFlow<String?>(null)
    val retranscribeProgress: StateFlow<String?> = _retranscribeProgress.asStateFlow()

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
        viewModelScope.launch {
            repository.clearAudio(sessionId)
            onDeleted()
        }
    }

    fun retranscribe(
        onDone: () -> Unit = {},
        onError: (String) -> Unit = {},
    ) {
        if (_retranscribing.value) return
        viewModelScope.launch {
            _retranscribing.value = true
            _retranscribeProgress.value = null
            try {
                when (val result = retranscriber.retranscribe(sessionId) { message ->
                        _retranscribeProgress.value = message
                    }) {
                    RetranscribeResult.Success -> onDone()
                    is RetranscribeResult.Error -> onError(result.message)
                }
            } finally {
                _retranscribing.value = false
                _retranscribeProgress.value = null
            }
        }
    }

    companion object {
        fun factory(
            repository: SessionRepository,
            sessionId: String,
            retranscriber: SessionRetranscriber,
        ) = viewModelFactory {
            initializer { DetailViewModel(repository, sessionId, retranscriber) }
        }
    }
}
