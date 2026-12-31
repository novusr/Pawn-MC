package com.rvdjv.pawnmc.apps_data.data_compiler

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Per-file compile marks for the Workspace panel: error -> reddish, warning -> green,
 * clean compile -> all reset.
 */
class CompileFileMarksTest {

    private val failedOutput = """
        /storage/emulated/0/Download/2/Server.pwn(1) : error 10: invalid function or declaration
            <<error>> invalid function or declaration. Stray text sits outside any function.
        /storage/emulated/0/Download/2/Server.pwn(2) : warning 203: symbol is never used: "ifss"
            <<warning>> symbol is never used.
        /storage/emulated/0/Download/2/Server.pwn(2) : error 13: no entry point (no public functions)
            <<error>> no entry point.
        2 Errors.
    """.trimIndent()

    private val warningOutput = """
        /storage/emulated/0/Download/2/Server.pwn(2) : warning 203: symbol is never used: "p"
            <<warning>> symbol is never used.
        1 Warning.
    """.trimIndent()

    @Test
    fun `an error file is marked ERROR`() {
        val marks = CompileFileMarks.classify(failedOutput)
        assertEquals(
            CompileFileMarks.Mark.ERROR,
            marks["/storage/emulated/0/Download/2/Server.pwn"]
        )
    }

    @Test
    fun `a warning-only file is marked WARNING`() {
        val marks = CompileFileMarks.classify(warningOutput)
        assertEquals(
            CompileFileMarks.Mark.WARNING,
            marks["/storage/emulated/0/Download/2/Server.pwn"]
        )
    }

    @Test
    fun `a clean compile resets every mark`() {
        val cleanOutput = "Compilation successful.\n\nCompilation time: 107 ms\n"
        assertTrue(CompileFileMarks.classify(cleanOutput).isEmpty())
    }

    @Test
    fun `markFor matches a workspace path regardless of the storage prefix`() {
        val marks = CompileFileMarks.classify(failedOutput)
        assertEquals(
            CompileFileMarks.Mark.ERROR,
            CompileFileMarks.markFor(marks, "/storage/emulated/0/Download/2/Server.pwn")
        )
        assertNull(CompileFileMarks.markFor(marks, "/storage/emulated/0/Download/2/Other.pwn"))
    }
}