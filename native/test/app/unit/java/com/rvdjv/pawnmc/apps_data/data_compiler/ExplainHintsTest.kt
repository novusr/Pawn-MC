package com.rvdjv.pawnmc.apps_data.data_compiler

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The explainer hint text rules: hint detection, comment detection and the
 * "never install on a commented line" rule.
 */
class ExplainHintsTest {

    @Test
    fun `a hint comment is recognised and stripped`() {
        val line = "    new a = 1; //// Oops! <<error>> something"
        assertTrue(ExplainHints.hasHint(line))
        assertEquals("    new a = 1;", ExplainHints.stripHint(line))
    }

    @Test
    fun `the old compiler prefix hint is still recognised`() {
        val line = "    new a = 1; //// **{{COMPILER}} <<error>> something"
        assertTrue(ExplainHints.hasHint(line))
        assertEquals("    new a = 1;", ExplainHints.stripHint(line))
    }

    @Test
    fun `a line with a user comment is commented`() {
        assertTrue(ExplainHints.hasComment("new a = 1; // note"))
        assertTrue(ExplainHints.hasComment("new a = 1; /* note */"))
        assertTrue(ExplainHints.hasComment("//// Oops! <<error>> hint"))
    }

    @Test
    fun `a plain code line has no comment and can take a hint`() {
        assertFalse(ExplainHints.hasComment("new a = 1;"))
        assertTrue(ExplainHints.canAttachHint("new a = 1;"))
        assertFalse(ExplainHints.canAttachHint("new a = 1; // note"))
        assertFalse(ExplainHints.canAttachHint(""))
        assertFalse(ExplainHints.canAttachHint("   "))
    }

    @Test
    fun `hint comment carries the Oops prefix`() {
        assertEquals(
            "//// Oops! <<error>> missing bracket",
            ExplainHints.hintComment("<<error>> missing bracket")
        )
    }
}