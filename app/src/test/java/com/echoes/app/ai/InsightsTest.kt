package com.echoes.app.core.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InsightsTest {
    @Test
    fun bulletsAndTasksAreSeparated() {
        val (points, tasks) = parseHighlights(
            """
            - Обсудили запуск
            - Выбрали дизайн
            Задачи:
            1. Подготовить смету
            2. Позвонить клиенту
            """.trimIndent(),
        )
        assertEquals(listOf("Обсудили запуск", "Выбрали дизайн"), points)
        assertEquals(listOf("Подготовить смету", "Позвонить клиенту"), tasks)
    }

    @Test
    fun plainTextBecomesSinglePoint() {
        val (points, tasks) = parseHighlights("Просто одна мысль")
        assertEquals(listOf("Просто одна мысль"), points)
        assertTrue(tasks.isEmpty())
    }

    @Test
    fun markdownHeadingIsNotAPoint() {
        val (points, tasks) = parseHighlights(
            """
            **Главное:**
            - Первый пункт
            - Второй пункт
            """.trimIndent(),
        )
        assertEquals(listOf("Первый пункт", "Второй пункт"), points)
        assertTrue(tasks.isEmpty())
    }

    @Test
    fun normalizeBuildsNoInsight() {
        assertEquals(
            null,
            buildInsight(AiAction.NORMALIZE, "s1", "текст", "hash"),
        )
    }

    @Test
    fun customTemplateReplacesPlaceholder() {
        val prompt = buildAiPrompt(
            action = AiAction.SUMMARY,
            transcript = "Текст записи",
            summaryPrompt = "Сожми: {transcript}",
        )
        assertEquals("Сожми: Текст записи", prompt)
    }
}
