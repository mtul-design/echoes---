package com.echoes.app.di

import android.content.Context
import androidx.room.Room
import com.echoes.app.core.data.DataStoreSettingsRepository
import com.echoes.app.core.data.SessionRepository
import com.echoes.app.core.data.SettingsRepository
import com.echoes.app.core.data.db.EchoesDatabase
import com.echoes.app.core.data.settings.echoesSettingsDataStore

class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext

    private val database: EchoesDatabase = Room.databaseBuilder(
        appContext,
        EchoesDatabase::class.java,
        "echoes.db",
    ).build()

    val sessionRepository: SessionRepository = SessionRepository(database, database.sessionDao())
    val settingsRepository: SettingsRepository = DataStoreSettingsRepository(
        appContext.echoesSettingsDataStore,
    )
}
