package com.rvdjv.pawnmc.user_interface.editor.xedapi

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputConnectionWrapper
import com.rvdjv.pawnmc.apps_data.data_config.ContentConfig
import io.github.rosemoe.sora.widget.CodeEditor
import io.github.rosemoe.sora.widget.SymbolPairMatch
import io.github.rosemoe.sora.widget.EditorRenderer

/** Separates the line and column numbers. */
internal const val LINE_COLUMN_SEPARATOR = "-"

/** Sora editor with line and column labels. */
class XedCodeEditor(context: Context) : CodeEditor(context) {

    /**
     * How opening brackets behave when typed.
     *
     * Defaults to [ContentConfig.EditorAutoClose.SMART]: no closing bracket is
     * ever inserted by the editor, so a fast `()` or `{}` can never end up with
     * a doubled closer. The value comes from the Xed Editor settings and is
     * pushed here by the editor screen whenever it changes.
     */
    var autoCloseMode: ContentConfig.EditorAutoClose =
        ContentConfig.getInstance(context).n_editor_auto_close
        set(value) {
            field = value
            refreshSymbolPairs()
        }

    /**
     * Whether the quote characters (`"` and `'`) take part in the auto-close
     * behaviour above. Brackets always follow [autoCloseMode]; the quotes only
     * pair when this switch is on as well, so an apostrophe in a comment stays
     * a plain character for anyone who turns the quote pairing off.
     */
    var autoCloseQuotes: Boolean = ContentConfig.getInstance(context).n_editor_quote_close
        set(value) {
            field = value
            refreshSymbolPairs()
        }

