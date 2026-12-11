package com.echoes.app.core.ai

import com.echoes.app.core.model.Insight
import com.echoes.app.core.model.InsightContent
import com.echoes.app.core.model.InsightKind

fun buildInsight(
    action: AiAction,
    sessionId: String,
    text: String,
    sourceHash: String,
    now: Long = System.currentTimeMillis(),
): Insight? = when (action) {
    AiAction.SUMMARY -> Insight(
        id = "$sessionId-summary",
        sessionId = sessionId,
        kind = InsightKind.SUMMARY,
        content = InsightContent.Summary(text.trim()),
        sourceHash = sourceHash,
        createdAt = now,
    )

    AiAction.HIGHLIGHTS -> {
        val (points, tasks) = parseHighlights(text)
        Insight(
            id = "$sessionId-highlights",
            sessionId = sessionId,
            kind = InsightKind.HIGHLIGHTS,
            content = InsightContent.Highlights(points = points, tasks = tasks),
            sourceHash = sourceHash,
            createdAt = now,
        )
    }

    AiAction.NORMALIZE -> null
}

private val BULLET = Regex("^([-–—•·]|\\*|\\d{1,2}[.)])\\s+")
private val TASKS_HEADING = Regex("задач|договор", RegexOption.IGNORE_CASE)

fun parseHighlights(text: String): Pair<List<String>, List<String>> {
    val points = mutableListOf<String>()
    val tasks = mutableListOf<String>()
    var inTasks = false
    var sawBullet = false

    text.lineSequence().forEach { raw ->
        val line = raw.trim()
        if (line.isBlank()) return@forEach
        val bullet = BULLET.containsMatchIn(line)
        val body = line.replaceFirst(BULLET, "")
            .replace("**", "")
            .replace("*", "")
            .trim()
        val isHeading = line.length < 60 && body.endsWith(":") &&
            (TASKS_HEADING.containsMatchIn(body) || !bullet)
        if (isHeading) {
            inTasks = TASKS_HEADING.containsMatchIn(body)
            return@forEach
        }
        if (bullet) sawBullet = true
        val target = if (inTasks) tasks else points
        target += body.trimEnd(':', ';', ',', '.')
    }

    if (!sawBullet) {
        val single = text.trim()
        return if (single.isBlank()) emptyList<String>() to emptyList() else listOf(single) to emptyList()
    }
    return points.filter { it.isNotBlank() } to tasks.filter { it.isNotBlank() }
}
