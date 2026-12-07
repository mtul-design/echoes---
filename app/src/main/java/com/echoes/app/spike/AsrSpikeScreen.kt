package com.echoes.app.spike

import android.Manifest
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.echoes.app.core.transcription.TranscriptionEvent
import com.echoes.app.core.transcription.vosk.VoskModelManager
import com.echoes.app.core.transcription.vosk.VoskStreamingTranscriber
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.vosk.Model
import java.io.File

private enum class SpikeStatus {
    NO_MODEL,
    DOWNLOADING,
    LOADING,
    READY,
    RECORDING,
    ERROR,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AsrSpikeScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val manager = remember { VoskModelManager(context) }

    var status by remember {
        mutableStateOf(if (manager.isReady()) SpikeStatus.LOADING else SpikeStatus.NO_MODEL)
    }
    var progress by remember { mutableStateOf(0f) }
    var error by remember { mutableStateOf<String?>(null) }
    var model by remember { mutableStateOf<Model?>(null) }
    var transcriber by remember { mutableStateOf<VoskStreamingTranscriber?>(null) }
    var audioRecord by remember { mutableStateOf<AudioRecord?>(null) }
    var audioJob by remember { mutableStateOf<Job?>(null) }
    var collectJob by remember { mutableStateOf<Job?>(null) }
    var partial by remember { mutableStateOf("") }
    var finalText by remember { mutableStateOf("") }

    fun releaseAudio() {
        audioJob?.cancel()
        audioJob = null
        audioRecord?.let { record ->
            runCatching { record.stop() }
            record.release()
        }
        audioRecord = null
    }

    fun stopRecording() {
        releaseAudio()
        scope.launch {
            transcriber?.finish()
            delay(200)
            transcriber?.close()
            transcriber = null
            collectJob?.cancel()
            collectJob = null
            partial = ""
            if (status == SpikeStatus.RECORDING) status = SpikeStatus.READY
        }
    }

    fun startRecording() {
        val loadedModel = model ?: return
        error = null
        finalText = ""
        partial = ""
        val engine = VoskStreamingTranscriber(loadedModel)
        transcriber = engine
        scope.launch {
            try {
                engine.start("ru")
                collectJob = scope.launch {
                    engine.events.collect { event ->
                        when (event) {
                            is TranscriptionEvent.Partial -> partial = event.text
                            is TranscriptionEvent.Final -> {
                                finalText = listOf(finalText, event.text)
                                    .filter { it.isNotBlank() }
                                    .joinToString(" ")
                                partial = ""
                            }
                        }
                    }
                }
                val minBuffer = AudioRecord.getMinBufferSize(
                    16_000,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                )
                val record = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    16_000,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    maxOf(minBuffer, 6400),
                )
                if (record.state != AudioRecord.STATE_INITIALIZED) {
                    record.release()
                    error = "Микрофон не инициализировался"
                    status = SpikeStatus.READY
                    return@launch
                }
                audioRecord = record
                record.startRecording()
                status = SpikeStatus.RECORDING
                audioJob = scope.launch(Dispatchers.IO) {
                    val buffer = ShortArray(3200)
                    while (isActive) {
                        val count = record.read(buffer, 0, buffer.size)
                        if (count > 0) engine.accept(buffer.copyOf(count))
                    }
                }
            } catch (t: Throwable) {
                error = t.message ?: "Не удалось запустить распознавание"
                status = SpikeStatus.ERROR
                releaseAudio()
            }
        }
    }

    fun loadModel(directory: File) {
        scope.launch {
            status = SpikeStatus.LOADING
            try {
                model = withContext(Dispatchers.IO) { Model(directory.absolutePath) }
                status = SpikeStatus.READY
            } catch (t: Throwable) {
                error = t.message ?: "Не удалось загрузить модель"
                status = SpikeStatus.ERROR
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startRecording() else error = "Нужен доступ к микрофону"
    }

    fun requestStart() {
        if (model == null) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            startRecording()
        } else {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(Unit) {
        if (manager.isReady() && model == null) loadModel(manager.modelDir)
    }

    DisposableEffect(Unit) {
        onDispose {
            audioJob?.cancel()
            runCatching { audioRecord?.stop() }
            audioRecord?.release()
            transcriber?.close()
            model?.close()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("ASR spike") },
                navigationIcon = {
                    TextButton(
                        onClick = {
                            if (status == SpikeStatus.RECORDING) stopRecording()
                            onBack()
                        },
                    ) { Text("Назад") }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .padding(20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Vosk small-ru · офлайн · 16 кГц", style = MaterialTheme.typography.titleMedium)
            Text(
                "Модель уже в приложении (~45 МБ) и распаковывается при первом запуске. Сеть не нужна.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            when (status) {
                SpikeStatus.NO_MODEL -> {
                    Button(
                        onClick = {
                            scope.launch {
                                error = null
                                status = SpikeStatus.DOWNLOADING
                                try {
                                    val directory = manager.ensureModel { progress = it }
                                    loadModel(directory)
                                } catch (t: Throwable) {
                                    error = t.message ?: "Не удалось подготовить модель"
                                    status = SpikeStatus.ERROR
                                }
                            }
                        },
                    ) { Text("Подготовить модель") }
                }

                SpikeStatus.DOWNLOADING -> {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text("Распаковываем модель: ${(progress * 100).toInt()}%")
                }

                SpikeStatus.LOADING -> {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text("Загружаем модель в память…")
                }

                SpikeStatus.READY -> {
                    Button(onClick = ::requestStart) { Text("Начать запись") }
                }

                SpikeStatus.RECORDING -> {
                    Button(onClick = ::stopRecording) { Text("Остановить") }
                }

                SpikeStatus.ERROR -> {
                    Button(
                        onClick = {
                            error = null
                            if (manager.isReady()) loadModel(manager.modelDir) else status = SpikeStatus.NO_MODEL
                        },
                    ) { Text("Повторить") }
                }
            }

            error?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }

            if (finalText.isNotBlank()) {
                Text("Распознано", style = MaterialTheme.typography.labelLarge)
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Text(
                        finalText,
                        modifier = Modifier.padding(14.dp),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
            if (partial.isNotBlank()) {
                Text(
                    partial,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            if (finalText.isBlank() && partial.isBlank() && status == SpikeStatus.RECORDING) {
                Text("Говорите…", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
