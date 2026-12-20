package com.echoes.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val DOT_GLYPHS: Map<Char, List<String>> = mapOf(
    '0' to listOf("01110", "10001", "10001", "10001", "10001", "10001", "01110"),
    '1' to listOf("00100", "01100", "00100", "00100", "00100", "00100", "01110"),
    '2' to listOf("01110", "10001", "00001", "00110", "01000", "10000", "11111"),
    '3' to listOf("11110", "00001", "00001", "01110", "00001", "00001", "11110"),
    '4' to listOf("00010", "00110", "01010", "10010", "11111", "00010", "00010"),
    '5' to listOf("11111", "10000", "11110", "00001", "00001", "10001", "01110"),
    '6' to listOf("00110", "01000", "10000", "11110", "10001", "10001", "01110"),
    '7' to listOf("11111", "00001", "00010", "00100", "01000", "01000", "01000"),
    '8' to listOf("01110", "10001", "10001", "01110", "10001", "10001", "01110"),
    '9' to listOf("01110", "10001", "10001", "01111", "00001", "00010", "01100"),
    ':' to listOf("0", "1", "0", "0", "1", "0", "0"),
    '.' to listOf("0", "0", "0", "0", "0", "0", "1"),
)

private const val DOT_HEIGHT_UNITS = 70f
private const val CELL = 10f
private const val DOT_RADIUS = 3.8f

private fun dotUnits(text: String): Float {
    var x = 0f
    for (ch in text) {
        if (ch == ' ') {
            x += 3 * CELL
            continue
        }
        val glyph = DOT_GLYPHS[ch]
        if (glyph == null) {
            x += 6 * CELL
            continue
        }
        x += glyph[0].length * CELL + if (ch == '.') 2f else CELL
    }
    return maxOf(x - CELL, 10f)
}

/** Renders digits/colon/dot as a dot-matrix display (Aura timer and durations). */
@Composable
fun DotMatrixText(
    text: String,
    height: Dp,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val value = text.trim()
    if (value.isEmpty()) return
    val units = dotUnits(value)
    val width = height * (units / DOT_HEIGHT_UNITS)
    Canvas(
        modifier = modifier
            .size(width = width, height = height)
            .semantics { contentDescription = value },
    ) {
        val scale = minOf(size.width / units, size.height / DOT_HEIGHT_UNITS)
        val left = (size.width - units * scale) / 2f
        val top = (size.height - DOT_HEIGHT_UNITS * scale) / 2f
        val radius = DOT_RADIUS * scale
        var x = 0f
        for (ch in value) {
            if (ch == ' ') {
                x += 3 * CELL
                continue
            }
            val glyph = DOT_GLYPHS[ch]
            if (glyph == null) {
                x += 6 * CELL
                continue
            }
            glyph.forEachIndexed { ry, row ->
                row.forEachIndexed { cx, bit ->
                    if (bit == '1') {
                        drawCircle(
                            color = color,
                            radius = radius,
                            center = Offset(
                                x = left + (x + cx * CELL + CELL / 2f) * scale,
                                y = top + (ry * CELL + CELL / 2f) * scale,
                            ),
                        )
                    }
                }
            }
            x += glyph[0].length * CELL + if (ch == '.') 2f else CELL
        }
    }
}
