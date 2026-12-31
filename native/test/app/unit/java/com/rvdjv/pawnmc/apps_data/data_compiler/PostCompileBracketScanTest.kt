package com.rvdjv.pawnmc.apps_data.data_compiler

import com.rvdjv.pawnmc.apps_data.data_config.ContentConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The post-compile bracket scan leaves a run alone (no hint again, no forced open)
 * when its line already carries a comment, and the hint text carries the standard
 * `<<error>>` marker instead of the old `[cause2]` label.
 */
class PostCompileBracketScanTest {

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
        assertTrue(PostCompileBracketScan.runAlreadyExplained(run, lines, emptyList()))
    }

    @Test
    fun `a run already carrying an explainer hint is left alone`() {
        val lines = listOf(
            "new a = 0;",
            "if (a == 0 //// **{{COMPILER}} <<error>> hint",
            "{",
            " a = 1;",
            "}"
        )
        assertTrue(PostCompileBracketScan.runAlreadyExplained(run, lines, emptyList()))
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
        assertFalse(PostCompileBracketScan.runAlreadyExplained(run, lines, emptyList()))
    }

    @Test
    fun `an existing cause2 store entry marks the run as explained`() {
        val lines = listOf("new a = 0;", "if (a == 0", "{", " a = 1;", "}")
        val existing = listOf(
            DiagnosticsStore.Entry(
                line = 2, code = "cause2", kind = "cause2",
                message = "Unclosed ( since line 2", explainer = "<<error>> x", at = 0L
            )
        )
        assertTrue(PostCompileBracketScan.runAlreadyExplained(run, lines, existing))
    }

    @Test
    fun `the bracket hint uses the error marker without a cause2 label`() {
        val en = PostCompileBracketScan.cause2Text(ContentConfig.AppLanguage.EN, '(', 2)
        assertTrue(en.startsWith("<<error>> "))
        assertFalse(en.contains("[cause2]"))
    }
}