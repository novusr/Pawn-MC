package com.rvdjv.pawnmc.user_interface.editor.syntax

import com.rvdjv.pawnmc.apps_data.data_syntax.ServerConfig
import io.github.rosemoe.sora.lang.analysis.SimpleAnalyzeManager
import io.github.rosemoe.sora.lang.styling.MappedSpans
import io.github.rosemoe.sora.lang.styling.Styles
import io.github.rosemoe.sora.lang.styling.TextStyle
import io.github.rosemoe.sora.widget.schemes.EditorColorScheme

/**
 * Highlights an SA-MP `server.cfg`.
 *
 * The language is line oriented and has no blocks, no escapes worth tracking and no
 * multi-line constructs, so this analyzer never needs the Pawn lexer: each line is split
 * into comment, directive and value spans.
 */
internal class ServerConfigAnalyzer : SimpleAnalyzeManager<Any?>() {

    override fun analyze(text: StringBuilder, delegate: SimpleAnalyzeManager<Any?>.Delegate<Any?>): Styles {
        val styles = Styles()
        // Syntax highlighting switched off (`Documents/PawnMC/_noSyntaxH`):
        // keep the plain default text colour for every line.
        if (SyntaxHighlightState.isCachedDisabled()) {
            styles.finishBuilding()
            return styles
        }
        val builder = MappedSpans.Builder()

        var lineStart = 0
        var line = 0
        while (lineStart <= text.length) {
            if (delegate.isCancelled()) break
            val lineEnd = text.indexOfAny(NEWLINES, lineStart).let {
                if (it < 0) text.length else it
            }
            analyzeLine(text, lineStart, lineEnd, line, builder)
            if (lineEnd >= text.length) break
            // Skip a CRLF pair as one line break.
            lineStart = if (text[lineEnd] == '\r' && lineEnd + 1 < text.length && text[lineEnd + 1] == '\n') {
                lineEnd + 2
            } else {
                lineEnd + 1
            }
            line++
        }

        builder.addNormalIfNull()
        styles.spans = builder.build()
        styles.finishBuilding()
        return styles
    }

    private fun analyzeLine(
        text: CharSequence,
        start: Int,
        end: Int,
        line: Int,
        builder: MappedSpans.Builder
    ) {
        var index = start
        // Leading whitespace is not part of any token.
        while (index < end && (text[index] == ' ' || text[index] == '\t')) index++
        if (index >= end) return

        // A full-line comment (either Sa-MP comment syntax); `////` is the highlight
        // comment and reads in its own bright colour rather than the muted grey.
        if (text[index] == ';' || (text[index] == '/' && index + 1 < end && text[index + 1] == '/')) {
            val highlight = text[index] == '/' && index + 3 < end && text[index + 2] == '/' && text[index + 3] == '/'
            builder.addIfNeeded(line, index - start, (if (highlight) SpanKind.HighlightComment else SpanKind.Comment).style)
            return
        }

        // The key runs to the first separator; anything before it is the directive.
        val keyEnd = run {
            var cursor = index
            while (cursor < end && text[cursor] != ' ' && text[cursor] != '\t' && text[cursor] != '=') cursor++
            cursor
        }
        val key = text.subSequence(index, keyEnd).toString()
        if (ServerConfig.isDirective(key)) {
            builder.addIfNeeded(line, index - start, SpanKind.Keyword.style)
        }
        index = keyEnd

        // The value: skip separators, then split into quoted strings and bare words.
        while (index < end) {
            when {
                text[index] == ';' || (text[index] == '/' && index + 1 < end && text[index + 1] == '/') -> {
                    val highlight = text[index] == '/' && index + 3 < end && text[index + 2] == '/' && text[index + 3] == '/'
                    builder.addIfNeeded(line, index - start, (if (highlight) SpanKind.HighlightComment else SpanKind.Comment).style)
                    return
                }
                text[index] == '"' -> {
                    val column = index - start
                    index++
                    while (index < end && text[index] != '"') index++
                    if (index < end) index++
                    builder.addIfNeeded(line, column, SpanKind.String.style)
                }
                // `=` is painted as structure, the same dense orange as brackets.
                text[index] == '=' -> {
                    builder.addIfNeeded(line, index - start, SpanKind.Punctuation.style)
                    index++
                }
                text[index] == ' ' || text[index] == '\t' -> index++
                text[index].isDigit() -> {
                    val column = index - start
                    while (index < end && (text[index].isDigit() || text[index] == '.' || text[index] == '-')) index++
                    builder.addIfNeeded(line, column, SpanKind.Constant.style)
                }
                text[index] == ';' -> {
                    builder.addIfNeeded(line, index - start, SpanKind.Punctuation.style)
                    index++
                }
                else -> {
                    val column = index - start
                    while (index < end && text[index] != ' ' && text[index] != '\t') {
                        // Values such as `192.168.1.1:7777` keep the whole token.
                        if (text[index] == ';') break
                        if (text[index] == '/' && index + 1 < end && text[index + 1] == '/') break
                        index++
                    }
                    builder.addIfNeeded(line, column, SpanKind.Value.style)
                }
            }
        }
    }

    /**
     * Token kinds, all from the warm palette the Pawn analyzer uses, so a `server.cfg`
     * does not switch back to the blue/violet colours the editor left behind. Only the
     * slots the bundled sora version defines are used - there is no `STRING`, `NUMBER`
     * or `BRACKET` slot here.
     */
    private enum class SpanKind(val style: Long) {
        Keyword(TextStyle.makeStyle(EditorColorScheme.KEYWORD)),
        Value(TextStyle.makeStyle(EditorColorScheme.IDENTIFIER_NAME)),
        String(TextStyle.makeStyle(EditorColorScheme.LITERAL)),
        Constant(TextStyle.makeStyle(EditorColorScheme.LITERAL)),
        Comment(TextStyle.makeStyle(EditorColorScheme.COMMENT)),
        // `////` highlight comment: the same bright custom slot the Pawn analyzer uses.
        HighlightComment(TextStyle.makeStyle(HIGHLIGHT_COMMENT_ID)),
        Punctuation(TextStyle.makeStyle(EditorColorScheme.OPERATOR));
    }

    private companion object {
        val NEWLINES = charArrayOf('\n', '\r')
    }
}
