package com.echoes.app.core.data.db

import com.echoes.app.core.model.Insight
import com.echoes.app.core.model.InsightContent
import com.echoes.app.core.model.InsightKind
import com.echoes.app.core.model.Segment
import com.echoes.app.core.model.Session
import com.echoes.app.core.model.SessionStatus
import com.echoes.app.core.model.SessionSummary
import com.echoes.app.core.model.SessionTake
import com.echoes.app.core.model.Transcript
import org.json.JSONArray
import org.json.JSONObject

fun SessionEntity.toDomain(
    transcript: Transcript? = null,
    insights: List<Insight> = emptyList(),
    takes: List<SessionTake> = emptyList(),
): Session = Session(
    id = id,
    title = title,
    createdAt = createdAt,
    durationMs = durationMs,
    audioPath = audioPath,
    status = status.toSessionStatus(),
    language = language,
    engine = engine,
    revision = revision,
    text = text,
    transcript = transcript,
    insights = insights,
    takes = takes,
)

fun TakeEntity.toDomain(): SessionTake = SessionTake(
    id = id,
    sessionId = sessionId,
    index = takeIndex,
    audioPath = audioPath,
    durationMs = durationMs,
    text = text,
    createdAt = createdAt,
)

fun SessionTake.toEntity(): TakeEntity = TakeEntity(
    id = id,
    sessionId = sessionId,
    takeIndex = index,
    audioPath = audioPath,
    durationMs = durationMs,
    text = text,
    createdAt = createdAt,
)

fun SessionRow.toSummary(): SessionSummary = SessionSummary(
    id = session.id,
    title = session.title,
    createdAt = session.createdAt,
    durationMs = session.durationMs,
    status = session.status.toSessionStatus(),
    snippet = session.text,
    hasAudio = session.audioPath != null,
    hasInsights = hasInsights,
    deletedAt = session.deletedAt,
)

fun Session.toEntity(): SessionEntity = SessionEntity(
    id = id,
    title = title,
    createdAt = createdAt,
    durationMs = durationMs,
    audioPath = audioPath,
    status = status.name,
    language = language,
    engine = engine,
    revision = revision,
    text = text,
    deletedAt = null,
    aiHash = null,
)

fun TranscriptEntity.toDomain(segments: List<Segment>) = Transcript(
    id = id,
    sessionId = sessionId,
    revision = revision,
    engineId = engineId,
    modelId = modelId,
    language = language,
    createdAt = createdAt,
    status = status.toSessionStatus(),
    segments = segments,
)

fun Transcript.toEntity(): TranscriptEntity = TranscriptEntity(
    id = id,
    sessionId = sessionId,
    revision = revision,
    engineId = engineId,
    modelId = modelId,
    language = language,
    createdAt = createdAt,
    status = status.name,
)

fun SegmentEntity.toDomain(): Segment = Segment(
    id = id,
    transcriptId = transcriptId,
    startMs = startMs,
    endMs = endMs,
    text = text,
    confidence = confidence,
)

fun Segment.toEntity(): SegmentEntity = SegmentEntity(
    id = id,
    transcriptId = transcriptId,
    startMs = startMs,
    endMs = endMs,
    text = text,
    confidence = confidence,
)

fun InsightEntity.toDomain(): Insight? {
    val insightKind = runCatching { InsightKind.valueOf(kind) }.getOrNull() ?: return null
    val root = JSONObject(contentJson)
    val content = when (insightKind) {
        InsightKind.SUMMARY -> InsightContent.Summary(root.optString("text"))
        InsightKind.HIGHLIGHTS -> InsightContent.Highlights(
            points = root.optJSONArray("points").toStringList(),
            tasks = root.optJSONArray("tasks").toStringList(),
        )
    }
    return Insight(
        id = id,
        sessionId = sessionId,
        kind = insightKind,
        content = content,
        sourceHash = sourceHash,
        createdAt = createdAt,
    )
}

fun Insight.toEntity(): InsightEntity = InsightEntity(
    id = id,
    sessionId = sessionId,
    kind = kind.name,
    contentJson = when (val value = content) {
        is InsightContent.Summary -> JSONObject().put("text", value.text).toString()
        is InsightContent.Highlights -> JSONObject()
            .put("points", JSONArray(value.points))
            .put("tasks", JSONArray(value.tasks))
            .toString()
    },
    sourceHash = sourceHash,
    createdAt = createdAt,
)

private fun String.toSessionStatus(): SessionStatus =
    runCatching { SessionStatus.valueOf(this) }.getOrDefault(SessionStatus.DRAFT)

private fun JSONArray?.toStringList(): List<String> {
    if (this == null) return emptyList()
    return buildList {
        for (index in 0 until length()) add(optString(index))
    }.filter { it.isNotBlank() }
}
