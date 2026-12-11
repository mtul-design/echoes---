package com.echoes.app.core.ai

enum class AiAction {
    SUMMARY,
    HIGHLIGHTS,
    NORMALIZE,
}

object AiPrompts {
    const val TRANSCRIPT = "{transcript}"

    const val SUMMARY =
        "Сделай краткое саммари этой транскрибации. Сохрани основной смысл и факты, " +
            "не добавляй ничего от себя.\n\nТранскрибация:\n" + TRANSCRIPT

    const val HIGHLIGHTS =
        "Выдели главное из этой транскрибации. Верни маркированный список: каждый пункт — " +
            "одна конкретная мысль, без повторов. Задачи и договорённости вынеси отдельным " +
            "блоком. Не выдумывай факты, которых нет в тексте.\n\nТранскрибация:\n" + TRANSCRIPT

    const val NORMALIZE =
        "Исправь текст распознавания речи: убери повторы, слова-паразиты, обрывы и артефакты, " +
            "восстанови пунктуацию и регистр. Не меняй смысл, не добавляй факты, сохрани имена, " +
            "числа и даты. Верни только исправленный текст без пояснений.\n\nТекст:\n" + TRANSCRIPT

    fun forAction(action: AiAction, summary: String, highlights: String, normalize: String): String =
        when (action) {
            AiAction.SUMMARY -> summary.ifBlank { SUMMARY }
            AiAction.HIGHLIGHTS -> highlights.ifBlank { HIGHLIGHTS }
            AiAction.NORMALIZE -> normalize.ifBlank { NORMALIZE }
        }
}

fun buildAiPrompt(
    action: AiAction,
    transcript: String,
    summaryPrompt: String = "",
    highlightsPrompt: String = "",
    normalizePrompt: String = "",
): String {
    val template = AiPrompts.forAction(action, summaryPrompt, highlightsPrompt, normalizePrompt)
    return if (AiPrompts.TRANSCRIPT in template) {
        template.replace(AiPrompts.TRANSCRIPT, transcript)
    } else {
        "$template\n\n$transcript"
    }
}
