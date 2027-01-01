package com.rvdjv.pawnmc.user_interface.editor.xedapi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The jump-to-line clamp: a line index past the document (the post-compile bracket
 * scan's line on an empty placeholder buffer) must never reach `jumpToLine` raw,
 * which crashed with `Line 1 out of bounds. line count:1`.
 */
class EditorJumpTest {

    @Test
    fun `a line past the document is clamped to the last line`() {
        assertEquals(0, EditorJump.clampLine(1, 1))
        assertEquals(4, EditorJump.clampLine(10, 5))
    }

    @Test
    fun `a line inside the document is kept`() {
        assertEquals(2, EditorJump.clampLine(2, 5))
    }

    @Test
    fun `a negative line becomes the first line`() {
        assertEquals(0, EditorJump.clampLine(-3, 5))
    }

    @Test
    fun `an empty document yields line zero`() {
        assertEquals(0, EditorJump.clampLine(5, 0))
    }

    @Test
    fun `an empty placeholder buffer is skipped instead of jumped`() {
        assertTrue(EditorJump.isEmptyPlaceholder(1, true))
        assertFalse(EditorJump.isEmptyPlaceholder(1, false))
        assertFalse(EditorJump.isEmptyPlaceholder(5, true))
    }
}