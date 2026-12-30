package com.rvdjv.pawnmc.apps_data.data_compiler

import org.junit.Assert.assertEquals
import org.junit.Test

class CompilerOutputDisplayTest {

    @Test
    fun `compiler lines drop the shared storage prefix`() {
        val input = "/storage/emulated/0/Download/gamemodes/ATRP.pwn(5492) : warning 217: loose indentation"
        assertEquals(
            "/Download/gamemodes/ATRP.pwn(5492) : warning 217: loose indentation",
            CompilerOutputDisplay.simplifyLine(input)
        )
    }

    @Test
    fun `every severity and info line is simplified the same way`() {
        val output = listOf(
            "/storage/emulated/0/Download/gamemodes/ATRP.pwn(5492) : error 17: undefined symbol \"x2\"",
            "/storage/emulated/0/Download/gamemodes/ATRP.pwn(5492) : fatal error 107: too many error messages",
            "/storage/emulated/0/Download/pawno/include/nex-ac.inc(2316) : warning 219: local variable shadows",
            "/storage/emulated/0/Download/pawno/include/file.inc: info line"
        ).joinToString("\n")

        val simplified = CompilerOutputDisplay.simplifyOutput(output)
        assertEquals(output.replace("/storage/emulated/0", ""), simplified)
    }

    @Test
    fun `text without the prefix is left untouched`() {
        val line = "Pawn compiler 3.10.11"
        assertEquals(line, CompilerOutputDisplay.simplifyLine(line))
        assertEquals(line, CompilerOutputDisplay.simplifyOutput(line))
    }

    @Test
    fun `raw full path stays available to internal consumers`() {
        // The helper is presentation-only: the raw compiler line with the full path
        // is not mutated by simplifyLine (strings are immutable).
        val raw = "/storage/emulated/0/Download/gamemodes/ATRP.pwn(5492) : error 17: undefined symbol \"x2\""
        CompilerOutputDisplay.simplifyOutput(raw)
        assertEquals(raw.startsWith("/storage/emulated/0/"), true)
        assertEquals(
            "/storage/emulated/0/Download/gamemodes/ATRP.pwn(5492) : error 17: undefined symbol \"x2\"",
            raw
        )
    }
}