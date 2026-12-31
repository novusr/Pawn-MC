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

    /** Moves the cursor to 1-based [line] (clamped) when the document has that line. */
    fun jumpToLine(editor: CodeEditor?, line: Int): Boolean {
        if (editor == null) return false
        val lineCount = runCatching { editor.text.lineCount }.getOrNull() ?: return false
        if (lineCount <= 0) return false
        val target = clampLine((line - 1).coerceAtLeast(0), lineCount)
        return runCatching {
            // The buffer may have been swapped between the clamp and the call; the
            // widget's own exception is caught as the last line of defence.
            if (editor.text.lineCount <= target) return@runCatching false
            editor.jumpToLine(target)
            true
        }.getOrDefault(false)
    }
}