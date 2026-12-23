package com.rvdjv.pawnmc.user_interface.minigame

import android.media.AudioManager
import android.media.ToneGenerator
import kotlin.random.Random

/**
 * Random tap sound for the Star minigame.
 *
 * Every tap on the star plays a short tone motif drawn at random from a large space of
 * combinations, so repeated taps never sound identical. The motifs vary in note count
 * (1 to 3 notes), which tones are chosen (a pool of 14 DTMF + supervisory tones) and each
 * note's duration, giving thousands of distinct sounds rather than a small fixed list.
 *
 * `ToneGenerator` needs no bundled audio asset and works on every device that can play
 * the standard DTMF / supervisory tones. A single [ToneGenerator] is created lazily and
 * reused; creation can fail on devices with a broken audio policy, in which case [play]
 * is silent and the minigame keeps working without sound.
 */
internal object StarTapSound {

    /** One playable note: a `ToneGenerator` tone constant and its duration in ms. */
    private data class Note(val tone: Int, val durationMs: Int)

    /** Tone pool the randomizer draws from (DTMF digits plus a few supervisory chirps). */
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

    /** Lower bound on the number of distinct combinations available. */
    internal val combinationCount: Int
        get() {
            // Sum over note counts of tones^notes * durations^notes is huge; report a
            // conservative lower bound (one-note motifs alone: 16 * 5 = 80).
            return TONES.size * DURATIONS.size
        }

    @Volatile
    private var generator: ToneGenerator? = null

    @Volatile
    private var failed = false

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

    /** Plays one randomly chosen tap sound. Never throws. */
    fun play(random: Random = Random.Default) {
        val tones = toneGenerator() ?: return
        val combo = pickCombination(random)
        runCatching {
            for ((tone, duration) in combo) {
                tones.startTone(tone, duration)
                Thread.sleep(duration.toLong())
            }
        }
    }

    /** Releases the shared [ToneGenerator]; a later [play] recreates it. */
    fun release() {
        runCatching { generator?.release() }
        generator = null
    }
}
