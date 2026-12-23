package com.rvdjv.pawnmc.apps_data.data_compiler

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * Star-total tiers control how often the compile banter appears.
 */
class CompileBanterSuppressionTest {

    @Test
    fun `suppression probability follows the star tiers`() {
        assertEquals(0f, CompileBanter.suppressionProbability(0L))
        assertEquals(0f, CompileBanter.suppressionProbability(99L))
        assertEquals(0.8f, CompileBanter.suppressionProbability(100L))
        assertEquals(0.8f, CompileBanter.suppressionProbability(499L))
        assertEquals(0.5f, CompileBanter.suppressionProbability(500L))
        assertEquals(0.5f, CompileBanter.suppressionProbability(899L))
        assertEquals(1f, CompileBanter.suppressionProbability(900L))
        assertEquals(1f, CompileBanter.suppressionProbability(5000L))
    }

    @Test
    fun `below the first tier the banter always shows`() {
        repeat(50) { assertTrue(CompileBanter.shouldShowBanter(50L, Random(it))) }
    }

    @Test
    fun `top tier never shows the banter`() {
        repeat(50) { assertFalse(CompileBanter.shouldShowBanter(900L, Random(it))) }
    }

    @Test
    fun `tier one and two suppress roughly the configured share`() {
        val random = Random(7)
        var shown100 = 0
        repeat(2000) { if (CompileBanter.shouldShowBanter(100L, random)) shown100++ }
        // 20% show rate expected at the 100 tier (80% suppressed).
        assertTrue("shown100=$shown100", shown100 in 250..500)

        var shown500 = 0
        repeat(2000) { if (CompileBanter.shouldShowBanter(500L, random)) shown500++ }
        // 50% show rate expected at the 500 tier.
        assertTrue("shown500=$shown500", shown500 in 850..1150)
    }
}
