package com.pocketsamp.server.player_occupancy

import android.content.Context
import android.util.Log
import com.pocketsamp.server.configuration._DirectoryManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Android-facing wrapper of [PlayerOccupancyTracker]: owns the 120-second
 * polling loop, the UI state flow, and the lifecycle (started/stopped by
 * [com.pocketsamp.server.service_handler.RuntimeService]).
 *
 * All parsing, incremental reading and persistence live in the pure-JVM
 * tracker so it can be unit-tested by simulating console output.
 */
object PlayerOccupancyMonitor {

    private const val TAG = "PlayerOccupancy"
    private const val POLL_INTERVAL_MS = 120_000L // 2 minutes
    private const val STATE_FILE = "player_occupancy_state.json"

    /** UI snapshot; one Boolean per grid cell (blue when true). */
    data class Occupancy(
        val active: Int = 0,
        val max: Int = 0,
        val lastInspectionMs: Long = 0L,
        val monitoring: Boolean = false,
        val slots: List<Boolean> = emptyList()
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var pollingJob: Job? = null

    /** Single reader: the polling loop and the on-entry pass take the same lock. */
    private val readLock = Any()

    @Volatile
    private var currentState = Occupancy()

    private val _occupancy = kotlinx.coroutines.flow.MutableStateFlow(currentState)
    val occupancy: kotlinx.coroutines.flow.StateFlow<Occupancy> = _occupancy

    private fun trackerFor(context: Context): PlayerOccupancyTracker {
        val serverDir = _DirectoryManager.getServerDirectory(context)
        return PlayerOccupancyTracker(serverDir, File(context.filesDir, STATE_FILE))
    }

    /** Reads `maxplayers` from the active server's `server.cfg`; null when absent/invalid. */
    fun readMaxPlayers(context: Context): Int? = trackerFor(context).readMaxPlayers()

    /**
     * Starts monitoring while the server session is active.
     *
     * Idempotent: repeated calls while a loop is already running are no-ops, so
     * service start/stop cycles never create duplicate readers.
     */
    fun startMonitoring(context: Context) {
        synchronized(readLock) {
            if (pollingJob?.isActive == true) return
            pollingJob = scope.launch {
                currentState = currentState.copy(monitoring = true)
                publish()
                while (isActive) {
                    try {
                        withContext(Dispatchers.IO) { inspectOnce(context) }
                    } catch (e: Exception) {
                        Log.w(TAG, "Log inspection failed: ${e.message}")
                    }
                    delay(POLL_INTERVAL_MS)
                }
            }
        }
    }

    /** Stops the polling loop when the server session ends. */
    fun stopMonitoring() {
        synchronized(readLock) {
            pollingJob?.cancel()
            pollingJob = null
            currentState = currentState.copy(monitoring = false)
            publish()
        }
    }

    /** Instant UI refresh hook the dashboard calls on entry so the card is not stale. */
    fun inspectNow(context: Context) {
        scope.launch { withContext(Dispatchers.IO) { inspectOnce(context) } }
    }

    /** One read/parse pass. Never runs on the main thread. */
    private fun inspectOnce(context: Context) {
        synchronized(readLock) {
            val snapshot = try {
                trackerFor(context).inspect()
            } catch (e: Exception) {
                Log.w(TAG, "Log read failed: ${e.message}")
                null
            }
            if (snapshot != null) {
                currentState = currentState.copy(
                    active = snapshot.active,
                    max = snapshot.max,
                    lastInspectionMs = snapshot.lastInspectionMs,
                    monitoring = true
                )
                publish()
            }
        }
    }

    private fun publish() {
        val max = currentState.max
        _occupancy.value = currentState.copy(
            slots = if (max > 0) List(max) { index -> index < currentState.active } else emptyList()
        )
    }
}
