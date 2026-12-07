package com.echoes.app.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class FormattersTest {
    @Test
    fun duration_formatsMinutesAndHours() {
        assertEquals("00:00", formatDuration(0))
        assertEquals("01:05", formatDuration(65_000))
        assertEquals("1:01:01", formatDuration(3_661_000))
    }

    @Test
    fun wordCount_ignoresExtraWhitespace() {
        assertEquals(0, wordCount("   "))
        assertEquals(2, wordCount("  привет   мир "))
    }

    @Test
    fun pluralWords_handlesRussianCases() {
        assertEquals("слово", pluralWords(1))
        assertEquals("слова", pluralWords(2))
        assertEquals("слов", pluralWords(5))
        assertEquals("слов", pluralWords(11))
        assertEquals("слово", pluralWords(21))
    }

    @Test
    fun autoTitle_stripsOpenersAndClampsWords() {
        assertEquals(
            "Встречу по проекту эхо сегодня",
            autoTitle("так, записываю встречу по проекту эхо сегодня"),
        )
        assertEquals("Запись", autoTitle("   "))
    }
}
