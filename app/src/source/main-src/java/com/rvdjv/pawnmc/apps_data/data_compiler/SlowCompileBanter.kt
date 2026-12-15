package com.rvdjv.pawnmc.apps_data.data_compiler

import kotlin.random.Random

/**
 * Watchdog banter for slow compilations.
 *
 * When a compile runs noticeably long (the caller decides how long), this object picks
 * one trigger line and then follows it with a handful of chatter lines, all in en-US
 * and deliberately unlocalized: the joke is that some "anomalies" have hijacked the
 * console to gossip about the user's weak hardware, and translated gossip would break
 * the illusion. Every line ends with ".." to sell the mumbled, drifting tone.
 *
 * Format expected by the console:
 *
 * ```
 * (en)Trigger line..
 *  o (en)Chatter line..
 *  o (en)Chatter line..
 * ```
 *
 * The leading `(en)` marks the language of the hijacked output; the two-space `o`
 * prefix makes the replies read like indented voices piling onto the same thought.
 */
internal object SlowCompileBanter {

    /** Trigger lines: the opener that starts the "discussion". */
    private val TRIGGERS = listOf(
        "(en)This is taking way too long..",
        "(en)Still compiling.. how charming..",
        "(en)Twenty seconds and counting..",
        "(en)The compiler is sweating here..",
        "(en)Somewhere, a transistor is crying.."
    )

    /** Chatter lines: the pile-on that follows the trigger. */
    private val CHATTER = listOf(
        "(en)Is this phone held together with hope?..",
        "(en)No verified benchmark but we can all guess..",
        "(en)Next time pick a master that deserves you..",
        "(en)My grandmother's calculator compiles faster..",
        "(en)The thermal throttle is doing the heavy lifting..",
        "(en)Somewhere a potato just felt offended..",
        "(en)We have seen glaciers move quicker than this..",
        "(en)Is the CPU running on vibes alone?..",
        "(en)This chipset belongs in a museum..",
        "(en)Even the compiler is asking for a raise..",
        "(en)Patience is a virtue, hardware is a need..",
        "(en)Someone budget a new phone for this user.."
    )

    /** How many chatter lines follow the trigger. */
    private const val CHATTER_COUNT = 3

    /**
     * Builds one full banter block: a random trigger, then [CHATTER_COUNT] distinct
     * random chatter lines. Each call produces a different conversation.
     */
    fun nextBlock(random: Random = Random.Default): String {
        val replies = CHATTER.toMutableList()
        replies.shuffle(random)
        val block = StringBuilder(TRIGGERS.random(random))
        for (line in replies.take(CHATTER_COUNT)) {
            block.append("\n o ").append(line)
        }
        block.append("\n")
        return block.toString()
    }
}
