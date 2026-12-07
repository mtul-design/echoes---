package com.echoes.app.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.echoes.app.EchoesApplication
import com.echoes.app.MainActivity
import com.echoes.app.R
import com.echoes.app.core.audio.RecordingState
import com.echoes.app.ui.formatDuration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class RecordingService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var notificationJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var isForeground = false

    private val controller by lazy {
        (application as EchoesApplication).container.recordingController
    }

    override fun onCreate() {
        super.onCreate()
        createChannel()
        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "ECHOES:recording",
        ).apply { acquire(6 * 60 * 60 * 1_000L) }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSE -> controller.pause()
            ACTION_RESUME -> controller.resume()
            ACTION_STOP -> scope.launch { controller.stop() }
            else -> {
                ensureForeground(buildNotification())
                startNotificationUpdates()
            }
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        notificationJob?.cancel()
        scope.cancel()
        runCatching { wakeLock?.release() }
        wakeLock = null
        super.onDestroy()
    }

    private fun ensureForeground(notification: Notification) {
        if (isForeground) return
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            notification,
            android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
        )
        isForeground = true
    }

    private fun startNotificationUpdates() {
        notificationJob?.cancel()
        notificationJob = scope.launch {
            while (isActive) {
                val notification = buildNotification()
                if (!isForeground) ensureForeground(notification)
                if (
                    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                    ContextCompat.checkSelfPermission(
                        this@RecordingService,
                        Manifest.permission.POST_NOTIFICATIONS,
                    ) == PackageManager.PERMISSION_GRANTED
                ) {
                    runCatching {
                        NotificationManagerCompat.from(this@RecordingService)
                            .notify(NOTIFICATION_ID, notification)
                    }
                }
                delay(1_000)
            }
        }
    }

    private fun buildNotification(): Notification {
        val state = controller.state.value
        val title = when {
            controller.preparing.value -> "ECHOES · готовим модель"
            state == RecordingState.Paused -> "ECHOES · пауза"
            else -> "ECHOES · запись"
        }
        val elapsed = formatDuration(controller.elapsedMs.value)
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_mic)
            .setContentTitle(title)
            .setContentText(elapsed)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)

        if (state == RecordingState.Paused) {
            builder.addAction(
                0,
                "Продолжить",
                serviceIntent(ACTION_RESUME, 2),
            )
        } else {
            builder.addAction(
                0,
                "Пауза",
                serviceIntent(ACTION_PAUSE, 1),
            )
        }
        builder.addAction(0, "Завершить", serviceIntent(ACTION_STOP, 3))
        return builder.build()
    }

    private fun serviceIntent(action: String, requestCode: Int): PendingIntent =
        PendingIntent.getService(
            this,
            requestCode,
            Intent(this, RecordingService::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    private fun createChannel() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Запись",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Идёт запись ECHOES"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    companion object {
        private const val CHANNEL_ID = "echoes_recording"
        private const val NOTIFICATION_ID = 42
        private const val ACTION_PAUSE = "com.echoes.app.PAUSE"
        private const val ACTION_RESUME = "com.echoes.app.RESUME"
        private const val ACTION_STOP = "com.echoes.app.STOP"

        fun start(context: Context) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, RecordingService::class.java),
            )
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, RecordingService::class.java))
        }
    }
}
