package com.echoes.app.feature.detail

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.zip.ZipInputStream

class SessionExporterTest {
    private val created = 1_700_000_000_000L
    private val duration = 76_000L

    @Test
    fun markdown_containsTitleMetaAndText() {
        val content = SessionExporter.textContent(
            title = "Встреча",
            text = "Обсудили <план> и бюджет.",
            createdAt = created,
            durationMs = duration,
            format = ExportFormat.MARKDOWN,
        )

        assertTrue(content.startsWith("# Встреча"))
        assertTrue(content.contains("01:16"))
        assertTrue(content.contains("Обсудили <план> и бюджет."))
    }

    @Test
    fun docx_isValidZipWithEscapedDocument() {
        val bytes = SessionExporter.docxContent(
            title = "A & B",
            text = "Строка <1>",
            createdAt = created,
            durationMs = duration,
        )
        val entries = mutableMapOf<String, String>()

        ZipInputStream(bytes.inputStream()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                entries[entry.name] = zip.readBytes().toString(Charsets.UTF_8)
                entry = zip.nextEntry
            }
        }

        assertEquals(3, entries.size)
        assertTrue(entries.containsKey("[Content_Types].xml"))
        assertTrue(entries.getValue("word/document.xml").contains("A &amp; B"))
        assertTrue(entries.getValue("word/document.xml").contains("Строка &lt;1&gt;"))
    }
}
