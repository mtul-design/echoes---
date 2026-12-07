package com.echoes.app.core.audio

sealed interface RecordingState {
    data object Idle : RecordingState

    data object Preparing : RecordingState

    data object Recording : RecordingState

    data object Paused : RecordingState

    data object Finished : RecordingState

    data class Error(val message: String) : RecordingState
}

data class RecordingResult(
    val audioFile: String?,
    val durationMs: Long,
    val segments: List<com.echoes.app.core.model.Segment>,
)
