package com.pocketsamp.server.database_handler

import java.io.Reader

/**
 * Incremental SQL script splitter for `import`.
 *
 * Streams the input one character at a time instead of loading the whole file
 * into memory or splitting on `;`. Semicolons inside quoted strings
 * (`'a;b'`, `"x;y"`, `` `id;1` ``), comments (`-- `, `#`, `/* */`) and custom
 * `DELIMITER` directives (used by stored procedures, functions and triggers)
 * are all respected. Each complete statement is handed to [onStatement].
 */
class SqlImporter(
    private val onStatement: (String) -> Unit
) {

    /**
     * Streams [input] to [onStatement] and returns the number of statements.
     *
     * Statements are trimmed and blank ones are skipped, so an empty or
     * comment-only script yields zero statements rather than an error.
     */
    fun import(input: Reader): Int = split(input) { sql -> onStatement(sql) }

    /** Splits [script] into a list of statements (convenience for tests). */
    fun statements(script: String): List<String> {
        val result = mutableListOf<String>()
        split(script.reader()) { result.add(it) }
        return result
    }

    private fun split(input: Reader, emit: (String) -> Unit): Int {
        val source = CharSource(input)
        val statement = StringBuilder()
        var delimiter = ";"
        var count = 0

        fun flush() {
            val sql = statement.toString().trim()
            statement.setLength(0)
            if (sql.isNotEmpty()) {
                count++
                emit(sql)
            }
        }

        var atLineStart = true
        while (true) {
            if (atLineStart && statement.isBlank()) {
                val line = source.readLineUntilNewline() ?: break
                val directive = DELIMITER_REGEX.matchEntire(line.trim())
                if (directive != null) {
                    val next = directive.groupValues[1]
                    if (next.isNotEmpty()) delimiter = next
                    continue
                }
                // Not a DELIMITER line: push the text back for the normal scanner.
                source.pushBack(line + "\n")
                atLineStart = false
            }

            val next = source.read()
            if (next < 0) break
            val character = next.toChar()

            when {
                character == '\n' -> {
                    statement.append(character)
                    atLineStart = true
                }
                character == '\r' -> Unit
                character == '\'' || character == '"' || character == '`' -> {
                    atLineStart = false
                    statement.append(character)
                    readQuoted(source, statement, character)
                }
                character == '#' -> {
                    source.skipLine()
                    atLineStart = true
                }
                character == '-' && source.isDashCommentStart() -> {
                    source.skipLine()
                    atLineStart = true
                }
                character == '/' && source.isBlockCommentStart() -> {
                    atLineStart = false
                    source.skipBlockComment()
                }
                else -> {
                    atLineStart = false
                    statement.append(character)
                    if (endsWithDelimiter(statement, delimiter) &&
                        !delimiterInsideWord(statement, delimiter) &&
                        !delimiterFollowedByWordChar(source, delimiter)
                    ) {
                        statement.setLength(statement.length - delimiter.length)
                        flush()
                        // After a statement the next line start is reset by a newline.
                        atLineStart = false
                    }
                }
            }
        }
        flush()
        return count
    }

    private fun readQuoted(source: CharSource, out: StringBuilder, quote: Char) {
        while (true) {
            val next = source.read()
            if (next < 0) return
            val character = next.toChar()
            out.append(character)
            if (character == '\\' && quote != '`') {
                // Escaped character is copied verbatim (including the backslash).
                val escaped = source.read()
                if (escaped < 0) return
                out.append(escaped.toChar())
                continue
            }
            if (character == quote) {
                // A doubled quote stays inside the literal.
                if (source.peek() == quote.code) {
                    out.append(source.read().toChar())
                    continue
                }
                return
            }
        }
    }

    private fun endsWithDelimiter(statement: StringBuilder, delimiter: String): Boolean {
        if (delimiter.isEmpty() || statement.length < delimiter.length) return false
        val start = statement.length - delimiter.length
        for (index in delimiter.indices) {
            if (statement[start + index] != delimiter[index]) return false
        }
        return true
    }

    /**
     * Guards against a delimiter matching the tail of a longer word (for a
     * custom word delimiter such as `GO` inside `GOTO`).
     */
    private fun delimiterInsideWord(statement: StringBuilder, delimiter: String): Boolean {
        if (delimiter.isEmpty() || !delimiter[0].isLetter()) return false
        val before = statement.length - delimiter.length - 1
        if (before < 0) return false
        val previous = statement[before]
        return previous.isLetterOrDigit() || previous == '_'
    }

    /**
     * Guards against a delimiter being the start of a longer word (a custom
     * word delimiter such as `GO` inside `GOTO`).
     */
    private fun delimiterFollowedByWordChar(source: CharSource, delimiter: String): Boolean {
        if (delimiter.isEmpty() || !delimiter[0].isLetter()) return false
        val next = source.peek()
        if (next < 0) return false
        val c = next.toChar()
        return c.isLetterOrDigit() || c == '_'
    }

    /** Character source with a small pushback stack for line lookahead. */
    private class CharSource(private val reader: Reader) {
        private val pushed = ArrayDeque<Int>()

        fun read(): Int = if (pushed.isNotEmpty()) pushed.removeFirst() else reader.read()

        fun peek(): Int {
            val value = read()
            if (value >= 0) pushed.addFirst(value)
            return value
        }

        fun pushBack(text: String) {
            for (index in text.length - 1 downTo 0) {
                pushed.addFirst(text[index].code)
            }
        }

        /** Reads until `\n` or EOF; returns null at EOF with nothing read. */
        fun readLineUntilNewline(): String? {
            val line = StringBuilder()
            var sawAny = false
            while (true) {
                val value = read()
                if (value < 0) return if (sawAny) line.toString() else null
                sawAny = true
                val character = value.toChar()
                if (character == '\n') return line.toString()
                if (character != '\r') line.append(character)
            }
        }

        fun skipLine() {
            while (true) {
                val value = read()
                if (value < 0 || value == '\n'.code) return
            }
        }

        /**
         * Called after a `-` was read: returns true (and consumes the second
         * `-` and the comment body) when it starts a `-- ` comment. Months
         * require whitespace after the two dashes so `1--2` stays arithmetic.
         */
        fun isDashCommentStart(): Boolean {
            if (peek() != '-'.code) return false
            read()
            val after = peek()
            val comment = after < 0 || after == ' '.code || after == '\t'.code ||
                after == '\n'.code || after == '\r'.code
            if (!comment) {
                // Not a comment: keep the second dash in the statement text by
                // pushing it back so the normal scanner appends it.
                pushBack("-")
            }
            return comment
        }

        /** Called after a `/` was read: true when `*` follows. */
        fun isBlockCommentStart(): Boolean {
            if (peek() != '*'.code) return false
            read()
            return true
        }

        fun skipBlockComment() {
            var previous = 0
            while (true) {
                val value = read()
                if (value < 0) return
                if (previous == '*'.code && value == '/'.code) return
                previous = value
            }
        }
    }

    companion object {
        private val DELIMITER_REGEX = Regex("^delimiter\\s+(\\S+)\\s*$", RegexOption.IGNORE_CASE)

        /** Splits [sql] into statements using the same rules as [import]. */
        fun split(sql: String, onStatement: (String) -> Unit): Int =
            SqlImporter(onStatement).import(sql.reader())
    }
}
