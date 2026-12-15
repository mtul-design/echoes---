package com.echoes.app.core.transcription

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TempFilesTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun tempNames_areRecognized() {
        assertTrue(isSttTempFile("abc_final16k.wav"))
        assertTrue(isSttTempFile("abc_final16k_part12.wav"))
        assertTrue(isSttTempFile("abc_retrans16k.wav"))
        assertFalse(isSttTempFile("abc.wav"))
    }

    @Test
    fun cleanup_removesOnlyTempFiles() {
        val dir = temp.newFolder("recordings")
        val keep = temp.newFile("recordings/session.wav")
        val stale1 = temp.newFile("recordings/session_final16k_part1.wav")
        val stale2 = temp.newFile("recordings/session_retrans16k.wav")

        cleanupSttTempFiles(dir)

        assertTrue(keep.exists())
        assertFalse(stale1.exists())
        assertFalse(stale2.exists())
    }
}
