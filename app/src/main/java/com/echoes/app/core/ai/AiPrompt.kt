package com.echoes.app.core.ai

enum class AiAction {
    SUMMARY,
    HIGHLIGHTS,
}

fun buildAiPrompt(action: AiAction, transcript: String): String = when (action) {
    AiAction.SUMMARY ->
        "Сделай краткое саммари этой транскрибации. Сохрани основной смысл и факты, " +
            "не добавляй ничего от себя. Верни 3–5 связных предложений.\n\n" +
            "Транскрибация:\n$transcript"
    AiAction.HIGHLIGHTS ->
        "Выдели главное из этой транскрибации. Верни маркированный список: каждый пункт — " +
            "одна конкретная мысль, без повторов. Задачи и договорённости вынеси отдельным " +
            "блоком. Не выдумывай факты, которых нет в тексте.\n\n" +
            "Транскрибация:\n$transcript"
}
