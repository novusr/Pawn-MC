package com.rvdjv.pawnmc.apps_data.data_logging

import org.junit.Assert.assertEquals
import org.junit.Test

class ConsoleLogFormatterTest {

    @Test
    fun `top-level line gets a single o marker`() {
        assertEquals(" o [LOGGING 2026/12/27 23:38]", ConsoleLogFormatter.formatLine("[LOGGING 2026/12/27 23:38]"))
    }

    @Test
    fun `field lines are indented one level and children two levels`() {
        val lines = listOf(
            "[LOGGING 2026/12/27 23:38]",
            "Compiler Version: Pawn 3.10.7",
            "Device Info:",
            "    Device: OnePlus GM1910",
            "    Android: 9 (API 28)"
        )
        val formatted = ConsoleLogFormatter.format(lines)
        assertEquals(" o [LOGGING 2026/12/27 23:38]", formatted[0])
        assertEquals(" o Compiler Version: Pawn 3.10.7", formatted[1])
        assertEquals(" o Device Info:", formatted[2])
        assertEquals("   o Device: OnePlus GM1910", formatted[3])
        assertEquals("   o Android: 9 (API 28)", formatted[4])
    }

    @Test
    fun `blank lines stay blank and are not given a marker`() {
        assertEquals("", ConsoleLogFormatter.formatLine(""))
        assertEquals("", ConsoleLogFormatter.formatLine("   "))
    }

    @Test
    fun `depth is capped so very deep lines stay readable`() {
        assertEquals(3, ConsoleLogFormatter.depthOf("            deeply nested"))
    }
}
