package com.echoes.app.core.data.db

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "recording_sessions",
    indices = [
        Index("createdAt"),
        Index("deletedAt"),
    ],
)
data class SessionEntity(
    @PrimaryKey val id: String,
    val title: String,
    val createdAt: Long,
    val durationMs: Long,
    val audioPath: String?,
    val status: String,
    val language: String,
    val engine: String,
    val revision: Int,
    val text: String,
    val deletedAt: Long?,
    val aiHash: String?,
)

@Entity(
    tableName = "transcripts",
    foreignKeys = [
        ForeignKey(
            entity = SessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("sessionId")],
)
data class TranscriptEntity(
    @PrimaryKey val id: String,
    val sessionId: String,
    val revision: Int,
    val engineId: String,
    val modelId: String,
    val language: String,
    val createdAt: Long,
    val status: String,
)

@Entity(
    tableName = "segments",
    foreignKeys = [
        ForeignKey(
            entity = TranscriptEntity::class,
            parentColumns = ["id"],
            childColumns = ["transcriptId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("transcriptId")],
)
data class SegmentEntity(
    @PrimaryKey val id: String,
    val transcriptId: String,
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val confidence: Float?,
)

@Entity(
    tableName = "ai_insights",
    foreignKeys = [
        ForeignKey(
            entity = SessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("sessionId")],
)
data class InsightEntity(
    @PrimaryKey val id: String,
    val sessionId: String,
    val kind: String,
    val contentJson: String,
    val sourceHash: String,
    val createdAt: Long,
)

data class SessionRow(
    @Embedded val session: SessionEntity,
    val hasInsights: Boolean,
)

@Entity(
    tableName = "session_takes",
    foreignKeys = [
        ForeignKey(
            entity = SessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("sessionId")],
)
data class TakeEntity(
    @PrimaryKey val id: String,
    val sessionId: String,
    val takeIndex: Int,
    val audioPath: String?,
    val durationMs: Long,
    val text: String,
    val createdAt: Long,
)
