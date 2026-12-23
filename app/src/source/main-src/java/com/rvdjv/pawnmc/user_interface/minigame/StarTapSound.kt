package com.rvdjv.pawnmc.user_interface.minigame

import android.media.AudioManager
import android.media.ToneGenerator
import kotlin.random.Random

/**
 * Random tap sound for the Star minigame.
 *
 * Every tap on the star plays a short tone block built from at least eight distinct
 * combinations. The blocks are held as (tone, duration) pairs and drawn at random on each
 * tap, so repeated taps never sound identical. `ToneGenerator` needs no bundled audio
 * asset and works on every device that can play the standard DTMF / supervisory tones.
 *
 * A single [ToneGenerator] is created lazily and reused; creation can fail on devices
 * with a broken audio policy, in which case [play] is silent and the minigame keeps
 * working without sound.
 */
internal object StarTapSound {

    /** One playable note: a `ToneGenerator` tone constant and its duration in ms. */
    private data class Note(val tone: Int, val durationMs: Int)

    /**
     * At least eight distinct tap combinations.
     *
     * Each entry is a short two-note motif so the taps read as a playful chirp rather than
     * a single beep; the list holds more than eight so the randomizer has room to vary.
     */
    private val COMBINATIONS: List<List<Note>> = listOf(
        listOf(Note(ToneGenerator.TONE_DTMF_1, 45), Note(ToneGenerator.TONE_DTMF_5, 55)),
        listOf(Note(ToneGenerator.TONE_DTMF_2, 45), Note(ToneGenerator.TONE_DTMF_6, 55)),
        listOf(Note(ToneGenerator.TONE_DTMF_3, 45), Note(ToneGenerator.TONE_DTMF_7, 55)),
        listOf(Note(ToneGenerator.TONE_DTMF_4, 45), Note(ToneGenerator.TONE_DTMF_8, 55)),
        listOf(Note(ToneGenerator.TONE_DTMF_5, 45), Note(ToneGenerator.TONE_DTMF_1, 55)),
        listOf(Note(ToneGenerator.TONE_DTMF_6, 45), Note(ToneGenerator.TONE_DTMF_2, 55)),
        listOf(Note(ToneGenerator.TONE_DTMF_7, 45), Note(ToneGenerator.TONE_DTMF_3, 55)),
        listOf(Note(ToneGenerator.TONE_DTMF_8, 45), Note(ToneGenerator.TONE_DTMF_4, 55)),
        listOf(Note(ToneGenerator.TONE_DTMF_0, 45), Note(ToneGenerator.TONE_DTMF_9, 55)),
        listOf(Note(ToneGenerator.TONE_DTMF_9, 45), Note(ToneGenerator.TONE_DTMF_0, 55))
    )

    /** Number of distinct sound combinations available. */
    internal val combinationCount: Int get() = COMBINATIONS.size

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

    /** Picks one combination at random (exposed for tests). */
    internal fun pickCombination(random: Random = Random.Default): List<Pair<Int, Int>> =
        COMBINATIONS[random.nextInt(COMBINATIONS.size)].map { it.tone to it.durationMs }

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
