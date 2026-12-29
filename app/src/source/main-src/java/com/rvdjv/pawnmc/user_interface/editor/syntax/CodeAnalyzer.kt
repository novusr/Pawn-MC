package com.rvdjv.pawnmc.user_interface.editor.syntax

import com.rvdjv.pawnmc.apps_data.data_compiler.Explainer
import com.rvdjv.pawnmc.apps_data.data_syntax.PawnRegistry
import com.rvdjv.pawnmc.user_interface.editor.xedapi.EditorSchemeHolder
import com.rvdjv.pawnmc.user_interface.editor.xedapi.SYMBOL_ID
import io.github.rosemoe.sora.lang.analysis.SimpleAnalyzeManager
import io.github.rosemoe.sora.lang.styling.CodeBlock
import io.github.rosemoe.sora.lang.styling.MappedSpans
import io.github.rosemoe.sora.lang.styling.Styles
import io.github.rosemoe.sora.lang.styling.TextStyle
import io.github.rosemoe.sora.widget.schemes.EditorColorScheme

/**
 * Custom color id for the four-slash highlight comment (`////`).
 *
 * Offset 256, the id pool the [EditorColorScheme] documentation recommends for custom
 * languages so it can never collide with a built-in slot. [com.rvdjv.pawnmc.user_interface.editor.xedapi.ExplainInjector]
 * injects `////` comments and this analyzer paints them through the same id, which the
 * editor scheme fills with a bright yellow.
 */
internal const val HIGHLIGHT_COMMENT_ID = 256

/**
 * Custom color id for a filled `%d` / `%ld` / `%s` value inside an injected explainer.
 *
 * The next free id of the same custom pool. [Explainer] wraps every value it fills in
 * `\u276E` / `\u276F`, and this analyzer paints what lies between them gold, so the
 * number or symbol the message is about is the first thing the eye finds in the hint.
 */
internal const val PLACEHOLDER_ID = 257

