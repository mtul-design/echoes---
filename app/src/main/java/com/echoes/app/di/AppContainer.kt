package com.echoes.app.di

import android.content.Context
import androidx.room.Room
import com.echoes.app.core.audio.RecordingController
import com.echoes.app.core.ai.AiClient
import com.echoes.app.core.ai.AiSettingsRepository
import com.echoes.app.core.ai.AiSettingsStore
import com.echoes.app.core.ai.SttClient
import com.echoes.app.core.data.DataStoreSettingsRepository
import com.echoes.app.core.data.SessionRepository
import com.echoes.app.core.data.SettingsRepository
import com.echoes.app.core.data.db.EchoesDatabase
import com.echoes.app.core.data.settings.echoesSettingsDataStore
import com.echoes.app.core.transcription.SessionRetranscriber
import com.echoes.app.core.transcription.cleanupSttTempFiles
import com.echoes.app.core.transcription.local.SttModelManager
import com.echoes.app.core.update.UpdateChecker
import com.echoes.app.core.update.UpdateInstaller
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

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
    val speechSettingsRepository: AiSettingsRepository = AiSettingsStore(
        context = appContext,
        prefsName = "echoes_stt",
        keyAlias = "echoes_stt_key",
    )
    val sttClient: SttClient = SttClient(speechSettingsRepository)
    val sttModelManager: SttModelManager = SttModelManager(appContext, appScope)
    val sessionRetranscriber: SessionRetranscriber = SessionRetranscriber(
        sessionRepository = sessionRepository,
        settingsRepository = settingsRepository,
        speechRepository = speechSettingsRepository,
        sttClient = sttClient,
        modelManager = sttModelManager,
    )
    val updateChecker: UpdateChecker = UpdateChecker(appScope)
    val updateInstaller: UpdateInstaller = UpdateInstaller(appContext, appScope)
    val recordingController: RecordingController = RecordingController(
        context = appContext,
        sessionRepository = sessionRepository,
        settingsRepository = settingsRepository,
        speechRepository = speechSettingsRepository,
        sttClient = sttClient,
        modelManager = sttModelManager,
        scope = appScope,
    )

    init {
        appScope.launch(Dispatchers.IO) {
            runCatching { cleanupSttTempFiles(File(appContext.filesDir, "recordings")) }
        }
        appScope.launch {
            runCatching {
                sessionRepository.purgeExpired(
                    now = System.currentTimeMillis(),
                    ttlMs = SessionRepository.TRASH_TTL_MS,
                ).forEach { path -> runCatching { File(path).delete() } }
            }
        }
        updateChecker.check()
    }
}
