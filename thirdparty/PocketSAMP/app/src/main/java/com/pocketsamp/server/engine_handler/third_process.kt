package com.pocketsamp.server.engine_handler

import android.util.Log
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import kotlinx.coroutines.ExperimentalCoroutinesApi

class ThirdProcess(
    private val tag: String,
    var onExit: ((exitCode: Int) -> Unit)? = null
) {
    @Volatile
    private var process: Process? = null
    private var job: Job? = null

    private val _logs = MutableSharedFlow<String>(
        replay = 100,
        extraBufferCapacity = 1000,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val logs: SharedFlow<String> = _logs.asSharedFlow()

    /**
     * Drops the replayed history.
     *
     * The flow replays the last 100 lines to every new collector; without this
     * reset a restart of the server re-broadcast the previous run's tail — the
     * ambiguous "write pipe failed" style lines the user saw at the top of the
     * console before the fresh samp03svr output arrived.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun resetHistory() {
        _logs.resetReplayCache()
    }

    val isRunning: Boolean
        get() = process?.isAlive == true

    /** Last failure reason when [start] returned false, or null when the last start succeeded. */
    var lastStartFailure: String? = null
        private set

    /**
     * True while the child is running *or* its exit is still being handled.
     *
     * [isRunning] starts reporting false the moment the child dies, but the
     * collector that calls [onExit] is still in flight at that point. Recovery
     * that launched on a bare [isRunning] check raced that collector, could call
     * `start()` first, and then `stop()` from the exit path killed the brand-new
     * run — the "restored server is dead again" report.
     */
    val isBusy: Boolean
        get() = isRunning || job?.isActive == true

    fun start(
        command: List<String>,
        workingDir: File,
        environment: Map<String, String> = emptyMap(),
        scope: CoroutineScope
    ): Boolean {
        if (isRunning) {
            Log.w(tag, "Process is already running.")
            return true
        }

        try {
            val processBuilder = ProcessBuilder(command)
                .directory(workingDir)
                .redirectErrorStream(true)

            processBuilder.environment().putAll(environment)

            val proc = processBuilder.start()
            val exitReported = java.util.concurrent.atomic.AtomicBoolean(false)
            process = proc

            job = scope.launch(Dispatchers.IO) {
                try {
                    android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_MORE_FAVORABLE)
                } catch (ignored: Exception) {
                }

                try {
                    BufferedReader(InputStreamReader(proc.inputStream), 8192).use { reader ->
                        var line: String? = reader.readLine()
                        while (line != null) {
                            // Keep draining even after cancellation: a reader that
                            // stops early leaves the child writing into a closed
                            // pipe, which the user sees as "write failed: EPIPE".
                            _logs.tryEmit("[$tag] $line")
                            line = reader.readLine()
                        }
                    }
                } catch (e: Exception) {
                    // A broken pipe on our side is only logged, never propagated:
                    // the child exit code below is still collected normally.
                    _logs.tryEmit("[$tag] Stream closed: ${e.message}")
                } finally {
                    val exitVal = proc.waitFor()
                    _logs.tryEmit("[$tag] Process exited with code $exitVal")
                    // One exit, one report per launch: `stop()` right after a crash
                    // used to run the exit handler a second time for the same process,
                    // which re-triggered the crash-recovery notice for a stop the user
                    // asked for.
                    if (exitReported.compareAndSet(false, true)) {
                        onExit?.invoke(exitVal)
                    }
                }
            }
            return true
        } catch (e: Exception) {
            lastStartFailure = e.message ?: e.javaClass.simpleName
            Log.e(tag, "Failed to start process: ${e.message}", e)
            _logs.tryEmit("[$tag] Failed to start: ${e.message}")
            return false
        }
    }

    fun stop(gracePeriodMillis: Long = 300L) {
        job?.cancel()
        process?.let {
            try {
                it.destroy()
                val deadline = System.nanoTime() +
                    java.util.concurrent.TimeUnit.MILLISECONDS.toNanos(gracePeriodMillis.coerceAtLeast(0L))
                while (it.isAlive && System.nanoTime() < deadline) {
                    val remainingMillis = java.util.concurrent.TimeUnit.NANOSECONDS
                        .toMillis(deadline - System.nanoTime())
                        .coerceAtLeast(1L)
                    Thread.sleep(minOf(50L, remainingMillis))
                }
                if (it.isAlive) {
                    // destroyForcibly was added in API 26. On API 24/25,
                    // destroy() is the available termination path.
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                        it.destroyForcibly()
                    } else {
                        it.destroy()
                    }
                }
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
                Log.w(tag, "Interrupted while waiting for process shutdown.", e)
                forceStop(it)
            } catch (e: Exception) {
                Log.w(tag, "Could not wait for process shutdown: ${e.message}", e)
                forceStop(it)
            }
        }
        process = null
    }

    /**
     * Best-effort [stop]: never throws, for callers that are already cleaning up
     * after a failure and must not be interrupted by a second exception.
     */
    fun tryStop(gracePeriodMillis: Long = 300L) {
        runCatching { stop(gracePeriodMillis) }
    }

    private fun forceStop(process: Process) {
        if (!process.isAlive) return
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            process.destroyForcibly()
        } else {
            process.destroy()
        }
    }
}
