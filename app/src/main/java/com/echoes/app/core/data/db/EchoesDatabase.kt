package com.echoes.app.core.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        SessionEntity::class,
        TranscriptEntity::class,
        SegmentEntity::class,
        InsightEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class EchoesDatabase : RoomDatabase() {
    abstract fun sessionDao(): SessionDao
}
