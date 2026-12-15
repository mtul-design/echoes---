package com.echoes.app.core.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface SessionDao {
    @Query(
        """
        SELECT s.*, EXISTS(SELECT 1 FROM ai_insights a WHERE a.sessionId = s.id) AS hasInsights
        FROM recording_sessions s
        WHERE s.deletedAt IS NULL
          AND (
            :query = ''
            OR s.title LIKE '%' || :query || '%'
            OR s.text LIKE '%' || :query || '%'
          )
        ORDER BY s.createdAt DESC
        """,
    )
    fun observeSessions(query: String): Flow<List<SessionRow>>

    @Query(
        """
        SELECT s.*, EXISTS(SELECT 1 FROM ai_insights a WHERE a.sessionId = s.id) AS hasInsights
        FROM recording_sessions s
        WHERE s.deletedAt IS NOT NULL
        ORDER BY s.deletedAt DESC
        """,
    )
    fun observeTrash(): Flow<List<SessionRow>>

    @Query("SELECT * FROM recording_sessions WHERE id = :id AND deletedAt IS NULL")
    fun observeSession(id: String): Flow<SessionEntity?>

    @Query("SELECT * FROM transcripts WHERE sessionId = :sessionId ORDER BY revision DESC LIMIT 1")
    fun observeTranscript(sessionId: String): Flow<TranscriptEntity?>

    @Query("SELECT * FROM segments WHERE transcriptId = :transcriptId ORDER BY startMs")
    fun observeSegments(transcriptId: String): Flow<List<SegmentEntity>>

    @Query("SELECT * FROM ai_insights WHERE sessionId = :sessionId ORDER BY createdAt")
    fun observeInsights(sessionId: String): Flow<List<InsightEntity>>

    @Query("SELECT * FROM session_takes WHERE sessionId = :sessionId ORDER BY takeIndex")
    fun observeTakes(sessionId: String): Flow<List<TakeEntity>>

    @Query("SELECT * FROM session_takes WHERE sessionId = :sessionId ORDER BY takeIndex")
    suspend fun getTakes(sessionId: String): List<TakeEntity>

    @Query("SELECT audioPath FROM session_takes WHERE sessionId = :sessionId")
    suspend fun takeAudioPaths(sessionId: String): List<String?>

    @Upsert
    suspend fun upsertTake(take: TakeEntity)

    @Query("DELETE FROM session_takes WHERE id = :id")
    suspend fun deleteTake(id: String)

    @Query("UPDATE session_takes SET text = :text, audioPath = :audioPath WHERE id = :id")
    suspend fun updateTakeText(id: String, text: String, audioPath: String?)

    @Query("SELECT * FROM recording_sessions WHERE id = :id")
    suspend fun getSession(id: String): SessionEntity?

    @Query("SELECT * FROM transcripts WHERE sessionId = :sessionId ORDER BY revision DESC LIMIT 1")
    suspend fun getLatestTranscript(sessionId: String): TranscriptEntity?

    @Query("SELECT * FROM segments WHERE transcriptId = :transcriptId ORDER BY startMs")
    suspend fun getSegments(transcriptId: String): List<SegmentEntity>

    @Query("SELECT COUNT(*) FROM transcripts WHERE sessionId = :sessionId")
    suspend fun transcriptCount(sessionId: String): Int

    @Upsert
    suspend fun upsertSession(session: SessionEntity)

    @Upsert
    suspend fun upsertTranscript(transcript: TranscriptEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSegments(segments: List<SegmentEntity>)

    @Query("DELETE FROM segments WHERE transcriptId = :transcriptId")
    suspend fun deleteSegments(transcriptId: String)

    @Upsert
    suspend fun upsertInsight(insight: InsightEntity)

    @Query("UPDATE recording_sessions SET title = :title WHERE id = :id")
    suspend fun rename(id: String, title: String)

    @Query("UPDATE recording_sessions SET deletedAt = :at WHERE id = :id")
    suspend fun softDelete(id: String, at: Long)

    @Query("UPDATE recording_sessions SET deletedAt = :at WHERE deletedAt IS NULL")
    suspend fun softDeleteAll(at: Long)

    @Query("UPDATE recording_sessions SET deletedAt = NULL WHERE id = :id")
    suspend fun restore(id: String)

    @Query("UPDATE recording_sessions SET text = :text WHERE id = :id")
    suspend fun updateText(id: String, text: String)

    @Query("UPDATE recording_sessions SET status = :status, engine = :engine WHERE id = :id")
    suspend fun updateStatusAndEngine(id: String, status: String, engine: String)

    @Query("UPDATE session_takes SET audioPath = NULL WHERE sessionId = :id")
    suspend fun clearTakeAudio(id: String)

    @Query("UPDATE recording_sessions SET audioPath = NULL WHERE id = :id")
    suspend fun clearAudio(id: String)

    @Query("SELECT * FROM recording_sessions WHERE deletedAt IS NOT NULL AND deletedAt < :before")
    suspend fun expiredSessions(before: Long): List<SessionEntity>

    @Query("DELETE FROM recording_sessions WHERE deletedAt IS NOT NULL AND deletedAt < :before")
    suspend fun purgeExpired(before: Long)

    @Query("DELETE FROM recording_sessions WHERE id = :id")
    suspend fun hardDelete(id: String)

    @Query("SELECT * FROM recording_sessions ORDER BY createdAt")
    suspend fun allSessions(): List<SessionEntity>
}
