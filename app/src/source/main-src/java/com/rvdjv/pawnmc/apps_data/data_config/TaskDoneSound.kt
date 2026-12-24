package com.rvdjv.pawnmc.apps_data.data_config

import android.media.AudioManager
import android.media.ToneGenerator

/**
 * Short rising chime played when a background task finishes.
 *
 * Lives next to [SystemNotification] so the data layer (compile, server hooks) can
 * announce a finished task without importing the UI package. A `ToneGenerator` needs
 * no bundled asset; the generator is created lazily and released after a short
 * quiet delay so a second task right after reuses it. Any failure leaves the task
 * silent rather than throwing.
 */
object TaskDoneSound {

    /** Two-note rising motif: a low chirp answered by a higher one. */
    private val SUCCESS_MOTIF: List<Pair<Int, Int>> = listOf(
        ToneGenerator.TONE_PROP_BEEP to 90,
        ToneGenerator.TONE_PROP_ACK to 140
    )

    /** Two-note falling motif for a task that ended with an error. */
    private val ERROR_MOTIF: List<Pair<Int, Int>> = listOf(
        ToneGenerator.TONE_PROP_ACK to 110,
        ToneGenerator.TONE_PROP_BEEP to 150
    )

    @Volatile
    private var generator: ToneGenerator? = null

    @Volatile
    private var failed = false

    private fun toneGenerator(): ToneGenerator? {
        if (failed) return null
        generator?.let { return it }
        return runCatching {
            ToneGenerator(AudioManager.STREAM_NOTIFICATION, 70).also { generator = it }
        }.getOrElse {
            failed = true
            null
        }
    }

    /**
     * Plays the task-finished chime.
     *
     * [success] picks the rising or falling motif; the call is asynchronous on its own
     * thread so the caller (the compile job, the server hook) never blocks on audio.
     */
    fun play(success: Boolean = true) {
        val motif = if (success) SUCCESS_MOTIF else ERROR_MOTIF
        val tones = toneGenerator() ?: return
        runCatching {
            Thread {
                runCatching {
                    for ((tone, duration) in motif) {
                        tones.startTone(tone, duration)
                        Thread.sleep(duration.toLong())
                    }
                }
            }.apply { isDaemon = true; name = "pawnmc-task-done-sound" }.start()
        }
    }

    /** Releases the shared [ToneGenerator]. */
    fun release() {
        runCatching { generator?.release() }
        generator = null
    }
}
