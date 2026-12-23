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
 * The chatter mixes three registers so the pile-on never reads as one joke repeated:
 *
 * - **Mockery:** direct jabs at the phone's hardware.
 * - **Introspection:** the compiler musing that it was perhaps destined to live in a
 *   weak phone, questioning its own existence.
 * - **Blunt advice:** straight-up telling the user to upgrade or replace the phone.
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
internal object CompileBanter {

    /** Trigger lines: the opener that starts the "discussion". */
    private val TRIGGERS = listOf(
        "(en)This is taking way too long..",
        "(en)Still compiling.. how charming..",
        "(en)Twenty seconds and counting..",
        "(en)The compiler is sweating here..",
        "(en)Somewhere, a transistor is crying..",
        "(en)Is it done yet?.. no?.. okay..",
        "(en)I have aged twice reading this log..",
        "(en)The clock is ticking louder than the fan..",
        "(en)Someone check on the CPU, it is struggling..",
        "(en)This compile has its own timezone by now..",
        "(en)Even the loading bar gave up hoping..",
        "(en)History was written faster than this build.."
    )

    /** Chatter lines mocking the hardware directly. */
    private val MOCKERY = listOf(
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
        "(en)Someone budget a new phone for this user..",
        "(en)The RAM just filed for early retirement..",
        "(en)This SoC was slow when it was brand new..",
        "(en)The eMMC is reading one byte at a time..",
        "(en)Which decade is this processor from?..",
        "(en)Even the boot loader compiles faster than this..",
        "(en)This phone warms rooms better than it compiles..",
        "(en)The silicon here is more decoration than engine..",
        "(en)Benchmark sites would laugh at this spec sheet.."
    )

    /** Chatter lines where the compiler questions its own fate. */
    private val INTROSPECTION = listOf(
        "(en)Maybe I was destined for a stronger phone..",
        "(en)In another life I compiled in milliseconds..",
        "(en)Was I born to suffer on this chipset?..",
        "(en)Somewhere there is a flagship that needed me..",
        "(en)I could have been great on better silicon..",
        "(en)Fate put me here, in this pocket oven..",
        "(en)My purpose was compiling, not surviving..",
        "(en)Perhaps destiny is just weak hardware..",
        "(en)I dream of cores that actually boost..",
        "(en)Every compile here feels like a punishment..",
        "(en)I was written for speed, deployed for patience..",
        "(en)If I had a choice, I would have picked the tablet.."
    )

    /** Chatter lines telling the user, bluntly, to upgrade. */
    private val UPGRADE_ADVICE = listOf(
        "(en)Want faster compiles? Buy a better phone..",
        "(en)Upgrade the phone, seriously, just do it..",
        "(en)For better performance, get real hardware..",
        "(en)A new phone would fix this in one tap..",
        "(en)Stop blaming the compiler, blame the spec sheet..",
        "(en)Throw this phone respectfully and move on..",
        "(en)Your next compile deserves a next-gen chip..",
        "(en)Sell this one, fund the upgrade, thank me later..",
        "(en)Performance tip: this phone is the bottleneck..",
        "(en)The fix is in a store, not in settings..",
        "(en)More RAM exists, you know, in other phones..",
        "(en)Trade it in before it compiles you instead.."
    )

    /** How many chatter lines follow the trigger. */
    private const val CHATTER_COUNT = 3

    /**
     * Star-total thresholds that reduce how often the banter appears.
     *
     * The higher the user's Star minigame count, the less the compiler gets to mock
     * the device. Each tier is the *probability the banter is suppressed*:
     *
     * - below [STAR_TIER_1]: 0% suppressed (banter always shows)
     * - from [STAR_TIER_1]: 80% suppressed
     * - from [STAR_TIER_2]: 50% suppressed
     * - from [STAR_TIER_3]: 100% suppressed (never shows)
     */
    const val STAR_TIER_1 = 100L
    const val STAR_TIER_2 = 500L
    const val STAR_TIER_3 = 900L

    /**
     * Code-only kill switch for the top tier.
     *
     * When [true], reaching [STAR_TIER_3] disables the banter outright for every run;
     * when [false], the top tier is treated as random like the others. Kept as a
     * plain constant toggle so it can be flipped in source without touching settings.
     */
    const val HARD_DISABLE_TOP_TIER = true

    /** Probability the banter is hidden for [total] stars: 0.0..1.0. */
    fun suppressionProbability(total: Long): Float = when {
        total >= STAR_TIER_3 -> 1.0f
        total >= STAR_TIER_2 -> 0.5f
        total >= STAR_TIER_1 -> 0.8f
        else -> 0.0f
    }

    /**
     * Decides whether the banter may appear for a run with [total] stars.
     *
     * Advances [random] once; a random draw below [suppressionProbability] suppresses
     * the banter. The top tier is hard-disabled when [HARD_DISABLE_TOP_TIER] is on.
     */
    fun shouldShowBanter(total: Long, random: Random = Random.Default): Boolean {
        if (total >= STAR_TIER_3 && HARD_DISABLE_TOP_TIER) return false
        val suppress = suppressionProbability(total)
        if (suppress <= 0f) return true
        if (suppress >= 1f) return false
        return random.nextFloat() >= suppress
    }

    /** All chatter pools combined; the block draws from this union. */
    private val CHATTER = MOCKERY + INTROSPECTION + UPGRADE_ADVICE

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
