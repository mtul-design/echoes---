package com.echoes.app.core.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlin.math.max

class AudioRecordPcmSource(
    private val sampleRate: Int = SAMPLE_RATE,
) : PcmSource {
    private var record: AudioRecord? = null

    @SuppressLint("MissingPermission")
    override fun start() {
        runCatching { record?.release() }
        record = null
        val minBuffer = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        val bufferSize = max(minBuffer, sampleRate / 2 * 2)
        val created = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            bufferSize,
        )
        check(created.state == AudioRecord.STATE_INITIALIZED) {
            "Микрофон не инициализировался"
        }
        created.startRecording()
        record = created
    }

    override fun read(buffer: ShortArray): Int = record?.read(buffer, 0, buffer.size)?.coerceAtLeast(0) ?: 0

    override fun stop() {
        runCatching { record?.stop() }
    }

    override fun release() {
        runCatching { record?.release() }
        record = null
    }

    companion object {
        const val SAMPLE_RATE = 48_000
    }
}
