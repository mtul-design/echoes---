package com.echoes.app.core.model

enum class SessionStatus {
    DRAFT,
    REFINING,
    FINAL,
    DRAFT_ONLY,
}

enum class SortOrder {
    NEWEST,
    OLDEST,
}

enum class InsightKind {
    SUMMARY,
    HIGHLIGHTS,
}

enum class ThemeMode {
    LIGHT,
    DARK,
    SYSTEM,
}

enum class Palette {
    LAVENDER,
    MINT,
    SUNSET,
    GRAPHITE,
}

enum class VizStyle {
    WAVES,
    SPECTRUM,
}

enum class TranscriptionMode {
    BUILT_IN,
    API,
}

data class Settings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val palette: Palette = Palette.LAVENDER,
    val language: String = "auto",
    val liveText: Boolean = true,
    val saveAudio: Boolean = true,
    val autoTitle: Boolean = true,
    val viz: VizStyle = VizStyle.WAVES,
    val micGain: Float = 1f,
    val transcriptionMode: TranscriptionMode = TranscriptionMode.BUILT_IN,
    val audioAsked: Boolean = false,
    val sttModelId: String = "gigaam-v3",
    val summaryPrompt: String = "",
    val highlightsPrompt: String = "",
    val normalizePrompt: String = "",
)

data class Session(
    val id: String,
    val title: String,
    val createdAt: Long,
    val durationMs: Long,
    val audioPath: String?,
    val status: SessionStatus,
    val language: String,
    val engine: String,
    val revision: Int,
    val text: String,
    val transcript: Transcript? = null,
    val insights: List<Insight> = emptyList(),
    val takes: List<SessionTake> = emptyList(),
)

data class SessionTake(
    val id: String,
    val sessionId: String,
    val index: Int,
    val audioPath: String?,
    val durationMs: Long,
    val text: String,
    val createdAt: Long,
)

data class SessionSummary(
    val id: String,
    val title: String,
    val createdAt: Long,
    val durationMs: Long,
    val status: SessionStatus,
    val snippet: String,
    val hasAudio: Boolean,
    val hasInsights: Boolean,
    val deletedAt: Long? = null,
)

data class Transcript(
    val id: String,
    val sessionId: String,
    val revision: Int,
    val engineId: String,
    val modelId: String,
    val language: String,
    val createdAt: Long,
    val status: SessionStatus,
    val segments: List<Segment> = emptyList(),
)

data class Segment(
    val id: String,
    val transcriptId: String,
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val confidence: Float? = null,
)

data class Insight(
    val id: String,
    val sessionId: String,
    val kind: InsightKind,
    val content: InsightContent,
    val sourceHash: String,
    val createdAt: Long,
)

sealed interface InsightContent {
    data class Summary(val text: String) : InsightContent

    data class Highlights(
        val points: List<String>,
        val tasks: List<String>,
    ) : InsightContent
}
