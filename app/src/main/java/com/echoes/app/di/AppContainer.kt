package com.echoes.app.di

import android.content.Context
import androidx.room.Room
import com.echoes.app.core.audio.RecordingController
import com.echoes.app.core.ai.AiClient
import com.echoes.app.core.ai.AiSettingsRepository
import com.echoes.app.core.ai.AiSettingsStore
import com.echoes.app.core.data.DataStoreSettingsRepository
import com.echoes.app.core.data.SessionRepository
import com.echoes.app.core.data.SettingsRepository
import com.echoes.app.core.data.db.EchoesDatabase
import com.echoes.app.core.data.settings.echoesSettingsDataStore
import com.echoes.app.core.transcription.vosk.VoskModelManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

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

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val aiSettingsRepository: AiSettingsRepository = AiSettingsStore(appContext)
    val aiClient: AiClient = AiClient(aiSettingsRepository)
    val recordingController: RecordingController = RecordingController(
        context = appContext,
        sessionRepository = sessionRepository,
        settingsRepository = settingsRepository,
        modelManager = VoskModelManager(appContext),
        scope = appScope,
    )
}
