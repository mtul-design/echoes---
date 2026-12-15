package com.echoes.app.core.data

import androidx.room.withTransaction
import com.echoes.app.core.data.db.EchoesDatabase
import com.echoes.app.core.data.db.InsightEntity
import com.echoes.app.core.data.db.SegmentEntity
import com.echoes.app.core.data.db.SessionDao
import com.echoes.app.core.data.db.TakeEntity
import com.echoes.app.core.data.db.TranscriptEntity
import com.echoes.app.core.data.db.toDomain
import com.echoes.app.core.data.db.toEntity
import com.echoes.app.core.data.db.toSummary
import com.echoes.app.core.model.Insight
import com.echoes.app.core.model.Segment
import com.echoes.app.core.model.Session
import com.echoes.app.core.model.SessionStatus
import com.echoes.app.core.model.SessionSummary
import com.echoes.app.core.model.SessionTake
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
                combine(
                    dao.observeTranscript(id),
                    dao.observeInsights(id),
                    dao.observeTakes(id),
                ) { transcript, insights, takes ->
                    Triple(transcript, insights, takes)
                }.flatMapLatest { (transcript, insights, takes) ->
                    val segments = if (transcript == null) {
                        flowOf(emptyList<SegmentEntity>())
                    } else {
                        dao.observeSegments(transcript.id)
                    }
                    segments.map { entities ->
                        session.toDomain(
                            transcript = transcript?.toDomain(entities.map { it.toDomain() }),
                            insights = insights.mapNotNull { it.toDomain() },
                            takes = takes.map { it.toDomain() },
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
        takeId: String? = null,
    ) {
        database.withTransaction {
            val existing = dao.getSession(sessionId) ?: return@withTransaction
            val takes = if (takeId != null) {
                val take = dao.getTakes(sessionId).firstOrNull { it.id == takeId }
                if (take != null) {
                    dao.upsertTake(take.copy(text = text, durationMs = durationMs, audioPath = audioPath))
                }
                dao.getTakes(sessionId)
            } else {
                emptyList()
            }
            dao.upsertSession(
                if (takeId != null) {
                    existing.copy(
                        text = joinTakeTexts(takes),
                        durationMs = takes.sumOf { it.durationMs },
                        audioPath = takes.firstOrNull { !it.audioPath.isNullOrBlank() }?.audioPath,
                        revision = transcript.revision,
                    )
                } else {
                    existing.copy(
                        text = text,
                        durationMs = durationMs,
                        audioPath = audioPath,
                        revision = transcript.revision,
                    )
                },
            )
            dao.upsertTranscript(transcript.toEntity())
            dao.deleteSegments(transcript.id)
            dao.insertSegments(segments.map { it.toEntity() })
        }
    }

    suspend fun getSession(id: String): Session? {
        val entity = dao.getSession(id) ?: return null
        return entity.toDomain(takes = dao.getTakes(id).map { it.toDomain() })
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

    suspend fun setStatusAndEngine(sessionId: String, status: SessionStatus, engine: String) {
        dao.updateStatusAndEngine(sessionId, status.name, engine)
    }

    suspend fun saveInsight(insight: Insight) {
        dao.upsertInsight(insight.toEntity())
    }

    suspend fun upsertTake(take: SessionTake) = dao.upsertTake(take.toEntity())

    fun observeTakes(sessionId: String): Flow<List<SessionTake>> =
        dao.observeTakes(sessionId).map { takes -> takes.map { it.toDomain() } }

    suspend fun updateTakeDraft(
        sessionId: String,
        takeId: String,
        text: String,
        durationMs: Long,
        audioPath: String?,
    ) {
        database.withTransaction {
            val take = dao.getTakes(sessionId).firstOrNull { it.id == takeId } ?: return@withTransaction
            dao.upsertTake(take.copy(text = text, durationMs = durationMs, audioPath = audioPath))
            val existing = dao.getSession(sessionId) ?: return@withTransaction
            val takes = dao.getTakes(sessionId)
            dao.upsertSession(
                existing.copy(
                    text = joinTakeTexts(takes),
                    durationMs = takes.sumOf { it.durationMs },
                    audioPath = takes.firstOrNull { !it.audioPath.isNullOrBlank() }?.audioPath,
                ),
            )
        }
    }

    suspend fun saveTakeFinal(
        sessionId: String,
        takeId: String,
        takeText: String,
        takeDurationMs: Long,
        finalTranscript: Transcript,
        segments: List<Segment>,
    ) {
        database.withTransaction {
            val existing = dao.getSession(sessionId) ?: return@withTransaction
            val revision = existing.revision + 1
            val transcript = finalTranscript.copy(revision = revision)
            dao.upsertTranscript(transcript.toEntity())
            dao.deleteSegments(transcript.id)
            dao.insertSegments(segments.map { it.toEntity() })
            val take = dao.getTakes(sessionId).firstOrNull { it.id == takeId }
            if (take != null) {
                dao.upsertTake(
                    take.copy(
                        text = takeText,
                        durationMs = takeDurationMs,
                        audioPath = take.audioPath,
                    ),
                )
            }
            val takes = dao.getTakes(sessionId)
            dao.upsertSession(
                existing.copy(
                    status = SessionStatus.FINAL.name,
                    engine = transcript.engineId,
                    revision = revision,
                    text = joinTakeTexts(takes),
                    durationMs = takes.sumOf { it.durationMs },
                    audioPath = takes.firstOrNull { !it.audioPath.isNullOrBlank() }?.audioPath,
                ),
            )
        }
    }

    suspend fun finishTake(sessionId: String, takeId: String, durationMs: Long) = database.withTransaction {
        val take = dao.getTakes(sessionId).firstOrNull { it.id == takeId } ?: return@withTransaction
        dao.upsertTake(take.copy(durationMs = durationMs))
        val existing = dao.getSession(sessionId) ?: return@withTransaction
        val takes = dao.getTakes(sessionId)
        dao.upsertSession(
            existing.copy(
                durationMs = takes.sumOf { it.durationMs },
                status = SessionStatus.FINAL.name,
            ),
        )
    }

    suspend fun deleteTake(sessionId: String, takeId: String) {
        database.withTransaction {
            dao.deleteTake(takeId)
            val existing = dao.getSession(sessionId) ?: return@withTransaction
            val takes = dao.getTakes(sessionId)
            dao.upsertSession(
                existing.copy(
                    text = joinTakeTexts(takes),
                    durationMs = takes.sumOf { it.durationMs },
                    audioPath = takes.firstOrNull { !it.audioPath.isNullOrBlank() }?.audioPath,
                ),
            )
        }
    }

    suspend fun clearTakeAudio(sessionId: String, takeId: String) {
        database.withTransaction {
            val take = dao.getTakes(sessionId).firstOrNull { it.id == takeId } ?: return@withTransaction
            dao.upsertTake(take.copy(audioPath = null))
            val existing = dao.getSession(sessionId) ?: return@withTransaction
            val takes = dao.getTakes(sessionId)
            dao.upsertSession(
                existing.copy(
                    audioPath = takes.firstOrNull { !it.audioPath.isNullOrBlank() }?.audioPath,
                ),
            )
        }
    }

    private fun joinTakeTexts(takes: List<TakeEntity>): String =
        takes.map { it.text.trim() }.filter { it.isNotEmpty() }.joinToString("\n\n")

    suspend fun rename(id: String, title: String) = dao.rename(id, title)

    suspend fun trash(id: String, at: Long = System.currentTimeMillis()) = dao.softDelete(id, at)

    suspend fun trashAll(at: Long = System.currentTimeMillis()) = dao.softDeleteAll(at)

    suspend fun restore(id: String) = dao.restore(id)

    suspend fun clearAudio(id: String) {
        val paths = buildList {
            dao.getSession(id)?.audioPath?.let(::add)
            addAll(dao.takeAudioPaths(id).filterNotNull())
        }
        dao.clearTakeAudio(id)
        dao.clearAudio(id)
        paths.forEach { path -> runCatching { File(path).delete() } }
    }

    suspend fun updateText(id: String, text: String) = database.withTransaction {
        val takes = dao.getTakes(id)
        if (takes.size == 1) {
            dao.updateTakeText(takes.first().id, text, takes.first().audioPath)
        }
        dao.updateText(id, text)
    }

    suspend fun purge(id: String) {
        val session = dao.getSession(id)
        val takes = dao.getTakes(id)
        dao.hardDelete(id)
        session?.audioPath?.let { path -> runCatching { File(path).delete() } }
        takes.mapNotNull { it.audioPath }.forEach { path -> runCatching { File(path).delete() } }
    }

    suspend fun purgeExpired(now: Long, ttlMs: Long): List<String> = database.withTransaction {
        val cutoff = now - ttlMs
        val expired = dao.expiredSessions(cutoff)
        val takePaths = expired.flatMap { dao.takeAudioPaths(it.id).filterNotNull() }
        dao.purgeExpired(cutoff)
        expired.mapNotNull { it.audioPath } + takePaths
    }

    suspend fun transcriptCount(sessionId: String): Int = dao.transcriptCount(sessionId)

    companion object {
        const val TRASH_TTL_MS: Long = 14L * 24 * 60 * 60 * 1000
    }
}