    /** Rebuilds sora's pair map from the current mode and quote switch. */
    private fun refreshSymbolPairs() {
        // sora's own symbol-pair matcher is the thing inserting the closers on
        // the IME path; replacing the whole pair map turns it off for good when
        // the toggle (or the stored mode) says so, instead of fighting it in
        // the input wrapper. The matcher lives in the protected
        // `languageSymbolPairs` field, reachable from this subclass.
        val pairs = languageSymbolPairs ?: SymbolPairMatch().also { languageSymbolPairs = it }
        // The matcher has no on/off flag: an empty map means every opener falls
        // through as a plain character, which is exactly the "off" behaviour.
        val bracketsOff = autoCloseMode == ContentConfig.EditorAutoClose.SMART
        if (bracketsOff) {
            pairs.putPair('(', null)
            pairs.putPair('{', null)
            pairs.putPair('[', null)
        } else {
            pairs.putPair('(', SymbolPairMatch.SymbolPair("(", ")"))
            pairs.putPair('{', SymbolPairMatch.SymbolPair("{", "}"))
            pairs.putPair('[', SymbolPairMatch.SymbolPair("[", "]"))
        }
        // The quotes follow the same mode, gated by their own switch: paired
        // when auto-close is on and the user wants them, a bare character
        // otherwise.
        if (!bracketsOff && autoCloseQuotes) {
            pairs.putPair('"', SymbolPairMatch.SymbolPair("\"", "\""))
            pairs.putPair('\'', SymbolPairMatch.SymbolPair("'", "'"))
        } else {
            pairs.putPair('"', null)
            pairs.putPair('\'', null)
        }
    }

    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection? {
        val connection = super.onCreateInputConnection(outAttrs) ?: return null
        return object : InputConnectionWrapper(connection, true) {
            override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean {
                if (text != null && text.length == 1) {
                    val typed = text[0]
                    // "Off" mode: an opening bracket inserts itself only. Commit
                    // the bare character here so sora's pair expansion never runs.
                    if (autoCloseMode == ContentConfig.EditorAutoClose.SMART &&
                        typed in OPENING_SYMBOLS
                    ) {
                        commitBareCharacter(typed)
                        return true
                    }
                    // "Smart pair" mode: the closer was auto-inserted, so a
                    // closing character typed right after it moves over instead
                    // of doubling it. "Always pair" skips this on purpose. The
                    // quotes only take part when their own switch pairs them.
                    if (autoCloseMode != ContentConfig.EditorAutoClose.PAIR_ALWAYS &&
                        skipExistingClosingCharacter(typed)
                    ) {
                        return true
                    }
                }
                return super.commitText(text, newCursorPosition)
            }

            override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
                if (beforeLength == 1 && afterLength == 0 && deleteIndentLevel()) return true
                return super.deleteSurroundingText(beforeLength, afterLength)
            }

            override fun deleteSurroundingTextInCodePoints(
                beforeLength: Int,
                afterLength: Int
            ): Boolean {
                if (beforeLength == 1 && afterLength == 0 && deleteIndentLevel()) return true
                return super.deleteSurroundingTextInCodePoints(beforeLength, afterLength)
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_DEL && deleteIndentLevel()) return true
        // Hardware keyboards type brackets through onKeyDown; route the opening
        // ones through the bare-commit path so sora's pair expansion never runs
        // regardless of the auto-close setting.
        if (event.isCtrlPressed) {
            if (onKeyShortcut(keyCode, event)) return true
            // Swallow other Ctrl+key combos: releasing them unhandled would type the
            // bare key character into the document.
            return true
        }
        val typed = event.unicodeChar
        if (typed.toChar() in OPENING_SYMBOLS && autoCloseMode == ContentConfig.EditorAutoClose.SMART) {
            commitBareCharacter(typed.toChar())
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyShortcut(keyCode: Int, event: KeyEvent): Boolean {
        if (!event.isCtrlPressed || event.isAltPressed || event.isMetaPressed) {
            return super.onKeyShortcut(keyCode, event)
        }
        val action = when (keyCode) {
            KeyEvent.KEYCODE_A -> android.R.id.selectAll
            KeyEvent.KEYCODE_C -> android.R.id.copy
            KeyEvent.KEYCODE_X -> android.R.id.cut
            KeyEvent.KEYCODE_V -> android.R.id.paste
            else -> return super.onKeyShortcut(keyCode, event)
        }
        return when (action) {
            android.R.id.selectAll -> {
                val lastLine = text.lineCount - 1
                setSelectionRegion(0, 0, lastLine, text.getLine(lastLine).length)
                true
            }
            android.R.id.copy -> copySelection()
            android.R.id.cut -> cutSelection()
            android.R.id.paste -> pasteClipboard()
            else -> super.onKeyShortcut(keyCode, event)
        }
    }

    private fun copySelection(): Boolean {
        val selection = cursor
        if (selection.leftLine == selection.rightLine && selection.leftColumn == selection.rightColumn) return false
        val copied = text.subContent(selection.leftLine, selection.leftColumn, selection.rightLine, selection.rightColumn).toString()
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager ?: return false
        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Xed", copied))
        return true
    }

    private fun cutSelection(): Boolean {
        if (!copySelection()) return false
        val selection = cursor
        text.delete(selection.leftLine, selection.leftColumn, selection.rightLine, selection.rightColumn)
        return true
    }

    private fun pasteClipboard(): Boolean {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager ?: return false
        val pasted = readClipboardPasteText(clipboard) ?: return false
        val selection = cursor
        text.insert(selection.leftLine, selection.leftColumn, pasted)
        return true
    }

    /**
     * Reads the text to paste from [clipboard]'s primary clip.
     *
     * A Windows clipboard can hold several items (and the emulator forwards all of
     * them), so picking `getItemAt(0)` always gave the *topmost* item - the user's
     * bottom-most pick ended up as the first item in the editor. When the clip has
     * several items the pick is the last non-blank text item; a single-item clip keeps
     * its only item. A blank pick falls back to the first non-blank item instead of
     * pasting nothing.
     */
    internal fun readClipboardPasteText(clipboard: android.content.ClipboardManager): String? {
        val clip = clipboard.primaryClip ?: return null
        val count = clip.itemCount
        if (count <= 0) return null
        val texts = (0 until count).mapNotNull { index ->
            clip.getItemAt(index).coerceToText(context)?.toString()
        }
        if (texts.isEmpty()) return null
        if (count == 1) return texts[0]
        return texts.lastOrNull { it.isNotBlank() } ?: texts.first()
    }

    private fun skipExistingClosingCharacter(typed: Char): Boolean {
        val canSkip = typed in CLOSING_SYMBOLS ||
            (autoCloseQuotes && typed in QUOTE_CHARACTERS &&
                autoCloseMode != ContentConfig.EditorAutoClose.SMART)
        if (!canSkip) return false
        val currentCursor = cursor
        if (currentCursor.leftLine != currentCursor.rightLine ||
            currentCursor.leftColumn != currentCursor.rightColumn
        ) return false
        val line = currentCursor.leftLine
        val column = currentCursor.leftColumn
        val lineText = text.getLine(line).toString()
        if (column >= lineText.length || lineText[column] != typed) return false
        setSelection(line, column + 1)
        return true
    }

    private fun deleteIndentLevel(): Boolean {
        val currentCursor = cursor
        if (currentCursor.leftLine != currentCursor.rightLine ||
            currentCursor.leftColumn != currentCursor.rightColumn
        ) return false

        val line = currentCursor.leftLine
        val column = currentCursor.leftColumn
        if (column == 0) return false

        val lineText = text.getLine(line).toString()
        if (column > lineText.length) return false
        val prefix = lineText.substring(0, column)
        if (prefix.any { it != ' ' && it != '\t' }) return false

        val startColumn = if (prefix.last() == '\t') {
            column - 1
        } else {
            (column - INDENT_SIZE).coerceAtLeast(0)
        }
        text.delete(line, startColumn, line, column)
        return true
    }

    /** Extra width for the column label. */
    private var columnSuffixWidth: Float = 0f

    /**
     * Resting caret position shown by the gutter `line-column` chip.
     *
     * Updated only after the caret has been still for
     * [CURSOR_READOUT_IDLE_MS]; while the user drags or taps across lines the
     * chip keeps the last settled value instead of flickering through every
     * intermediate step. The status bar uses the same idle delay.
     */
    private var settledLine: Int = 0
    private var settledColumn: Int = 0
    private var settledSingleLine: Boolean = true
    private var cursorSettleRunnable: Runnable? = null

    /** Line currently shown by the gutter chip (0-based). */
    internal fun settledCursorLine(): Int = settledLine

    /** Column currently shown by the gutter chip (0-based). */
    internal fun settledCursorColumn(): Int = settledColumn

    /** True when the settled caret is a single-line selection/caret. */
    internal fun isSettledSingleLine(): Boolean = settledSingleLine

    /**
     * Schedules the gutter chip to adopt the live caret once movement stops.
     *
     * Called from the selection-change listener; repeated calls replace the
     * pending update so only the resting position is painted.
     */
    fun scheduleCursorLabelSettle() {
        cursorSettleRunnable?.let { removeCallbacks(it) }
        val task = Runnable {
            val current = cursor
            settledLine = current.leftLine
            settledColumn = current.rightColumn
            settledSingleLine = current.leftLine == current.rightLine
            invalidate()
        }
        cursorSettleRunnable = task
        postDelayed(task, CURSOR_READOUT_IDLE_MS)
    }

    override fun onCreateRenderer(): EditorRenderer = ColumnLineNumberRenderer(this)

    override fun measureLineNumber(): Float {
        val base = super.measureLineNumber()
        if (!isLineNumberEnabled) {
            columnSuffixWidth = 0f
            return base
        }
        columnSuffixWidth = measureColumnSuffix()
        return base + columnSuffixWidth
    }

    override fun setTextSizePx(size: Float) {
        super.setTextSizePx(size)
        columnSuffixWidth = 0f
    }

    override fun setTypefaceText(typefaceText: Typeface) {
        super.setTypefaceText(typefaceText)
        columnSuffixWidth = 0f
    }

    /** Updates the gutter width after text or font changes. */
    fun refreshColumnSuffixWidth() {
        val newWidth = if (isLineNumberEnabled) measureColumnSuffix() else 0f
        if (newWidth != columnSuffixWidth) {
            columnSuffixWidth = newWidth
            requestLayout()
            invalidate()
        }
    }

    /** Returns the extra gutter width. */
    fun getColumnSuffixWidth(): Float = columnSuffixWidth

    private fun measureColumnSuffix(): Float {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = typefaceText
            textSize = textSizePx
        }
        val digits = digitsOf(maxOf(cursor.leftColumn, cursor.rightColumn) + 1)
        val sample = "8".repeat(digits)
        return paint.measureText(LINE_COLUMN_SEPARATOR + sample)
    }

    private fun digitsOf(value: Int): Int {
        var digits = 1
        var remaining = value
        while (remaining >= 10) {
            remaining /= 10
            digits++
        }
        return digits
    }

    private companion object {
        const val INDENT_SIZE = 4
        val OPENING_SYMBOLS = setOf('(', '{', '[')
        val CLOSING_SYMBOLS = setOf(')', '}', ']')
        val QUOTE_CHARACTERS = setOf('"', '\'')
    }

    /**
     * Inserts [character] directly, replacing the selection when there is one,
     * without going through sora's symbol-pair expansion.
     */
    private fun commitBareCharacter(character: Char) {
        val currentCursor = cursor
        if (currentCursor.leftLine != currentCursor.rightLine ||
            currentCursor.leftColumn != currentCursor.rightColumn
        ) {
            text.delete(
                currentCursor.leftLine, currentCursor.leftColumn,
                currentCursor.rightLine, currentCursor.rightColumn
            )
        }
        text.insert(currentCursor.leftLine, currentCursor.leftColumn, character.toString())
    }
}

/** Draws the caret column beside relevant line numbers. */
private class ColumnLineNumberRenderer(host: CodeEditor) : EditorRenderer(host) {

