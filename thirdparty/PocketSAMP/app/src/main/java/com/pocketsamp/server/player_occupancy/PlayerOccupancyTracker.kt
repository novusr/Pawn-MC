package com.pocketsamp.server.player_occupancy

import java.io.File
import java.io.RandomAccessFile

/**
 * Pure-JVM core of the player occupancy feature.
 *
 * Everything here works only with [java.io.File] and [java.io.RandomAccessFile],
 * so it is fully unit-testable on the JVM: a test simulates the console by
 * appending `[join]`/`[part]` lines to `server_log.txt` and then calls [inspect]
 * to check how many grid cells turned blue.
 *
 * Maximum capacity comes live from `server.cfg` (`maxplayers`), never hardcoded.
 * State survives restarts through a small JSON file, so a relaunch resumes from
 * the last processed byte offset instead of re-counting history.
 */
class PlayerOccupancyTracker(
    /** The active PocketSAMP server folder (contains `server.cfg` and `server_log.txt`). */
    private val serverDir: File,
    /** Where the persisted monitoring state is kept (`context.filesDir` in production). */
    private val stateFile: File
) {

    /** Immutable snapshot the UI renders: one Boolean per grid cell (blue when true). */
    data class Snapshot(
        val active: Int,
        val max: Int,
        val lastInspectionMs: Long,
        val slots: List<Boolean>
    ) {
        /** Blue (occupied) cells; equals [active] by construction. */
        val occupiedCells: Int get() = slots.count { it }
        /** Grey (free) cells; the remaining configured slots. */
        val freeCells: Int get() = slots.size - occupiedCells
    }

    /** Persisted monitoring state (JSON, hand-rolled — no extra dependency). */
    data class PersistedState(
        val active: Int,
        val offset: Long,
        val logIdentity: String,
        val maxPlayers: Int,
        val lastInspectionMs: Long,
        val lastModifiedMs: Long
    )

    /** Reads `maxplayers` from `server.cfg`; null when absent, invalid or unreadable. */
    fun readMaxPlayers(): Int? {
        val cfg = File(serverDir, "server.cfg")
        if (!cfg.isFile) return null
        return try {
            var found: Int? = null
            cfg.forEachLine { line ->
                val trimmed = line.trim()
                if (trimmed.startsWith("#")) return@forEachLine
                // `maxplayers 20`, `maxplayers  20`, mixed case — whitespace tolerant.
                val parts = trimmed.split(Regex("\\s+"), limit = 2)
                if (parts.size == 2 && parts[0].equals("maxplayers", ignoreCase = true)) {
                    val value = parts[1].trim().toIntOrNull()
                    if (value != null && value in 1..1000) found = value
                }
            }
            found
        } catch (e: Exception) {
            println("PlayerOccupancy: could not read server.cfg maxplayers: ${e.message}")
            null
        }
    }

    /**
     * One read/parse pass over `server_log.txt`.
     *
     * - New `[join]` lines add one blue cell; `[part]` lines that contain
     *   `has left` remove one. Nothing else is counted.
     * - The count never exceeds `maxplayers` and never goes below zero.
     * - Only complete lines advance the saved offset; a half-written trailing
     *   line is left for the next pass.
     * - Truncation, replacement or rotation triggers a safe full resync.
     */
    fun inspect(): Snapshot {
        val logFile = File(serverDir, "server_log.txt")
        val maxPlayers = readMaxPlayers()

        val previous = loadState()
        var active = previous?.active ?: 0
        var offset = previous?.offset ?: 0L
        var identity = previous?.logIdentity ?: ""
        var lastInspection = previous?.lastInspectionMs ?: 0L

        // server.cfg changed (or the folder changed): recompute capacity and
        // clamp the count so the grid never exceeds the new limit.
        if (maxPlayers != previous?.maxPlayers) {
            active = if (maxPlayers != null) active.coerceAtMost(maxPlayers) else active
        }

        if (!logFile.isFile) {
            // Missing/unreadable/empty log: keep the last count and offset so a
            // temporary access failure does not force a full recount.
            if (maxPlayers != previous?.maxPlayers || previous == null) {
                saveState(PersistedState(active, offset, identity, maxPlayers ?: 0, lastInspection, 0L))
            }
            return snapshot(active, maxPlayers ?: previous?.maxPlayers ?: 0, lastInspection)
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
                    val line = raf.readLine() ?: break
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
            println("PlayerOccupancy: log read failed, keeping previous offset: ${e.message}")
        }

        saveState(PersistedState(active, offset, identity, maxPlayers ?: 0, lastInspection, fileModified))
        return snapshot(active, maxPlayers ?: previous?.maxPlayers ?: 0, lastInspection)
    }

    /** Drops all state (server session ended / fresh simulation). */
    fun reset() {
        runCatching { stateFile.delete() }
    }

    // ----- persistence ----------------------------------------------------

    /** Exposed for tests that verify the persisted values directly. */
    fun loadState(): PersistedState? {
        if (!stateFile.isFile || stateFile.length() == 0L) return null
        return try {
            val text = stateFile.readText()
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
            println("PlayerOccupancy: state restore failed; recounting from log history: ${e.message}")
            null
        }
    }

    private fun saveState(state: PersistedState) {
        try {
            val json = """
                {"active":${state.active},
                 "offset":${state.offset},
                 "logIdentity":"${state.logIdentity.replace("\"", "\\\"")}",
                 "maxPlayers":${state.maxPlayers},
                 "lastInspectionMs":${state.lastInspectionMs},
                 "lastModifiedMs":${state.lastModifiedMs}}
            """.trimIndent()
            stateFile.writeText(json)
        } catch (e: Exception) {
            println("PlayerOccupancy: state save failed: ${e.message}")
        }
    }

    private fun snapshot(active: Int, max: Int, lastInspectionMs: Long) = Snapshot(
        active = active,
        max = max,
        lastInspectionMs = lastInspectionMs,
        slots = if (max > 0) List(max) { index -> index < active } else emptyList()
    )
}
