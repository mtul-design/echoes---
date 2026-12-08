package com.echoes.app.audio

import com.echoes.app.core.audio.PcmDownsampler
import org.junit.Assert.assertArrayEquals
import org.junit.Test

class PcmDownsamplerTest {
    @Test
    fun averagesGroupsAcrossBuffers() {
        val downsampler = PcmDownsampler(3)

        assertArrayEquals(
            shortArrayOf(),
            downsampler.process(shortArrayOf(300, 300), 2),
        )
        assertArrayEquals(
            shortArrayOf(300, 600),
            downsampler.process(shortArrayOf(300, 600, 600, 600), 4),
        )
    }
}
