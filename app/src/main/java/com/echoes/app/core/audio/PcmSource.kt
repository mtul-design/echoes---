package com.echoes.app.core.audio

interface PcmSource {
    fun start()

    fun read(buffer: ShortArray): Int

    fun stop()

    fun release()
}
