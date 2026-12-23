package com.rvdjv.pawnmc.apps_data.data_compiler

import com.rvdjv.pawnmc.apps_data.data_config.ContentConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FailTest {
    @Test
    fun `detects error count from compiler output`() {
        val output = """
            Exit code: 1
            source.pawn(10) : warning 217: "foo" is assigned a value but never used
            source.pawn(20) : error 017: undefined symbol "bar"
            source.pawn(21) : error 017: undefined symbol "bar"
            source.pawn(22) : error 017: undefined symbol "bar"
            source.pawn(23) : error 017: undefined symbol "bar"
            source.pawn(24) : error 017: undefined symbol "bar"
            6 Errors.
        """.trimIndent()

        assertEquals(6, Compiler.extractErrorCount(output))
        assertTrue(Compiler.shouldRetryWithAlternative(output, 5))
    }

    @Test
    fun `returns the other compiler version`() {
        assertEquals(ContentConfig.CompilerVersion.V31011, ContentConfig.CompilerVersion.V3107.other())
        assertEquals(ContentConfig.CompilerVersion.V3107, ContentConfig.CompilerVersion.V31011.other())
    }
}
