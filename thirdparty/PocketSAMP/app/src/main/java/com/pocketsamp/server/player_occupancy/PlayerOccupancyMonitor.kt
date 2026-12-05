package com.pocketsamp.server.player_occupancy

import android.content.Context
import android.util.Log
import com.pocketsamp.server.configuration._DirectoryManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile

/**
 * Real player occupancy tracking for the running SA-MP/open.mp server.
 *
 * Source of truth is `server_log.txt` in the active server directory: the
 * engine appends one line per connection event.
 *
 *   [join] Socket has joined the server (0:127.0.0.1)
 *   [part] Socket has left the server (0:1)
 *
 * Maximum capacity comes live from `server.cfg` (`maxplayers`), never
 * hardcoded. State survives restarts through a small JSON file, so a relaunch
 * resumes from the last processed byte offset instead of re-counting history.
 *
 * Polling happens on a background dispatcher only; the UI observes
 * [occupancy] and never blocks the main thread.
 */
object PlayerOccupancyMonitor {

    private const val TAG = "PlayerOccupancy"
    private const val POLL_INTERVAL_MS = 120_000L // 2 minutes
    private const val STATE_FILE = "player_occupancy_state.json"

    /** One slot in the responsive grid; blue when occupied, grey when free. */
    data class Occupancy(
        val active: Int = 0,
        val max: Int = 0,
        val lastInspectionMs: Long = 0L,
        val monitoring: Boolean = false,
        val slots: List<Boolean> = emptyList()
    )