/** Analyzes source and publishes syntax styles. */
internal class CodeAnalyzer(
    private val onLocalFunctionsChanged: (List<LocalFunction>) -> Unit = {}
) : SimpleAnalyzeManager<Any?>() {

    /** Highlights tokens and collects local function declarations. */
    override fun analyze(text: StringBuilder, delegate: SimpleAnalyzeManager<Any?>.Delegate<Any?>): Styles {
        val styles = Styles()
        val blockStack = ArrayDeque<Pair<Int, Int>>()
        val localFunctions = CodeSymbols.functions(text) { delegate.isCancelled() }.orEmpty()
        if (!delegate.isCancelled()) onLocalFunctionsChanged(localFunctions)
        // Syntax highlighting switched off (`Documents/PawnMC/_noSyntaxH`): leave
        // every token with the editor's default text colour. Local-function
        // collection above still runs so completion is unaffected, and the
        // document/token structure is never changed - only the colouring is skipped.
        if (SyntaxHighlightState.isCachedDisabled()) {
            styles.finishBuilding()
            return styles
        }
        val builder = MappedSpans.Builder()
        val localFunctionNames = localFunctions.mapTo(hashSetOf()) { it.name }

        CodeLexer(text, delegate, localFunctionNames) { span ->
            when (span.kind) {
                SpanKind.BraceOpen -> {
                    blockStack += span.line to span.column
                    builder.addIfNeeded(span.line, span.column, span.style)
                }
                SpanKind.BraceClose -> {
                    blockStack.removeLastOrNull()?.let { (startLine, startColumn) ->
                        if (startLine != span.line) {
                            styles.addCodeBlock(
                                CodeBlock().apply {
                                    this.startLine = startLine
                                    this.startColumn = startColumn
                                    endLine = span.line
                                    endColumn = span.column
                                }
                            )
                        }
                    }
                    builder.addIfNeeded(span.line, span.column, span.style)
                }
                else -> builder.addIfNeeded(span.line, span.column, span.style)
            }
        }.run()

        builder.addNormalIfNull()
        styles.spans = builder.build()
        styles.finishBuilding()
        return styles
    }

    /**
     * Token types and their Sora styles.
     *
     * The sora version bundled here only ships the classic colour slots
     * (`KEYWORD`, `LITERAL`, `COMMENT`, `ANNOTATION`, `OPERATOR`, ...); `BRACKET`,
     * `STRING`, `NUMBER`, `COMMENT_KEYWORD` and `TextStyle.BOLD` do not exist. The extra
     * hues therefore come from distinct *slots*: brackets take `ANNOTATION`, which the
     * palette fills with the dense orange, while strings and numbers stay on `LITERAL`
     * and directives on `KEYWORD`.
     *
     * `HIGHLIGHT_COMMENT` is the shared custom color id [HIGHLIGHT_COMMENT_ID]: the
     * four-slash comment `////` - the marker the explainer injects and anyone may write
     * by hand - paints through it with its own bright hue instead of the muted grey.
     */
    private enum class SpanKind(val style: Long) {
        // GREEN family: language words (keywords, types, functions, access modifiers).
        Keyword(TextStyle.makeStyle(EditorColorScheme.KEYWORD)),
        Type(TextStyle.makeStyle(EditorColorScheme.IDENTIFIER_NAME)),
        Function(TextStyle.makeStyle(EditorColorScheme.FUNCTION_NAME)),
        LocalFunction(TextStyle.makeStyle(EditorColorScheme.FUNCTION_NAME)),
        Directive(TextStyle.makeStyle(EditorColorScheme.KEYWORD)),
        CommentKeyword(TextStyle.makeStyle(EditorColorScheme.KEYWORD)),
        // ORANGE family: symbols, numbers, strings, operators and brackets.
        Constant(TextStyle.makeStyle(SYMBOL_ID)),
        String(TextStyle.makeStyle(EditorColorScheme.LITERAL)),
        Number(TextStyle.makeStyle(EditorColorScheme.LITERAL)),
        Operator(TextStyle.makeStyle(EditorColorScheme.OPERATOR)),
        // `()` `{}` `[]`: the dense-orange slot, separate from the operators.
        Symbol(TextStyle.makeStyle(SYMBOL_ID)),
        HexColor(TextStyle.makeStyle(SYMBOL_ID)),
        BraceOpen(TextStyle.makeStyle(EditorColorScheme.ANNOTATION)),
        BraceClose(TextStyle.makeStyle(EditorColorScheme.ANNOTATION)),
        Bracket(TextStyle.makeStyle(EditorColorScheme.ANNOTATION)),
        // NEUTRAL: plain identifiers keep the canvas text colour.
        Identifier(TextStyle.makeStyle(EditorColorScheme.TEXT_NORMAL)),
        Comment(TextStyle.makeStyle(EditorColorScheme.COMMENT)),
        // `////` four-slash highlight comment: its own custom slot, painted bright.
        HighlightComment(TextStyle.makeStyle(HIGHLIGHT_COMMENT_ID)),
        // A filled `%d` / `%ld` / `%s` value of an injected explainer: gold.
        Placeholder(TextStyle.makeStyle(PLACEHOLDER_ID));
    }

    private data class Span(val line: Int, val column: Int, val kind: SpanKind, val style: Long = kind.style)

    /** Reads source text and emits styled tokens. */
    private class CodeLexer(
        private val text: CharSequence,
        private val delegate: SimpleAnalyzeManager<Any?>.Delegate<Any?>,
        private val localFunctions: Set<String>,
        private val emit: (Span) -> Unit,
    ) {
        private var index = 0
        private var line = 0
        private var column = 0
        private var nextIdentifierIsSymbol = false
        private var bracketDepth = 0
        private var afterEquals = false

        private val size get() = text.length
        private fun hasMore() = index < size && !delegate.isCancelled()
        private fun peekChar(offset: Int = 0): Char? {
            val pos = index + offset
            return if (pos in 0 until size) text[pos] else null
        }

        fun run() {
            while (hasMore()) {
                val c = text[index]
                when {
                    c == '\n' -> advanceNewline()
                    c == '\r' -> advanceCarriageReturn()
                    c.isWhitespace() -> skipWhitespace()
                    // Four slashes: the highlight comment, painted with its own bright
                    // colour instead of the muted comment grey.
                    c == '/' && peekChar(1) == '/' && peekChar(2) == '/' && peekChar(3) == '/' ->
                        skipHighlightLineComment()
                    c == '/' && peekChar(1) == '/' -> skipLineComment()
                    c == '/' && peekChar(1) == '*' -> skipBlockComment()
                    c == '#' -> emitDirective()
                    c == '"' || c == '\'' -> emitString(c)
                    c.isDigit() || (c == '.' && peekChar(1)?.isDigit() == true) -> emitNumber()
                    c.isLetter() || c == '_' -> emitIdentifier()
                    c == '*' && tryEmitBlockCommentKeyword() -> Unit
                    c == '{' -> emitSingle(SpanKind.BraceOpen)
                    c == '}' -> emitSingle(SpanKind.BraceClose)
                    // Parentheses and square brackets: the same dense orange as the
                    // braces, so every kind of bracket reads as one family.
                    c == '=' -> { afterEquals = true; emitSingle(SpanKind.Operator) }
                    // `;` and `:` belong to the orange symbol family (see the two-colour
                    // highlight rule): punctuation is a code symbol, not a word.
                    c == ';' -> { afterEquals = false; emitSingle(SpanKind.Symbol) }
                    // The name right after `tag:` / `type:` is a symbol (orange).
                    c == ':' -> { nextIdentifierIsSymbol = true; emitSingle(SpanKind.Symbol) }
                    c == '(' || c == '[' -> { bracketDepth++; emitSingle(SpanKind.Bracket) }
                    c == ')' || c == ']' -> { bracketDepth = maxOf(0, bracketDepth - 1); emitSingle(SpanKind.Bracket) }
                    c in PawnRegistry.OPERATOR_HEADS -> emitOperator()
                    else -> skipPunctuation()
                }
            }
        }

        private fun advanceNewline() {
            index++
            line++
            column = 0
        }

        private fun advanceCarriageReturn() {
            index += if (peekChar(1) == '\n') 2 else 1
            line++
            column = 0
        }

        private fun skipWhitespace() {
            while (hasMore()) {
                val c = text[index]
                if (!c.isWhitespace() || c == '\n' || c == '\r') break
                index++
                column++
            }
        }

        private fun skipLineComment() {
            emit(Span(line, column, SpanKind.Comment))
            while (hasMore() && text[index] != '\n' && text[index] != '\r') {
                index++
                column++
            }
        }

        /** Consumes a `////` line comment and paints it through the highlight slot. */
        private fun skipHighlightLineComment() {
            emit(Span(line, column, SpanKind.HighlightComment))
            while (hasMore() && text[index] != '\n' && text[index] != '\r') {
                // The values the explainer filled into the message are marked off
                // between two characters no Pawn source types; they get their own
                // span so the number or symbol stands out in gold from the comment.
                if (text[index] == Explainer.PLACEHOLDER_OPEN_TEXT.first()) {
                    val startColumn = column
                    while (hasMore() && text[index] != '\n' && text[index] != '\r') {
                        val c = text[index]
                        index++
                        column++
                        if (c == Explainer.PLACEHOLDER_CLOSE_TEXT.first()) break
                    }
                    emit(Span(line, startColumn, SpanKind.Placeholder))
                    continue
                }
                index++
                column++
            }
        }

        private fun skipBlockComment() {
            emit(Span(line, column, SpanKind.Comment))
            index += 2
            column += 2
            while (hasMore()) {
                when (text[index]) {
                    '\r' -> {
                        index += if (peekChar(1) == '\n') 2 else 1
                        line++
                        column = 0
                        if (hasMore()) emit(Span(line, column, SpanKind.Comment))
                    }
                    '\n' -> {
                        index++
                        line++
                        column = 0
                        if (hasMore()) emit(Span(line, column, SpanKind.Comment))
                    }
                    '*' -> if (peekChar(1) == '/') {
                        index += 2
                        column += 2
                        return
                    } else {
                        index++
                        column++
                    }
                    else -> {
                        index++
                        column++
                    }
                }
            }
        }

        private fun emitDirective() {
            val startColumn = column
            val startIndex = index
            index++
            column++
            while (hasMore() && (text[index].isLetterOrDigit() || text[index] == '_')) {
                index++
                column++
            }
            // Columns are line-relative, so use the absolute source index.
            val word = text.substring(startIndex + 1, index)
            if (PawnRegistry.isDirective(word)) {
                // Directives are painted like comment keywords: a warm amber that is
                // visible against both canvases and never confused with a function.
                emit(Span(line, startColumn, SpanKind.CommentKeyword))
            }
        }

        private fun emitString(quote: Char) {
            val startColumn = column
            index++
            column++
            var escaped = false
            while (hasMore()) {
                val c = text[index]
                when {
                    escaped -> escaped = false
                    c == '\\' -> escaped = true
                    c == quote -> {
                        index++
                        column++
                        emit(Span(line, startColumn, SpanKind.String))
                        return
                    }
                }
                index++
                column++
            }
            // Highlight an unfinished literal too.
            emit(Span(line, startColumn, SpanKind.String))
        }

        /** Consumes a numeric literal and paints it through the number slot. */
        private fun emitNumber() {
            val startColumn = column
            if (text[index] == '0' && (peekChar(1) == 'x' || peekChar(1) == 'X')) {
                // A valid `0xRRGGBB` / `0xAARRGGBB` is painted with its exact colour.
                val hexColor = tryEmitHexColor()
                if (hexColor != null) {
                    emit(hexColor)
                    return
                }
                // Not a colour: fall through to a plain hexadecimal number.
                index += 2
                column += 2
            }
            while (hasMore() && text[index] in "0123456789.eE") {
                index++
                column++
            }
            // Numbers inside [] / () or right after '=' are painted as symbols (orange).
            if (bracketDepth > 0 || afterEquals) {
                afterEquals = false
                emit(Span(line, startColumn, SpanKind.Symbol))
            } else {
                emit(Span(line, startColumn, SpanKind.Number))
            }
        }

        /**
         * Consumes an `0x` colour literal when it spells a valid `0xRRGGBB` or `0xAARRGGBB`
         * colour, and returns its span painted with that exact colour. Returns null (without
         * advancing the cursor) when the digits do not form a colour.
         */
        private fun tryEmitHexColor(): Span? {
            val startColumn = column
            val oldIndex = index
            val digitsStart = index + 2
            var i = digitsStart
            while (i < size && text[i] in "0123456789abcdefABCDEF") {
                i++
            }
            val digitCount = i - digitsStart
            if (digitCount != 6 && digitCount != 8) return null
            // A colour must not be glued to more identifier characters.
            if (i < size && (text[i].isLetterOrDigit() || text[i] == '_')) return null
            val hex = text.substring(digitsStart, i)
            val value = hex.toLongOrNull(16) ?: return null
            val argb = if (digitCount == 6) 0xFF000000.toInt() or value.toInt() else value.toInt()
            index = i
            column += i - oldIndex
            val styleId = EditorSchemeHolder.registerHexColor(argb)
            return Span(line, startColumn, SpanKind.HexColor, TextStyle.makeStyle(styleId))
        }

        private fun emitIdentifier() {
            val startColumn = column
            val startIndex = index
            while (hasMore()) {
                val c = text[index]
                if (!(c.isLetterOrDigit() || c == '_')) break
                index++
                column++
            }
            val word = text.substring(startIndex, index)
            // Identifiers inside [] / () or right after '=' are orange symbols; the name
            // after a `:` (e.g. `tag:name` or `new bool:flag`) is a symbol too. Everything
            // else keeps the green language-word classification (keyword, type, function).
            val inContext = bracketDepth > 0 || afterEquals || nextIdentifierIsSymbol
            if (afterEquals || nextIdentifierIsSymbol) {
                afterEquals = false
                nextIdentifierIsSymbol = false
            }
            val kind = if (inContext) SpanKind.Symbol else classifyIdentifier(word, index)
            emit(Span(line, startColumn, kind))
        }

        private fun classifyIdentifier(word: String, lookFrom: Int): SpanKind = when {
            PawnRegistry.isKeyword(word) -> SpanKind.Keyword
            PawnRegistry.isType(word) -> SpanKind.Type
            PawnRegistry.isConstant(word) -> SpanKind.Constant
            word in localFunctions -> SpanKind.LocalFunction
            PawnRegistry.isFunction(word) -> SpanKind.Function
            isCallSite(lookFrom) -> SpanKind.Function
            else -> SpanKind.Identifier
        }

        /** Checks whether the identifier is followed by a call parenthesis. */
        private fun isCallSite(from: Int): Boolean {
            var peek = from
            while (peek < size) {
                val c = text[peek]
                if (c == '\n' || c == '\r') return false
                if (!c.isWhitespace()) return c == '('
                peek++
            }
            return false
        }

        /** Emits the longest operator starting at the cursor. */
        private fun emitOperator() {
            val startColumn = column
            var length = 1
            for (candidate in PawnRegistry.LONG_OPERATORS) {
                if (matchesAt(index, candidate)) {
                    length = candidate.length
                    break
                }
            }
            index += length
            column += length
            emit(Span(line, startColumn, SpanKind.Operator))
        }

        private fun matchesAt(start: Int, token: String): Boolean {
            if (start + token.length > size) return false
            for (i in token.indices) {
                if (text[start + i] != token[i]) return false
            }
            return true
        }

        /** Highlights block-comment keywords. */
        private fun tryEmitBlockCommentKeyword(): Boolean {
            for (keyword in BlockCommentKeywords) {
                if (!matchesAt(index, keyword)) continue
                val startColumn = column
                index += keyword.length
                column += keyword.length
                emit(Span(line, startColumn, SpanKind.CommentKeyword))
                return true
            }
            return false
        }

        private fun skipPunctuation() {
            index++
            column++
        }

        private fun emitSingle(kind: SpanKind) {
            emit(Span(line, column, kind))
            index++
            column++
        }

        private companion object {
            private val BlockCommentKeywords = listOf("*begin", "*end", "*then")
        }
    }
}