    /** The renderer does not expose its editor reference. */
    private val host = host

    private val chipPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun drawLineNumber(
        canvas: Canvas,
        line: Int,
        row: Int,
        offsetX: Float,
        width: Float,
        color: Int
    ) {
        val owner = host as? XedCodeEditor
        val suffixWidth = owner?.getColumnSuffixWidth() ?: 0f
        val column = if (suffixWidth > 0f) columnLabelFor(line, row) else null
        if (owner == null || column == null) {
            super.drawLineNumber(canvas, line, row, offsetX, width, color)
            return
        }

        // Draw the line and column in a rounded gutter label.
        val metrics = host.lineNumberMetrics
        val top = host.getRowTop(row) - host.offsetY
        val bottom = host.getRowBottom(row) - host.offsetY
        val textHeight = metrics.descent - metrics.ascent
        val y = (top + bottom) / 2f - textHeight / 2f - metrics.ascent

        // The column is already one-based.
        val label = "${line + 1}$LINE_COLUMN_SEPARATOR$column"
        chipPaint.textSize = host.textSizePx * 0.82f
        chipPaint.typeface = host.typefaceLineNumber
        val textWidth = chipPaint.measureText(label)
        val padH = chipPaint.textSize * 0.5f
        val padV = chipPaint.textSize * 0.32f
        val chipHeight = textHeight + padV * 2
        val chipTop = (top + bottom) / 2f - chipHeight / 2f
        val chipRight = offsetX + width - padH * 0.4f
        val chipLeft = chipRight - textWidth - padH * 2

        chipPaint.style = Paint.Style.FILL
        chipPaint.color = CHIP_BACKGROUND
        canvas.drawRoundRect(
            chipLeft, chipTop, chipRight, chipTop + chipHeight,
            chipHeight / 2f, chipHeight / 2f, chipPaint
        )

        chipPaint.style = Paint.Style.STROKE
        chipPaint.strokeWidth = 1f
        chipPaint.color = CHIP_BORDER
        canvas.drawRoundRect(
            chipLeft, chipTop, chipRight, chipTop + chipHeight,
            chipHeight / 2f, chipHeight / 2f, chipPaint
        )

        chipPaint.style = Paint.Style.FILL
        chipPaint.color = CHIP_TEXT
        chipPaint.textAlign = Paint.Align.CENTER
        canvas.drawText(label, (chipLeft + chipRight) / 2f, y, chipPaint)
    }

    /** Returns the displayed column for [line], or null when none applies. */
    private fun columnLabelFor(line: Int, row: Int): Int? {
        // Show the label only on the first wrapped row.
        val layout = host.layout ?: return null
        val rowInfo = layout.getRowAt(row)
        if (!rowInfo.isLeadingRow || rowInfo.lineIndex != line) return null

        val owner = host as? XedCodeEditor ?: return null
        // A selection spanning several lines (Select All included) suppresses the
        // column chip entirely: painting a "line-1" chip on every row of a large
        // selection forces a full gutter repaint per row for no information.
        if (!owner.isSettledSingleLine()) return null
        val leftLine = owner.settledCursorLine()
        val column = owner.settledCursorColumn()

        return if (line == leftLine) column + 1 else null
    }

    private companion object {
        // Gutter label colors: warm amber instead of the blue-violet the chip used to
        // carry, so the caret label belongs to the same palette as the code around it.
        const val CHIP_BACKGROUND = 0x40FFA126
        const val CHIP_BORDER = 0x80FFC46B.toInt()
        const val CHIP_TEXT = 0xFFFFE8C4.toInt()
    }
}
