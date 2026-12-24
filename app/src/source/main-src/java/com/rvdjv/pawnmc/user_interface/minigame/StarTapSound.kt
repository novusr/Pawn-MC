package com.rvdjv.pawnmc.user_interface.minigame

import android.media.AudioManager
import android.media.ToneGenerator
import kotlin.random.Random

/**
 * Tap sound for the Star minigame.
 *
 * The motif — a random 1..3 note sequence picked from a pool of 16 DTMF/supervisory tones
 * and 5 durations — is drawn **once** when the minigame UI appears ([prepare]) and then
 * reused for every tap while the panel is open. Picking on every tap would re-run the
 * randomizer and build new lists on each click, which is extra work on weak phones; the
 * motif now changes only when the panel is reopened.
 *
 * `ToneGenerator` needs no bundled audio asset; a single generator is created lazily and
 * reused. Creation failure leaves the minigame silent instead of throwing.
 */
internal object StarTapSound {

    /** Tone pool the randomizer draws from (DTMF digits plus a couple of supervisory chirps). */
    private val TONES: List<Int> = listOf(
        ToneGenerator.TONE_DTMF_0,
        ToneGenerator.TONE_DTMF_1,
        ToneGenerator.TONE_DTMF_2,
        ToneGenerator.TONE_DTMF_3,
        ToneGenerator.TONE_DTMF_4,
        ToneGenerator.TONE_DTMF_5,
        ToneGenerator.TONE_DTMF_6,
        ToneGenerator.TONE_DTMF_7,
        ToneGenerator.TONE_DTMF_8,
        ToneGenerator.TONE_DTMF_9,
        ToneGenerator.TONE_DTMF_A,
        ToneGenerator.TONE_DTMF_B,
        ToneGenerator.TONE_DTMF_C,
        ToneGenerator.TONE_DTMF_D,
        ToneGenerator.TONE_PROP_BEEP,
        ToneGenerator.TONE_PROP_BEEP2
    )

    /** Possible note durations (ms) the randomizer picks from. */
    private val DURATIONS: List<Int> = listOf(35, 45, 55, 65, 80)

    /** Minimum and maximum notes in one tap motif. */
    private const val MIN_NOTES = 1
    private const val MAX_NOTES = 3

    /** Conservative lower bound on the number of distinct combinations available. */
    internal val combinationCount: Int
        get() = TONES.size * DURATIONS.size

    @Volatile
    private var generator: ToneGenerator? = null

    @Volatile
    private var failed = false

    /** The motif chosen when the panel was last prepared; empty until [prepare] runs. */
    @Volatile
    private var activeMotif: List<Pair<Int, Int>> = emptyList()

    private fun toneGenerator(): ToneGenerator? {
        if (failed) return null
        generator?.let { return it }
        return runCatching {
            ToneGenerator(AudioManager.STREAM_MUSIC, 60).also { generator = it }
        }.getOrElse {
            failed = true
            null
        }
    }

    /**
     * Picks one random motif: [MIN_NOTES]..[MAX_NOTES] notes, each a random tone from
     * [TONES] and a random duration from [DURATIONS]. Exposed for tests.
     */
    internal fun pickCombination(random: Random = Random.Default): List<Pair<Int, Int>> {
        val noteCount = random.nextInt(MIN_NOTES, MAX_NOTES + 1)
        return buildList(noteCount) {
            repeat(noteCount) {
                val tone = TONES[random.nextInt(TONES.size)]
                val duration = DURATIONS[random.nextInt(DURATIONS.size)]
                add(tone to duration)
            }
        }
    }

    /**
     * Chooses the tap motif once when the minigame panel appears.
     *
     * Taps only replay [activeMotif]; the randomizer is not re-run per click.
     */
    fun prepare(random: Random = Random.Default) {
        activeMotif = pickCombination(random)
    }

    /** Motif currently in use (for tests / diagnostics). */
    internal fun activeMotif(): List<Pair<Int, Int>> = activeMotif

    /** Plays the prepared tap motif. Never throws; silent when the tone generator is unavailable. */
    fun play() {
        val motif = activeMotif
        if (motif.isEmpty()) return
        val tones = toneGenerator() ?: return
        runCatching {
            for ((tone, duration) in motif) {
                tones.startTone(tone, duration)
                Thread.sleep(duration.toLong())
            }
        }
    }

    /** Releases the shared [ToneGenerator] and forgets the motif. */
    fun release() {
        runCatching { generator?.release() }
        generator = null
        activeMotif = emptyList()
    }
}
