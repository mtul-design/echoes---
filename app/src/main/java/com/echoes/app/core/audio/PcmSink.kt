package com.echoes.app.core.audio

interface PcmSink {
    fun write(samples: ShortArray, count: Int)

    fun close()
}
