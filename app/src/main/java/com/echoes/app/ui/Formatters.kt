package com.echoes.app.ui

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val RU: Locale = Locale.forLanguageTag("ru")

fun formatDuration(durationMs: Long): String {
    val totalSeconds = (durationMs / 1000).coerceAtLeast(0)
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%02d:%02d".format(minutes, seconds)
    }
}

fun formatDate(
    epochMs: Long,
    full: Boolean = false,
    nowMs: Long = System.currentTimeMillis(),
    zone: ZoneId = ZoneId.systemDefault(),
): String {
    val dateTime = Instant.ofEpochMilli(epochMs).atZone(zone)
    val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
    val date = dateTime.toLocalDate()
    val time = dateTime.format(DateTimeFormatter.ofPattern("HH:mm", RU))
    return when {
        date == today -> "Сегодня, $time"
        date == today.minusDays(1) -> "Вчера, $time"
        else -> {
            val pattern = if (full || date.year != today.year) "d MMMM yyyy, HH:mm" else "d MMMM, HH:mm"
            dateTime.format(DateTimeFormatter.ofPattern(pattern, RU))
        }
    }
}

fun formatTime(epochMs: Long, zone: ZoneId = ZoneId.systemDefault()): String =
    Instant.ofEpochMilli(epochMs).atZone(zone).format(DateTimeFormatter.ofPattern("HH:mm", RU))

fun formatShortDay(
    epochMs: Long,
    nowMs: Long = System.currentTimeMillis(),
    zone: ZoneId = ZoneId.systemDefault(),
): String {
    val dateTime = Instant.ofEpochMilli(epochMs).atZone(zone)
    val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
    val date = dateTime.toLocalDate()
    return when {
        date == today -> "Сегодня"
        date == today.minusDays(1) -> "Вчера"
        else -> {
            val pattern = if (date.year != today.year) "d MMMM yyyy" else "d MMMM"
            dateTime.format(DateTimeFormatter.ofPattern(pattern, RU))
        }
    }
}

fun wordCount(text: String): Int =
    text.trim().split(Regex("\\s+")).count { it.isNotEmpty() }

fun pluralWords(count: Int): String = when {
    count % 10 == 1 && count % 100 != 11 -> "слово"
    count % 10 in 2..4 && count % 100 !in 12..14 -> "слова"
    else -> "слов"
}

fun pluralRecords(count: Int): String = when {
    count % 10 == 1 && count % 100 != 11 -> "запись"
    count % 10 in 2..4 && count % 100 !in 12..14 -> "записи"
    else -> "записей"
}

fun pluralDays(count: Int): String = when {
    count % 10 == 1 && count % 100 != 11 -> "день"
    count % 10 in 2..4 && count % 100 !in 12..14 -> "дня"
    else -> "дней"
}

fun autoTitle(text: String): String {
    var value = text.trim().replace(Regex("\\s+"), " ")
    if (value.isEmpty()) return "Запись"
    val opener = Regex(
        "^(так|итак|ну|вот|значит|короче|окей|ладно|поехали|записываю|записал|пишу|тест|проверка)[,.\\s!—–-]+",
        RegexOption.IGNORE_CASE,
    )
    var guard = 0
    while (opener.containsMatchIn(value) && guard++ < 4) {
        value = value.replaceFirst(opener, "")
    }
    val words = value.split(" ").filter { it.isNotBlank() }
    if (words.isEmpty()) return "Запись"
    val title = words.take(7)
        .joinToString(" ")
        .trimEnd(',', '.', ';', ':', '!', '?', '—', '–', '-')
    val capitalized = title.replaceFirstChar { character ->
        if (character.isLowerCase()) character.titlecase(RU) else character.toString()
    }
    return capitalized + if (words.size > 7) "…" else ""
}
