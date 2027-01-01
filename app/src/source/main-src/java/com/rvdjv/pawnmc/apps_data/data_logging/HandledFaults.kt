package com.rvdjv.pawnmc.apps_data.data_logging

import android.content.Context
import android.os.Build

/**
 * Funnel for failures that are handled (caught) instead of crashing.
 *
 * [record] writes the throwable into the shared app-crash database
 * (`Documents/PawnMC/logs/_data_crash.db`) with the `handled` marker set, so the
 * PocketSAMP Crash Info page shows it beside fatal crashes without the app aborting.
 *
 * Reporting must never become a new crash source: everything here is wrapped and the
 * write is a no-op when no context is available. Repeated identical faults are rate
 * limited per session so the Crash Info list does not flood with duplicates.
 */
object HandledFaults {

    /** Context kept by [installHost] so catch sites that have no context can report. */
    @Volatile
    private var host: Context? = null

    /** Faults reported this session, keyed by class+message, to avoid flooding. */
    private val seen = java.util.concurrent.ConcurrentHashMap<String, Long>()

    /** Minimum interval between two identical handled fault rows (millis). */
    private const val DEDUPE_WINDOW_MS = 60_000L

    /** Upper bound of handled rows recorded per session (safety cap). */
    private const val MAX_PER_SESSION = 40

    @Volatile
    private var sessionCount = 0

    /** Remembers the application context so catches without one can still report. */
    fun installHost(context: Context?) {
        if (context != null) host = context.applicationContext
    }

    /**
     * Records [throwable] as a handled fault. [thread] defaults to the current thread.
     * Returns true when a row was actually written.
     */
    fun record(throwable: Throwable, thread: Thread? = Thread.currentThread()): Boolean {
        return runCatching {
            val context = host ?: return false
            if (sessionCount >= MAX_PER_SESSION) return false
            val key = "${throwable.javaClass.name}|${throwable.message.orEmpty()}"
            val now = System.currentTimeMillis()
            val last = seen[key]
            if (last != null && now - last < DEDUPE_WINDOW_MS) return false
            seen[key] = now
            sessionCount++
            val stack = java.io.StringWriter().let { writer ->
                throwable.printStackTrace(java.io.PrintWriter(writer))
                writer.toString()
            }
            _app_crash_store.record(
                context,
                _app_crash_store.Entry(
                    timestamp = now,
                    exceptionClass = throwable.javaClass.name,
                    message = throwable.message ?: "No message provided",
                    threadName = thread?.name ?: "unknown",
                    deviceInfo = deviceInfoLine(),
                    stackTrace = stack,
                    handled = true
                )
            )
            true
        }.getOrDefault(false)
    }

    private fun deviceInfoLine(): String =
        "App Version: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})\n" +
            "Device Model: ${Build.MANUFACTURER} ${Build.MODEL}"
}