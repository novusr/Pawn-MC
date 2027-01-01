package com.rvdjv.pawnmc.user_interface.editor.xedapi

import io.github.rosemoe.sora.widget.CodeEditor

/**
 * Safe "jump to line" for the editor widget.
 *
 * Sora's `CodeEditor.jumpToLine(line)` throws `StringIndexOutOfBoundsException:
 * Line N out of bounds. line count:M` whenever the requested line is past the current
 * document (for example the bracketed file was opened but its buffer is still the
 * empty one-line placeholder). Every jump in the editor goes through here so a stale
 * line number can never crash the screen: the index is clamped to the document's own
 * line count and the widget call is wrapped as well.
 */
internal object EditorJump {

    /** Clamps a 0-based [lineIndex] into the valid range of a document with [lineCount] lines. */
    fun clampLine(lineIndex: Int, lineCount: Int): Int {
        if (lineCount <= 0) return 0
        return lineIndex.coerceIn(0, lineCount - 1)
    }

    /**
     * True when the widget is showing an empty placeholder buffer (one blank line):
     * jumping there would only park the caret on the wrong document.
     */
    fun isEmptyPlaceholder(lineCount: Int, firstLineIsBlank: Boolean): Boolean =
        lineCount <= 1 && firstLineIsBlank

    /** Moves the cursor to 1-based [line] (clamped) when the document has that line. */
    fun jumpToLine(editor: CodeEditor?, line: Int): Boolean {
        if (editor == null) return false
        val lineCount = runCatching { editor.text.lineCount }.getOrNull() ?: return false
        if (lineCount <= 0) return false
        val firstLineBlank = runCatching {
            lineCount == 1 && editor.text.getLine(0).toString().isBlank()
        }.getOrDefault(true)
        if (isEmptyPlaceholder(lineCount, firstLineBlank)) return false
        val target = clampLine((line - 1).coerceAtLeast(0), lineCount)
        return runCatching {
            // The buffer may have been swapped between the clamp and the call; the
            // widget's own exception is caught as the last line of defence.
            if (editor.text.lineCount <= target) return@runCatching false
            editor.jumpToLine(target)
            true
        }.getOrElse {
            // A failed jump is handled (the editor keeps working) but must still be
            // visible in the Crash Info store as a non-fatal (handled) fault.
            runCatching {
                com.rvdjv.pawnmc.apps_data.data_logging.HandledFaults.record(it)
            }
            false
        }
    }
}