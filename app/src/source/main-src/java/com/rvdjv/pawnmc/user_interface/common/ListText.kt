package com.rvdjv.pawnmc.user_interface.common

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle

/**
 * List-aware description text for the UI explanations.
 *
 * Explanations may carry a small hand-written list with a leading `-`, `*` or `o`
 * marker. [formatListText] turns such lines into nicely indented list items:
 *
 * - the marker (`-`, `*`, `o`) stays at the start of its line and is painted with the
 *   emphasis colour;
 * - a wrapped continuation line (a following line that does not start a new item and
 *   is not a blank line) is indented so it lines up with the first character of the
 *   list text, never with the marker, and never gets a new marker of its own.
 */
internal fun formatListText(
    text: String,
    bulletColor: androidx.compose.ui.graphics.Color,
    textColor: androidx.compose.ui.graphics.Color
): AnnotatedString {
    if (text.isBlank()) return AnnotatedString(text)
    val lines = text.replace("\r\n", "\n").split("\n")
    return buildAnnotatedString {
        // Width (in spaces) of the marker prefix, e.g. "o " -> 2, "- " -> 2. Used for the
        // hanging indent of a wrapped continuation line.
        var indentSpaces = 0
        lines.forEachIndexed { index, rawLine ->
            if (index > 0) append("\n")
            val line = rawLine.trimEnd()
            val marker = listMarkerOf(line)
            if (marker != null) {
                // Content offset is the line's leading indent plus the marker width;
                // continuation lines align to that offset (under the first character
                // after the marker), while the marker itself keeps its own colour.
                val leading = line.length - line.trimStart().length
                indentSpaces = leading + marker.length
                withStyle(SpanStyle(color = bulletColor, fontWeight = FontWeight.SemiBold)) {
                    append(line.substring(0, indentSpaces))
                }
                val body = line.substring(indentSpaces)
                withStyle(SpanStyle(color = textColor)) {
                    append(body)
                }
            } else if (line.isBlank()) {
                append("")
            } else {
                // Continuation of a list item is written indented in the source; align
                // it under the first character of the list text (hanging indent), not
                // under the marker, and never add another marker. A non-indented line
                // is ordinary text and keeps its own layout.
                val leading = line.length - line.trimStart().length
                val trimmed = line.trimStart()
                if (indentSpaces > 0 && leading > 0) {
                    append(" ".repeat(indentSpaces))
                    withStyle(SpanStyle(color = textColor)) { append(trimmed) }
                } else {
                    withStyle(SpanStyle(color = textColor)) { append(line) }
                }
            }
        }
    }
}

/**
 * Returns the list marker (including its trailing space) of [line], or `null` when the
 * line is not a list item. Accepts `- `, `* ` and `o ` (lowercase letter o followed by a
 * space), including any leading indentation.
 */
internal fun listMarkerOf(line: String): String? {
    val trimmed = line.trimStart()
    return when {
        trimmed.startsWith("- ") -> "- "
        trimmed.startsWith("* ") -> "* "
        trimmed.startsWith("o ") -> "o "
        else -> null
    }
}

/** Composable wrapper that renders [text] with [formatListText]. */
@Composable
internal fun ListFormattedText(
    text: String,
    style: TextStyle,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    val bulletColor = MaterialTheme.colorScheme.primary
    val formatted = remember(text, bulletColor, color) {
        formatListText(text, bulletColor, color)
    }
    Text(
        text = formatted,
        style = style,
        color = color,
        modifier = modifier
    )
}
