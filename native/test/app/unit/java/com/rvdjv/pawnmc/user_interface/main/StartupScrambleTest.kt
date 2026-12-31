package com.rvdjv.pawnmc.user_interface.main

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * The startup console `X`/`x` scramble that plays on the main interface output panel
 * before the real Compiler Version / App Version lines are revealed.
 */
class StartupScrambleTest {

    @Test
    fun `a block is made of X and x only and has the expected line count`() {
        val block = StartupScramble.scrambleBlock(Random(1))
        val lines = block.split('\n')
        assertEquals(StartupScramble.LINE_COUNT, lines.size)
        lines.forEach { line ->
            assertTrue(line.length in StartupScramble.MIN_LINE_WIDTH..StartupScramble.MAX_LINE_WIDTH)
            assertTrue(line.all { it == 'X' || it == 'x' })
        }
    }

    @Test
    fun `the capitalisation is reshuffled between frames`() {
        val first = StartupScramble.scrambleBlock(Random(1))
        val second = StartupScramble.scrambleBlock(Random(2))
        assertNotEquals(first, second)
    }

    @Test
    fun `erase removes two characters at a time from the bottom`() {
        val block = "XXX\nxxx"
        val once = StartupScramble.eraseFromBottom(block)
        assertEquals("XXX\nx", once)
        assertEquals("XXX", StartupScramble.eraseFromBottom(once, 1))
        assertEquals("", StartupScramble.eraseFromBottom("XX", 2))
        assertEquals("", StartupScramble.eraseFromBottom("X", 2))
    }

    @Test
    fun `erase frames run from the full block down to empty`() {
        val frames = StartupScramble.eraseFrames("XXXX\nxxxx")
        assertEquals("XXXX\nxxxx", frames.first())
        assertEquals("XXXX\nxxx", frames[1])
        assertTrue(frames.last().length > 0)
        assertTrue(frames.size > 1)
        // every frame is strictly shorter than the previous one
        frames.zipWithNext().forEach { (a, b) -> assertTrue(b.length < a.length) }
    }

    @Test
    fun `frames end with the real info lines revealed one at a time`() {
        val real = listOf(" o Compiler Version: Pawn 3.10.7", " o App Version: 1.5.4")
        val frames = StartupScramble.framesWithReveal(real, Random(3))
        assertEquals(real.take(1).joinToString("\n"), frames[frames.size - 2])
        assertEquals(real.joinToString("\n"), frames.last())
    }
}