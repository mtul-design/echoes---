package com.echoes.app.feature.detail

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.echoes.app.R
import com.echoes.app.ui.formatDate
import com.echoes.app.ui.formatDuration
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

enum class ExportFormat(
    val extension: String,
    val mimeType: String,
) {
    TXT("txt", "text/plain"),
    MARKDOWN("md", "text/markdown"),
    DOCX(
        "docx",
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    ),
}

object SessionExporter {
    fun export(
        context: Context,
        title: String,
        text: String,
        createdAt: Long,
        durationMs: Long,
        format: ExportFormat,
    ): File {
        val directory = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = title.replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .trim()
            .take(40)
            .ifBlank { "echoes" }
        val file = File(directory, "${safeName}_${System.currentTimeMillis()}.${format.extension}")
        file.writeBytes(
            if (format == ExportFormat.DOCX) {
                docxContent(title, text, createdAt, durationMs)
            } else {
                textContent(title, text, createdAt, durationMs, format).toByteArray(Charsets.UTF_8)
            },
        )
        return file
    }

    fun share(context: Context, file: File, format: ExportFormat, title: String) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = format.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            clipData = ClipData.newRawUri(title, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(
            Intent.createChooser(intent, context.getString(R.string.share)),
        )
    }

    internal fun textContent(
        title: String,
        text: String,
        createdAt: Long,
        durationMs: Long,
        format: ExportFormat,
    ): String {
        val meta = "${formatDate(createdAt)} · ${formatDuration(durationMs)}"
        return if (format == ExportFormat.MARKDOWN) {
            buildString {
                appendLine("# $title")
                appendLine()
                appendLine("_${meta}_")
                appendLine()
                appendLine(text)
            }
        } else {
            buildString {
                appendLine(title)
                appendLine(meta)
                appendLine()
                appendLine(text)
            }
        }
    }

    internal fun docxContent(
        title: String,
        text: String,
        createdAt: Long,
        durationMs: Long,
    ): ByteArray {
        val meta = "${formatDate(createdAt)} · ${formatDuration(durationMs)}"
        val body = buildString {
            append("<w:p><w:r><w:rPr><w:b/><w:sz w:val=\"32\"/></w:rPr>")
            append("<w:t xml:space=\"preserve\">${title.xml()}</w:t></w:r></w:p>")
            append("<w:p><w:r><w:rPr><w:color w:val=\"777777\"/><w:sz w:val=\"18\"/></w:rPr>")
            append("<w:t xml:space=\"preserve\">${meta.xml()}</w:t></w:r></w:p>")
            text.split('\n').forEach { line ->
                append("<w:p><w:r><w:t xml:space=\"preserve\">${line.xml()}</w:t></w:r></w:p>")
            }
        }
        val document = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>$body</w:body></w:document>"""
        val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
<Default Extension="xml" ContentType="application/xml"/>
<Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
</Types>"""
        val relationships = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""

        return ByteArrayOutputStream().use { bytes ->
            ZipOutputStream(bytes).use { zip ->
                zip.putNextEntry(ZipEntry("[Content_Types].xml"))
                zip.write(contentTypes.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("_rels/.rels"))
                zip.write(relationships.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("word/document.xml"))
                zip.write(document.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            bytes.toByteArray()
        }
    }

    private fun String.xml(): String = replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
}
