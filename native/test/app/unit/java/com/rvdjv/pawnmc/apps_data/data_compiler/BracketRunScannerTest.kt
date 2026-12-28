package com.rvdjv.pawnmc.apps_data.data_compiler

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BracketRunScannerTest {

    @Test
    fun `unclosed parenthesis reports a run starting at its line for four lines`() {
        val source = listOf(
            "new a = 0;",
            "if (a == 0",
            "{",
            " a = 1;",
            "}",
            "after"
        ).joinToString("\n")
        val runs = BracketRunScanner.scan(source)
        assertEquals(1, runs.size)
        assertEquals(2, runs[0].openLine)
        assertEquals(5, runs[0].endLine)
        assertEquals('(', runs[0].bracket)
    }

    @Test
    fun `balanced brackets produce no run`() {
        val source = "if (a == 0) { a = 1; }\nnew b = array[2];"
        assertTrue(BracketRunScanner.scan(source).isEmpty())
    }

    @Test
    fun `brackets inside strings and comments are ignored`() {
        val source = "new s[] = \"(\";\n// (\n/* ( */\nprint(s);"
        assertTrue(BracketRunScanner.scan(source).isEmpty())
    }

    @Test
    fun `closing bracket of another kind does not close the open one`() {
        val source = "foo(1, arr[2)"
        val runs = BracketRunScanner.scan(source)
        assertEquals(2, runs.size)
        assertEquals('(', runs[0].bracket)
        assertEquals('[', runs[1].bracket)
    }
}
