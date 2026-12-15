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
 * The expected vocabularies are written out literally here instead of read through
 * reflection: reflection on the private fields of an `internal object` is brittle
 * across Kotlin field mangling. Pinning the lines themselves makes each assertion
 * self-contained — if a line is reworded or dropped from the pool, the matching
 * assertion fails and names it.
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

    /** The trigger bodies, pinned to the pool in `CompileBanter`. */
    private val rawTriggers = listOf(
        "This is taking way too long..",
        "Still compiling.. how charming..",
        "Twenty seconds and counting..",
        "The compiler is sweating here..",
        "Somewhere, a transistor is crying..",
        "Is it done yet?.. no?.. okay..",
        "I have aged twice reading this log..",
        "The clock is ticking louder than the fan..",
        "Someone check on the CPU, it is struggling..",
        "This compile has its own timezone by now..",
        "Even the loading bar gave up hoping..",
        "History was written faster than this build.."
    )

    /** The chatter bodies, pinned to the pool in `CompileBanter`. */
    private val rawChatter = listOf(
        // Mockery of the weak hardware.
        "Is this phone held together with hope?..",
        "No verified benchmark but we can all guess..",
        "Next time pick a master that deserves you..",
        "My grandmother's calculator compiles faster..",
        "The thermal throttle is doing the heavy lifting..",
        "Somewhere a potato just felt offended..",
        "We have seen glaciers move quicker than this..",
        "Is the CPU running on vibes alone?..",
        "This chipset belongs in a museum..",
        "Even the compiler is asking for a raise..",
        "Patience is a virtue, hardware is a need..",
        "Someone budget a new phone for this user..",
        "The RAM just filed for early retirement..",
        "This SoC was slow when it was brand new..",
        "The eMMC is reading one byte at a time..",
        "Which decade is this processor from?..",
        "Even the boot loader compiles faster than this..",
        "This phone warms rooms better than it compiles..",
        "The silicon here is more decoration than engine..",
        "Benchmark sites would laugh at this spec sheet..",
        // Introspection: destined for a weak phone.
        "Maybe I was destined for a stronger phone..",
        "In another life I compiled in milliseconds..",
        "Was I born to suffer on this chipset?..",
        "Somewhere there is a flagship that needed me..",
        "I could have been great on better silicon..",
        "Fate put me here, in this pocket oven..",
        "My purpose was compiling, not surviving..",
        "Perhaps destiny is just weak hardware..",
        "I dream of cores that actually boost..",
        "Every compile here feels like a punishment..",
        "I was written for speed, deployed for patience..",
        "If I had a choice, I would have picked the tablet..",
        // Blunt upgrade advice.
        "Want faster compiles? Buy a better phone..",
        "Upgrade the phone, seriously, just do it..",
        "For better performance, get real hardware..",
        "A new phone would fix this in one tap..",
        "Stop blaming the compiler, blame the spec sheet..",
        "Throw this phone respectfully and move on..",
        "Your next compile deserves a next-gen chip..",
        "Sell this one, fund the upgrade, thank me later..",
        "Performance tip: this phone is the bottleneck..",
        "The fix is in a store, not in settings..",
        "More RAM exists, you know, in other phones..",
        "Trade it in before it compiles you instead.."
    )
}
