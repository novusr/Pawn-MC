package com.rvdjv.pawnmc.apps_data.data_logging

/**
 * Formats the main interface's console startup log as an `o`-prefixed tree.
 *
 * Every line starts with a lowercase `o` marker; nested lines (fields of
 * `Device Info:`, sub-entries of the startup report) are indented deeper so
 * the reader can tell which lines belong to which parent list item.
 */
internal object ConsoleLogFormatter {

    /** Leading spaces per indentation level in the raw source lines. */
    private const val SPACES_PER_LEVEL = 4

    /** Maximum depth the formatter indents to. */
    private const val MAX_DEPTH = 3

    /** Depth of [line] derived from its leading whitespace. */
    fun depthOf(line: String): Int {
        var count = 0
        for (character in line) {
            if (character == ' ') count++ else break
        }
        // Any positive indent starts at depth 1 (2-space report lines and 4-space
        // device children both belong to their parent list item).
        if (count == 0) return 0
        return ((count + SPACES_PER_LEVEL - 1) / SPACES_PER_LEVEL).coerceIn(0, MAX_DEPTH)
    }

    /** A line formatted with its `o` marker and indentation. */
    fun formatLine(line: String): String {
        if (line.isBlank()) return ""
        val depth = depthOf(line)
        return " ".repeat(1 + depth * 2) + "o " + line.trimStart()
    }

    /** Formats every line in [lines] into one newline-terminated block. */
    fun format(lines: List<String>): List<String> = lines.map { formatLine(it) }
}
