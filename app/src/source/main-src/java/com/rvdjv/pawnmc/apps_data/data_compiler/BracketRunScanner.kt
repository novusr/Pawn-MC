package com.rvdjv.pawnmc.apps_data.data_compiler

/**
 * Finds "one continuous colour run" areas in a Pawn source file.
 *
 * The editor lexer paints identifiers/numbers inside `()` or `[]` with the orange
 * symbol colour (`bracketDepth > 0`). When a `(` or `[` is never closed, every
 * following token keeps that orange colour until the end of the file — the visual
 * symptom of a forgotten closing bracket. This scanner mirrors the lexer's bracket
 * depth (ignoring strings and comments) and reports each unclosed opening bracket
 * as a [Run] spanning the opening line and the next [RUN_LINES] lines.
 *
 * Pure JVM code so it can be unit-tested without the editor.
 */
object BracketRunScanner {

    /** Lines covered by one run: the opening line plus the following lines. */
    const val RUN_LINES = 4

    /** One unclosed-bracket run, 1-based line numbers, inclusive. */
    data class Run(
        val openLine: Int,
        val endLine: Int,
        val bracket: Char
    )

    /** Scans [text] and returns every unclosed-bracket run in source order. */
    fun scan(text: String): List<Run> {
        val runs = mutableListOf<Run>()
        val stack = ArrayDeque<Pair<Int, Char>>()
        var line = 1
        var index = 0
        val length = text.length
        while (index < length) {
            val c = text[index]
            when {
                c == '\n' -> { line++; index++ }
                c == '/' && index + 1 < length && text[index + 1] == '/' -> {
                    while (index < length && text[index] != '\n') index++
                }
                c == '/' && index + 1 < length && text[index + 1] == '*' -> {
                    index += 2
                    while (index < length && !(text[index] == '*' && index + 1 < length && text[index + 1] == '/')) {
                        if (text[index] == '\n') line++
                        index++
                    }
                    index += 2
                }
                c == '"' || c == '\'' -> {
                    val quote = c
                    index++
                    var escaped = false
                    while (index < length) {
                        val ch = text[index]
                        if (ch == '\n') break
                        if (escaped) escaped = false
                        else if (ch == '\\') escaped = true
                        else if (ch == quote) { index++; break }
                        index++
                    }
                }
                c == '(' || c == '[' -> { stack.addLast(line to c); index++ }
                c == ')' || c == ']' -> {
                    val expected = if (c == ')') '(' else '['
                    if (stack.isNotEmpty() && stack.last().second == expected) stack.removeLast()
                    index++
                }
                else -> index++
            }
        }
        val totalLines = text.count { it == '\n' } + 1
        for ((openLine, bracket) in stack) {
            runs += Run(openLine, minOf(openLine + RUN_LINES - 1, totalLines), bracket)
        }
        return runs
    }
}
