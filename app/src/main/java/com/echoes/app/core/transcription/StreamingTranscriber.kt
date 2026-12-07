package com.echoes.app.core.transcription

import kotlinx.coroutines.flow.Flow

sealed interface TranscriptionEvent {
    data class Partial(val text: String) : TranscriptionEvent
    data class Final(val startMs: Long, val endMs: Long, val text: String) : TranscriptionEvent
}

interface StreamingTranscriber {
    val events: Flow<TranscriptionEvent>

    suspend fun start(language: String)

    fun accept(samples: ShortArray)

    suspend fun finish()
}
