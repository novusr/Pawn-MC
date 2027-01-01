package com.rvdjv.pawnmc.apps_data.data_compiler

import com.rvdjv.pawnmc.apps_data.data_config.ContentConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The post-compile bracket scan: one opened editor per compile, the "already commented"
 * marker store, no hint forced over a commented line, and the `<<error>>` hint text
 * (no `cause2` label any more).
 */
class CompileBracketScanTest {

    private val run = BracketRunScanner.Run(openLine = 2, endLine = 5, bracket = '(')

    @Test
    fun `a run on a commented line is left alone`() {
        val lines = listOf(
            "new a = 0;",
            "if (a == 0 // user comment",
            "{",
            " a = 1;",
            "}"
        )
        assertTrue(CompileBracketScan.runAlreadyExplained(run, lines))
    }

    @Test
    fun `a run already carrying an explainer hint is left alone`() {
        val lines = listOf(
            "new a = 0;",
            "if (a == 0 //// Oops! <<error>> hint",
            "{",
            " a = 1;",
            "}"
        )
        assertTrue(CompileBracketScan.runAlreadyExplained(run, lines))
    }

    @Test
    fun `a clean run is not explained yet`() {
        val lines = listOf(
            "new a = 0;",
            "if (a == 0",
            "{",
            " a = 1;",
            "}"
        )
        assertFalse(CompileBracketScan.runAlreadyExplained(run, lines))
    }

    @Test
    fun `the bracket hint uses the error marker`() {
        val en = CompileBracketScan.bracketExplainerText(ContentConfig.AppLanguage.EN, '(', 2)
        assertTrue(en.startsWith("<<error>> "))
    }

    @Test
    fun `the checked store keeps a file path as its entry key`() {
        val file = java.io.File(System.getProperty("java.io.tmpdir"), "pawnmc-bracket-test/x.pwn")
        val entry = ExplainerCheckedStore.Entry(file.name, file.absolutePath.replace('\\', '/'))
        assertEquals("x.pwn", entry.name)
    }
}