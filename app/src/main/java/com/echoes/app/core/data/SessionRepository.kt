package com.echoes.app.core.data

import androidx.room.withTransaction
import com.echoes.app.core.data.db.EchoesDatabase
import com.echoes.app.core.data.db.InsightEntity
import com.echoes.app.core.data.db.SegmentEntity
import com.echoes.app.core.data.db.SessionDao
import com.echoes.app.core.data.db.TranscriptEntity
import com.echoes.app.core.data.db.toDomain
import com.echoes.app.core.data.db.toEntity
import com.echoes.app.core.data.db.toSummary
import com.echoes.app.core.model.Insight
import com.echoes.app.core.model.Segment
import com.echoes.app.core.model.Session
import com.echoes.app.core.model.SessionStatus
import com.echoes.app.core.model.SessionSummary
import com.echoes.app.core.model.SortOrder
import com.echoes.app.core.model.Transcript
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.io.File

class SessionRepository(
    private val database: EchoesDatabase,
    private val dao: SessionDao,
) {
    fun observeSessions(query: String, sort: SortOrder): Flow<List<SessionSummary>> =
        dao.observeSessions(query.trim())
            .map { rows ->
                val summaries = rows.map { it.toSummary() }
                if (sort == SortOrder.OLDEST) summaries.reversed() else summaries
            }

    fun observeTrash(): Flow<List<SessionSummary>> =
        dao.observeTrash().map { rows -> rows.map { it.toSummary() } }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeSession(id: String): Flow<Session?> =
        dao.observeSession(id).flatMapLatest { session ->
            if (session == null) {
                flowOf(null)
            } else {
                combine(dao.observeTranscript(id), dao.observeInsights(id)) { transcript, insights ->
                    transcript to insights
                }.flatMapLatest { (transcript, insights) ->
                    val segments = if (transcript == null) {
                        flowOf(emptyList<SegmentEntity>())
                    } else {
                        dao.observeSegments(transcript.id)
                    }
                    segments.map { entities ->
                        session.toDomain(
                            transcript = transcript?.toDomain(entities.map { it.toDomain() }),
                            insights = insights.mapNotNull { it.toDomain() },
                        )
                    }
                }
            }
        }

    suspend fun createDraft(session: Session, transcript: Transcript, segments: List<Segment>) {
        database.withTransaction {
            dao.upsertSession(session.toEntity())
            dao.upsertTranscript(transcript.toEntity())
            dao.deleteSegments(transcript.id)
            dao.insertSegments(segments.map { it.toEntity() })
        }
    }

    suspend fun updateDraft(
        sessionId: String,
        text: String,
        durationMs: Long,
        audioPath: String?,
        transcript: Transcript,
        segments: List<Segment>,
    ) {
        database.withTransaction {
            val existing = dao.getSession(sessionId) ?: return@withTransaction
            dao.upsertSession(
                existing.copy(
                    text = text,
                    durationMs = durationMs,
                    audioPath = audioPath,
                    revision = transcript.revision,
                ),
            )
            dao.upsertTranscript(transcript.toEntity())
            dao.deleteSegments(transcript.id)
            dao.insertSegments(segments.map { it.toEntity() })
        }
    }

    suspend fun saveFinal(sessionId: String, finalTranscript: Transcript, segments: List<Segment>) {
        database.withTransaction {
            val existing = dao.getSession(sessionId) ?: return@withTransaction
            val revision = existing.revision + 1
            val transcript = finalTranscript.copy(revision = revision)
            dao.upsertTranscript(transcript.toEntity())
            dao.deleteSegments(transcript.id)
            dao.insertSegments(segments.map { it.toEntity() })
            dao.upsertSession(
                existing.copy(
                    status = SessionStatus.FINAL.name,
                    engine = transcript.engineId,
                    revision = revision,
                    text = segments.joinToString(separator = " ") { it.text }.trim(),
                ),
            )
        }
    }

    suspend fun markRefining(sessionId: String) {
        val existing = dao.getSession(sessionId) ?: return
        dao.upsertSession(existing.copy(status = SessionStatus.REFINING.name))
    }

    suspend fun markDraftOnly(sessionId: String, engine: String) {
        val existing = dao.getSession(sessionId) ?: return
        dao.upsertSession(existing.copy(status = SessionStatus.DRAFT_ONLY.name, engine = engine))
    }

    suspend fun saveInsight(insight: Insight) {
        dao.upsertInsight(insight.toEntity())
    }

    suspend fun rename(id: String, title: String) = dao.rename(id, title)

    suspend fun trash(id: String, at: Long = System.currentTimeMillis()) = dao.softDelete(id, at)

    suspend fun trashAll(at: Long = System.currentTimeMillis()) = dao.softDeleteAll(at)

    suspend fun restore(id: String) = dao.restore(id)

    suspend fun clearAudio(id: String) = dao.clearAudio(id)

    suspend fun purge(id: String) {
        val session = dao.getSession(id)
        dao.hardDelete(id)
        session?.audioPath?.let { path -> runCatching { File(path).delete() } }
    }

    suspend fun purgeExpired(now: Long, ttlMs: Long): List<String> = database.withTransaction {
        val cutoff = now - ttlMs
        val expired = dao.expiredSessions(cutoff)
        dao.purgeExpired(cutoff)
        expired.mapNotNull { it.audioPath }
    }

    suspend fun transcriptCount(sessionId: String): Int = dao.transcriptCount(sessionId)

    companion object {
        const val TRASH_TTL_MS: Long = 14L * 24 * 60 * 60 * 1000
    }
}
