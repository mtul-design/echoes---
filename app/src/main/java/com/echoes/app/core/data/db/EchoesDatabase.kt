package com.echoes.app.core.data.db

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        SessionEntity::class,
        TranscriptEntity::class,
        SegmentEntity::class,
        InsightEntity::class,
        TakeEntity::class,
    ],
    version = 2,
    exportSchema = true,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
    ],
)
abstract class EchoesDatabase : RoomDatabase() {
    abstract fun sessionDao(): SessionDao
}
