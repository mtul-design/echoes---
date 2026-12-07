package com.echoes.app.core.ai

import org.junit.Assert.assertTrue
import org.junit.Test

class AiPromptTest {
    @Test
    fun summaryPrompt_containsInstructionAndTranscript() {
        val prompt = buildAiPrompt(AiAction.SUMMARY, "Привет мир")
        assertTrue(prompt.contains("саммари"))
        assertTrue(prompt.contains("Привет мир"))
    }

    @Test
    fun highlightsPrompt_containsTasksAndNoInventedFactsRule() {
        val prompt = buildAiPrompt(AiAction.HIGHLIGHTS, "Задача на завтра")
        assertTrue(prompt.contains("маркированный список"))
        assertTrue(prompt.contains("Не выдумывай"))
        assertTrue(prompt.contains("Задача на завтра"))
    }
}