    /** Persisted monitoring state (JSON, hand-rolled — no extra dependency). */
    private data class PersistedState(
        val active: Int,
        val offset: Long,
        val logIdentity: String,
        val maxPlayers: Int,
        val lastInspectionMs: Long,
        val lastModifiedMs: Long
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var pollingJob: Job? = null

    /** Single reader: the polling loop and the initial resync take the same lock. */
    private val readLock = Any()

    @Volatile
    private var currentState = Occupancy()

    private val _occupancy = kotlinx.coroutines.flow.MutableStateFlow(currentState)
    val occupancy: kotlinx.coroutines.flow.StateFlow<Occupancy> = _occupancy

    /** Reads `maxplayers` from the active server's `server.cfg`; null when absent/invalid. */
    fun readMaxPlayers(context: Context): Int? {
        val cfg = File(_DirectoryManager.getServerDirectory(context), "server.cfg")
        if (!cfg.isFile) return null
        return try {
            var found: Int? = null
            cfg.forEachLine { line ->
                val trimmed = line.trim()
                if (trimmed.startsWith("#")) return@forEachLine
                val parts = trimmed.split(Regex("\\s+"), limit = 2)
                if (parts.size == 2 && parts[0].equals("maxplayers", ignoreCase = true)) {
                    val value = parts[1].trim().toIntOrNull()
                    if (value != null && value in 1..1000) found = value
                }
            }
            found
        } catch (e: Exception) {
            Log.w(TAG, "Notice: could not read server.cfg maxplayers: ${e.message}")
            null
        }
    }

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

    /** One read/parse pass. Never called on the main thread. */
    private fun inspectOnce(context: Context) {
        synchronized(readLock) {
            val serverDir = _DirectoryManager.getServerDirectory(context)
            val logFile = File(serverDir, "server_log.txt")
            val maxPlayers = readMaxPlayers(context)

            val previous = loadState(context)
            var active = previous?.active ?: 0
            var offset = previous?.offset ?: 0L
            var identity = previous?.logIdentity ?: ""
            var lastInspection = previous?.lastInspectionMs ?: 0L

            // server.cfg changed (or the folder changed): recompute capacity and
            // clamp the count so the grid never exceeds the new limit.
            if (maxPlayers != previous?.maxPlayers) {
                active = if (maxPlayers != null) active.coerceAtMost(maxPlayers) else active
            }

            val fileReady = logFile.isFile
            if (!fileReady) {
                // Missing/unreadable log: keep the last count, keep the offset so a
                // temporarily hidden file does not force a full recount.
                if (maxPlayers != previous?.maxPlayers || previous == null) {
                    saveState(context, PersistedState(active, offset, identity, maxPlayers ?: 0, lastInspection, 0L))
                }
                currentState = currentState.copy(
                    active = active,
                    max = maxPlayers ?: currentState.max,
                    lastInspectionMs = lastInspection,
                    monitoring = true
                )
                publish()
                return
            }

            val fileModified = try { logFile.lastModified() } catch (e: Exception) { 0L }
            val newIdentity = "${logFile.absolutePath}:${logFile.length()}"
            val truncatedOrReplaced = (identity.isNotEmpty() && logFile.length() < offset) ||
                // Modification time went backwards since the last pass: the file
                // was replaced or rotated, even when the new copy is longer than
                // our saved offset.
                (previous != null && previous.lastModifiedMs > 0 && fileModified in 1 until previous.lastModifiedMs)
            if (truncatedOrReplaced) {
                // Safe resync: recount from the beginning of the new file.
                offset = 0L
                active = 0
            }
            identity = newIdentity

            try {
                RandomAccessFile(logFile, "r").use { raf ->
                    val length = raf.length()
                    if (length < offset) {
                        // Truncation detected inside the file itself.
                        offset = 0L
                        active = 0
                    }
                    raf.seek(offset)
                    // A final line without its trailing newline may still be
                    // half-written by the engine; the saved offset only ever
                    // covers complete lines. Whether the file is newline-
                    // terminated decides if the last line counts.
                    val newlineTerminated = if (length > 0) {
                        raf.seek(length - 1)
                        val last = raf.read()
                        raf.seek(offset)
                        last == '\n'.code || last == '\r'.code
                    } else false
                    while (true) {
                        val pointer = raf.filePointer
                        val line = readLine(raf) ?: break
                        val atEof = raf.filePointer >= length
                        if (atEof && !newlineTerminated) {
                            // Incomplete trailing line: rewind, process next tick.
                            raf.seek(pointer)
                            break
                        }
                        when {
                            line.startsWith("[join]") -> {
                                active++
                                if (maxPlayers != null) active = active.coerceAtMost(maxPlayers)
                            }
                            line.startsWith("[part]") && line.contains("has left") -> {
                                active = (active - 1).coerceAtLeast(0)
                            }
                        }
                        offset = raf.filePointer
                    }
                }
                lastInspection = System.currentTimeMillis()
            } catch (e: Exception) {
                Log.w(TAG, "Log read failed, keeping previous offset: ${e.message}")
            }

            saveState(context, PersistedState(active, offset, identity, maxPlayers ?: 0, lastInspection, fileModified))
            currentState = currentState.copy(
                active = active,
                max = maxPlayers ?: currentState.max,
                lastInspectionMs = lastInspection,
                monitoring = true
            )
            publish()
        }
    }

    /**
     * RandomAccessFile.readLine() on Android uses a limited decoder for
     * multi-byte sequences but always stops at '\n'; we only need the line's
     * first characters, so plain readLine is fine and always leaves the file
     * pointer exactly after the newline.
     */
    private fun readLine(raf: RandomAccessFile): String? {
        return raf.readLine()
    }

    private fun publish() {
        val max = currentState.max
        _occupancy.value = currentState.copy(
            slots = if (max > 0) List(max) { index -> index < currentState.active } else emptyList()
        )
    }

    // ----- persistence ----------------------------------------------------

    private fun stateFile(context: Context): File =
        File(context.filesDir, STATE_FILE)

    private fun loadState(context: Context): PersistedState? {
        val file = stateFile(context)
        if (!file.isFile || file.length() == 0L) return null
        return try {
            val text = file.readText()
            fun field(name: String): Long? =
                Regex("\"$name\"\\s*:\\s*(-?\\d+)").find(text)?.groupValues?.get(1)?.toLongOrNull()
            fun fieldStr(name: String): String? =
                Regex("\"$name\"\\s*:\\s*\"([^\"]*)\"").find(text)?.groupValues?.get(1)
            PersistedState(
                active = (field("active") ?: return null).toInt().coerceAtLeast(0),
                offset = field("offset") ?: 0L,
                logIdentity = fieldStr("logIdentity").orEmpty(),
                maxPlayers = (field("maxPlayers") ?: 0L).toInt(),
                lastInspectionMs = field("lastInspectionMs") ?: 0L,
                lastModifiedMs = field("lastModifiedMs") ?: 0L
            )
        } catch (e: Exception) {
            Log.w(TAG, "State restore failed; recounting from log history: ${e.message}")
            null
        }
    }

    private fun saveState(context: Context, state: PersistedState) {
        try {
            val json = """
                {"active":${state.active},
                 "offset":${state.offset},
                 "logIdentity":"${state.logIdentity.replace("\"", "\\\"")}",
                 "maxPlayers":${state.maxPlayers},
                 "lastInspectionMs":${state.lastInspectionMs},
                 "lastModifiedMs":${state.lastModifiedMs}}
            """.trimIndent()
            stateFile(context).writeText(json)
        } catch (e: Exception) {
            Log.w(TAG, "State save failed: ${e.message}")
        }
    }

    /** Clears everything when the server session ends and the app moves on. */
    fun resetSession() {
        synchronized(readLock) {
            pollingJob?.cancel()
            pollingJob = null
            currentState = Occupancy()
            _occupancy.value = currentState
        }
    }
}
