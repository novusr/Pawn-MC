package com.rvdjv.pawnmc.user_interface.main

import kotlin.random.Random

/**
 * Startup console "descramble" effect for the main interface output panel.
 *
 * Before the real startup info (Compiler Version, App Version, ...) is printed, the
 * panel shows a block of random `X` / `x` letters whose capitalisation is reshuffled
 * every tick so the block keeps flickering. Once the flicker ends, the block is erased
 * two characters at a time from the bottom up until it is gone, and only then the real
 * info lines are revealed (one line per tick, the same cadence the console already used).
 *
 * The object is pure JVM code (no Android / Compose types) so the whole effect can be
 * exercised by unit tests: [frames] returns every intermediate screen text in order.
 */
internal object StartupScramble {

    /** How many `X`/`x` lines the placeholder block fills. */
    const val LINE_COUNT = 12

    /** Shortest placeholder line, in characters. */
    const val MIN_LINE_WIDTH = 24

    /** Longest placeholder line, in characters. */
    const val MAX_LINE_WIDTH = 40

    /** How many times the block is reshuffled before the erasing starts. */
    const val SCRAMBLE_TICKS = 12

    /** Characters removed per tick while erasing, from the bottom up. */
    const val ERASE_STEP = 2

    /**
     * One flicker frame: [LINE_COUNT] lines of `X` / `x` whose capitalisation is drawn
     * fresh from [random], so every frame differs from the last.
     */
    fun scrambleBlock(random: Random = Random.Default): String {
        return (0 until LINE_COUNT).joinToString("\n") { line ->
            val width = random.nextInt(MIN_LINE_WIDTH, MAX_LINE_WIDTH + 1)
            buildString(width) {
                repeat(width) {
                    append(if (random.nextBoolean()) 'X' else 'x')
                }
            }
        }
    }

    /**
     * Removes [count] characters from the end of [block] (the bottom-up erase, read
     * right-to-left and bottom-to-top). Blank trailing lines are dropped with them so
     * the block shrinks line by line instead of leaving empty rows behind.
     */
    fun eraseFromBottom(block: String, count: Int = ERASE_STEP): String {
        if (count <= 0 || block.isEmpty()) return block
        val remaining = (block.length - count).coerceAtLeast(0)
        return block.substring(0, remaining).trimEnd('\n')
    }

    /**
     * Every visible text of the scramble, in order: [SCRAMBLE_TICKS] flicker frames,
     * then the erase (2 characters per frame, bottom to top) until the block is gone.
     */
    fun scrambleFrames(random: Random = Random.Default): List<String> {
        val frames = mutableListOf<String>()
        var block = scrambleBlock(random)
        repeat(SCRAMBLE_TICKS) {
            frames += block
            block = scrambleBlock(random)
        }
        while (block.isNotEmpty()) {
            frames += block
            block = eraseFromBottom(block)
        }
        return frames
    }

    /** The erase frames only, starting from the last flicker block, bottom-up. */
    fun eraseFrames(block: String): List<String> {
        val frames = mutableListOf<String>()
        var current = block
        while (current.isNotEmpty()) {
            frames += current
            current = eraseFromBottom(current)
        }
        return frames
    }

    /**
     * The full sequence shown before the start of the real info: the scramble frames
     * plus the first [revealedLines] lines of [realLines] revealed one at a time.
     * The scramble frames precede the reveal; the reveal ends with [realLines] joined.
     */
    fun framesWithReveal(
        realLines: List<String>,
        random: Random = Random.Default
    ): List<String> {
        val frames = scrambleFrames(random).toMutableList()
        for (index in 1..realLines.size) {
            frames += realLines.take(index).joinToString("\n")
        }
        return frames
    }
}