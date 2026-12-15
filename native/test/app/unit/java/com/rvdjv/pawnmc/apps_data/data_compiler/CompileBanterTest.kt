package com.rvdjv.pawnmc.apps_data.data_compiler

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * The console banter that fires when a compile runs suspiciously long.
 *
 * These tests pin the whole behaviour of `CompileBanter`: the line format the console
 * renders, the vocabulary the "anomalies" are allowed to use, and the randomness
 * contract (every call yields a valid block, blocks differ across draws, and a seeded
 * generator reproduces the same conversation exactly).
 *
 * `CompileBanter` is `internal` in the app module, which the unit test source set can
 * see directly: AGP compiles the test source set with the main source set as a friend,
 * so `internal` visibility is preserved across the two.
 */
class CompileBanterTest {

    // ---------------------------------------------------------------- format ----

    @Test
    fun `a block opens with one trigger line`() {
        val block = CompileBanter.nextBlock()
        val firstLine = block.lineSequence().first()
        assertTrue(firstLine, firstLine in triggersAssembled)
    }

    @Test
    fun `a block holds one trigger followed by exactly three chatter lines`() {
        val lines = CompileBanter.nextBlock().lineSequence().filter { it.isNotBlank() }.toList()
        assertEquals("1 trigger + 3 chatter", 4, lines.size)
        assertTrue("first line is the trigger", lines.first() in triggersAssembled)
        assertTrue(
            "the three replies are chatter lines",
            lines.drop(1).all { it in chatterAssembled }
        )
    }

    @Test
    fun `chatter lines carry the two-space o prefix`() {
        val replies = CompileBanter.nextBlock()
            .lineSequence().drop(1).filter { it.isNotBlank() }.toList()
        assertEquals(3, replies.size)
        replies.forEach { assertTrue("prefix missing on: $it", it.startsWith(" o ")) }
    }

    @Test
    fun `every line carries the en marker`() {
        CompileBanter.nextBlock().lineSequence()
            .filter { it.isNotBlank() }
            .forEach { line ->
                val text = line.removePrefix(" o ")
                assertTrue("no (en) marker on: $line", text.startsWith("(en)"))
            }
    }

    @Test
    fun `every line ends with the drifting double dots`() {
        CompileBanter.nextBlock().lineSequence()
            .filter { it.isNotBlank() }
            .forEach { line -> assertTrue("no trailing dots on: $line", line.trimEnd().endsWith("..")) }
    }

    @Test
    fun `block ends with a newline`() {
        val block = CompileBanter.nextBlock()
        assertTrue(block.endsWith("\n"))
    }

    @Test
    fun `no chatter line repeats inside one block`() {
        val replies = CompileBanter.nextBlock()
            .lineSequence().drop(1).filter { it.isNotBlank() }.toList()
        assertEquals("chatter must be distinct within a block", 3, replies.toSet().size)
    }

    // ------------------------------------------------------------ vocabulary ----

    @Test
    fun `the vocabulary covers mockery of weak hardware`() {
        val mockery = listOf(
            "Is this phone held together with hope?..",
            "This chipset belongs in a museum..",
            "Somewhere a potato just felt offended..",
            "Is the CPU running on vibes alone?..",
            "The RAM just filed for early retirement..",
            "Benchmark sites would laugh at this spec sheet.."
        )
        assertTrue(mockery.all { it in rawChatter })
    }

    @Test
    fun `the vocabulary covers introspection about being destined for weak phones`() {
        val introspection = listOf(
            "Maybe I was destined for a stronger phone..",
            "Was I born to suffer on this chipset?..",
            "Fate put me here, in this pocket oven..",
            "Perhaps destiny is just weak hardware..",
            "I was written for speed, deployed for patience..",
            "Every compile here feels like a punishment.."
        )
        assertTrue(introspection.all { it in rawChatter })
    }

    @Test
    fun `the vocabulary covers blunt upgrade advice`() {
        val advice = listOf(
            "Want faster compiles? Buy a better phone..",
            "Upgrade the phone, seriously, just do it..",
            "For better performance, get real hardware..",
            "The fix is in a store, not in settings..",
            "Sell this one, fund the upgrade, thank me later.."
        )
        assertTrue(advice.all { it in rawChatter })
    }

    @Test
    fun `the vocabulary holds dozens of variations`() {
        assertTrue("triggers", rawTriggers.size >= 10)
        assertTrue("chatter", rawChatter.size >= 30)
    }

    @Test
    fun `chatter pools have no duplicates`() {
        assertEquals(rawChatter.size, rawChatter.toSet().size)
        assertEquals(rawTriggers.size, rawTriggers.toSet().size)
    }

    // ------------------------------------------------------------ randomness ----

    @Test
    fun `successive draws are not identical`() {
        val first = CompileBanter.nextBlock()
        val second = CompileBanter.nextBlock()
        assertNotEquals(first, second)
    }

    @Test
    fun `many draws explore the whole trigger pool`() {
        val seen = (1..300).map { CompileBanter.nextBlock().lineSequence().first() }.toSet()
        assertEquals("every trigger must surface across many draws", triggersAssembled.size, seen.size)
    }

    @Test
    fun `a seeded generator reproduces the same block`() {
        val seeded = CompileBanter.nextBlock(Random(42))
        val seededAgain = CompileBanter.nextBlock(Random(42))
        assertEquals(seeded, seededAgain)
    }

    @Test
    fun `every chatter line eventually surfaces across many draws`() {
        val seen = mutableSetOf<String>()
        repeat(400) {
            CompileBanter.nextBlock().lineSequence()
                .drop(1).filter { it.isNotBlank() }
                .forEach(seen::add)
        }
        assertEquals("every chatter line must surface across many draws", chatterAssembled.size, seen.size)
    }

    // -------------------------------------------------------------- helpers ----

    /** Reassembles trigger lines exactly as the console renders them. */
    private val triggersAssembled: Set<String>
        get() = rawTriggers.map { "(en)$it" }.toSet()

    /** Reassembles chatter lines exactly as the console renders them. */
    private val chatterAssembled: Set<String>
        get() = rawChatter.map { " o (en)$it" }.toSet()

    /**
     * The raw line bodies, pulled through reflection so a vocabulary addition cannot
     * silently rot the tests: the pool grows, the assertions follow.
     */
    private val rawTriggers: List<String>
        get() = lineListOf("TRIGGERS")

    private val rawChatter: List<String>
        get() = lineListOf("CHATTER")

    private fun lineListOf(fieldName: String): List<String> {
        val field = CompileBanter::class.java.getDeclaredField(fieldName)
        field.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        return field.get(CompileBanter) as List<String>
    }
}
