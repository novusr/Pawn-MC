package com.rvdjv.pawnmc.apps_data.data_config

import android.content.Context
import java.io.File
import java.io.IOException

/**
 * Filesystem side of the Star compile minigame and its NoStar visibility marker.
 *
 * Directory layout::
 *
 *     Documents/PawnMC/compiler/totalstar/<encoded>   how the running total is stored: the digits are the file name
 *     Documents/PawnMC/compiler/totalstar/_DO_NOT_EDIT_  empty guard marker
 *     Documents/PawnMC/._nostar                       marker that suppresses the Star panel
 *
 * The score is the *name* of the single valid file in `totalstar/`; its content is `_`. At most one entry is
 * kept there, written through a temporary file that is renamed into place so the previous total survives a
 * crash or a failed write. Every entry point is called from a background dispatcher, never the main thread.
 *
 * ## Encoded totals (anti-rename guard)
 *
 * The file name is not the number of stars. Every star contributes **two** to the number written in the file
 * name, so a total of 241 stars is stored as `482`. A plain `241` file is therefore never valid: it means
 * someone renamed a file by hand (or an older build wrote the raw total), and the reader rejects the entry
 * and resets the stored total to `0`. The `_DO_NOT_EDIT_` marker in the folder warns against renaming; it is
 * ignored by the reader when picking the active file.
 */
internal object StarStorage {

    /** Public, user-visible path of the marker, used in the Developer Portal output. */
    const val NOSTAR_MARKER_DISPLAY_PATH: String = "Documents/PawnMC/._nostar"

    /** Public, user-visible path of the total folder, shown in Star button help. */
    const val TOTALSTAR_DIR_DISPLAY_PATH: String = "Documents/PawnMC/compiler/totalstar"

    /** File name of the empty guard marker inside `totalstar/`. */
    const val DO_NOT_EDIT_FILE_NAME: String = "_DO_NOT_EDIT_"

    /** Content written into the active total file (`_`). */
    const val TOTAL_FILE_CONTENT: String = "_"

    private const val NOSTAR_MARKER_NAME = "._nostar"
    private const val TOTALSTAR_DIR_NAME = "totalstar"
    private const val COMPILER_DIR_NAME = "compiler"

    private val TOTAL_PATTERN = Regex("[0-9]{1,18}")
    private val STAGE_PREFIX = ".star-"
    private val STAGE_SUFFIX = ".tmp"

    /** Multiplier between the star tap count and the encoded file name (two per star). */
    const val TOTAL_MULTIPLIER: Long = 2L

    /** Folder under `Documents/PawnMC` that holds the Star score; `null` when shared storage is unavailable. */
    private fun totalStarDir(context: Context): File? =
        AppStorage.documentsRoot(context)?.let { File(File(it, COMPILER_DIR_NAME), TOTALSTAR_DIR_NAME) }

    /** `Documents/PawnMC/._nostar`, or `null` when shared storage is unavailable. */
    fun noStarMarker(context: Context): File? =
        AppStorage.documentsRoot(context)?.let { File(it, NOSTAR_MARKER_NAME) }

    /** Staged path used by [syncTotal]; never a valid total and never treated as the active file. */
    private fun stagingFile(dir: File, stamp: Long): File = File(dir, "$STAGE_PREFIX$stamp$STAGE_SUFFIX")

    private fun isStagingFile(file: File): Boolean =
        file.isFile && file.name.startsWith(STAGE_PREFIX) && file.name.endsWith(STAGE_SUFFIX)

    /** True for the `_DO_NOT_EDIT_` guard marker; never a total entry. */
    private fun isGuardMarker(file: File): Boolean = file.name == DO_NOT_EDIT_FILE_NAME

    /** Parses a raw number written in a file name; `null` when it is not a valid decimal. */
    private fun parseRawNumber(name: String): Long? =
        if (!TOTAL_PATTERN.matches(name)) null else name.toLongOrNull()

    /**
     * Decodes an encoded file name back into the number of stars.
     *
     * The stored value must be a positive multiple of [TOTAL_MULTIPLIER] (two per star). Anything else -
     * a plain `241`, a `999`, an odd number, zero - is not a valid encoded total and yields `null`.
     */
    internal fun decodeTotal(rawNumber: Long?): Long? {
        if (rawNumber == null || rawNumber < 0L) return null
        if (rawNumber % TOTAL_MULTIPLIER != 0L) return null
        return rawNumber / TOTAL_MULTIPLIER
    }

    /** Encodes a star count into the number written in the file name (two per star). */
    internal fun encodeTotal(total: Long): Long = total * TOTAL_MULTIPLIER

    /**
     * Reads the last persisted star total. Missing directory, unreadable directory, staging leftovers,
     * guard marker and malformed/renamed entries all collapse to `0`, which is the starting value the panel
     * shows.
     *
     * When several numeric files exist, the one with the highest valid encoded value wins; a valid file
     * always beats invalid ones. When two files share the same valid encoded value, either is acceptable.
     */
    fun readTotal(context: Context): Long {
        val dir = totalStarDir(context) ?: return 0L
        return readTotalFrom(dir)
    }

    internal fun readTotalFrom(dir: File): Long {
        val entries = runCatching { dir.listFiles() }.getOrNull() ?: return 0L
        var best: Long? = null
        for (entry in entries) {
            if (isStagingFile(entry) || isGuardMarker(entry)) continue
            if (!entry.isFile) continue
            val decoded = decodeTotal(parseRawNumber(entry.name)) ?: continue
            if (best == null || decoded > best) best = decoded
        }
        return best ?: 0L
    }

    /**
     * Makes sure `totalstar/` exists and holds a valid active entry before the user can tap.
     *
     * - A missing folder or an empty folder gets the `0` file written.
     * - A folder whose numeric files are all invalid (renamed by hand, e.g. `241` or `999`)
     *   is reset to a fresh `0` file so the stored state and the tap counter stay in sync;
     *   otherwise the invalid name would stay on disk and every tap would appear stuck at 0.
     *
     * Returns the star total currently stored (0 when it had to be initialised/reset).
     */
    fun ensureInitialized(context: Context): Long {
        val dir = totalStarDir(context) ?: return 0L
        return ensureInitializedIn(dir)
    }

    internal fun ensureInitializedIn(dir: File): Long {
        val entries = runCatching { dir.listFiles() }.getOrNull()
        var best: Long? = null
        var hasInvalidNumberFile = false
        entries?.forEach { entry ->
            if (isStagingFile(entry) || isGuardMarker(entry) || !entry.isFile) return@forEach
            val raw = parseRawNumber(entry.name)
            if (raw == null) return@forEach
            val decoded = decodeTotal(raw)
            if (decoded == null) {
                hasInvalidNumberFile = true
            } else if (best == null || decoded > best) {
                best = decoded
            }
        }
        val n_valid = best
        if (n_valid != null && !hasInvalidNumberFile) return n_valid
        // Either nothing valid exists yet, or an invalid entry is sitting in the folder:
        // write a clean `0` (or rewrite the best valid value) so the folder matches the
        // reported total and the next tap can move on from it.
        val target = n_valid ?: 0L
        syncTotalIn(dir, target)
        return target
    }

    /**
     * Writes [total] stars as the one active file in `totalstar/`, staging the new name first and only
     * deleting the previous entry after the new one is ready. Returns `true` when [total] is the active
     * entry afterwards.
     *
     * The `_DO_NOT_EDIT_` guard marker is ensured in the folder, and the active file receives `_` as content.
     * The staging file and the live entry can only share a folder when the shared-storage write is healthy;
     * if the rename is refused the staged file is dropped and the old entry is left untouched.
     */
    fun syncTotal(context: Context, total: Long): Boolean {
        val dir = totalStarDir(context) ?: return false
        return syncTotalIn(dir, total)
    }

    internal fun syncTotalIn(dir: File, total: Long): Boolean {
        if (total < 0L) return false
        val encoded = encodeTotal(total).toString()
        val target = File(dir, encoded)
        return try {
            if (!dir.isDirectory && !dir.mkdirs() && !dir.isDirectory) return false
            ensureGuardMarker(dir)
            if (target.isFile && target.name == encoded) {
                if (!target.readText().startsWith(TOTAL_FILE_CONTENT)) {
                    runCatching { target.writeText(TOTAL_FILE_CONTENT) }
                }
                // Same value already active: drop any other representation and stop without rewriting.
                pruneStaleEntriesExcept(dir, target)
                return true
            }
            // Keep a previous total of the same value intact; drop any clean-slate representation once the new
            // entry is in place. Do not touch the current live entry until the new one exists.
            pruneStagingFiles(dir)
            val staged = stagingFile(dir, System.nanoTime())
            try {
                staged.writeText(TOTAL_FILE_CONTENT)
                if (!staged.isFile) return false
                if (!staged.renameTo(target)) {
                    // Atomic rename unsupported or refused: fall back to creating the target directly, but
                    // only after the staged file has proven the directory is writable.
                    if (!target.createNewFile() && !target.isFile) return false
                }
            } finally {
                if (staged.exists()) staged.delete()
            }
            if (!target.isFile) return false
            pruneStaleEntriesExcept(dir, target)
            true
        } catch (error: IOException) {
            false
        } catch (error: SecurityException) {
            false
        } catch (error: UnsupportedOperationException) {
            false
        }
    }

    /** Creates the empty `_DO_NOT_EDIT_` guard marker when it is missing. */
    private fun ensureGuardMarker(dir: File) {
        val guard = File(dir, DO_NOT_EDIT_FILE_NAME)
        if (!guard.exists()) {
            runCatching { guard.createNewFile() }
        }
    }

    /** Removes every entry in [dir] except [keep] and the guard marker, respecting the single-representation rule. */
    private fun pruneStaleEntriesExcept(dir: File, keep: File) {
        dir.listFiles()?.forEach { entry ->
            if (isGuardMarker(entry)) return@forEach
            if (entry.absolutePath != keep.absolutePath) runCatching { entry.delete() }
        }
    }

    /** Best-effort cleanup of left-over staging entries from an interrupted sync. */
    private fun pruneStagingFiles(dir: File) {
        dir.listFiles()?.forEach { entry ->
            if (isStagingFile(entry)) runCatching { entry.delete() }
        }
    }

    /** True when the `._nostar` marker exists; marker presence is what suppresses the panel. */
    fun isNoStar(context: Context): Boolean = noStarMarker(context)?.exists() == true

    /** Checks the marker for the Developer Portal without creating or touching anything. */
    fun noStarStatus(context: Context): NoStarStatus {
        val marker = noStarMarker(context) ?: return NoStarStatus.Unavailable
        return if (marker.exists()) NoStarStatus.Disabled(marker.absolutePath) else NoStarStatus.Enabled
    }

    /** Creates `._nostar` so the Star minigame is suppressed on the next compile. */
    @Synchronized
    @Throws(IOException::class)
    fun enableNoStar(context: Context): Boolean = enableNoStarAtRoot(AppStorage.documentsRoot(context))

    @Synchronized
    @Throws(IOException::class)
    fun enableNoStarAtRoot(pawnMcRoot: File?): Boolean {
        val marker = pawnMcRoot?.let { File(it, NOSTAR_MARKER_NAME) }
            ?: throw IOException("Documents/PawnMC is not available for the $NOSTAR_MARKER_NAME marker.")
        if (marker.exists()) {
            if (!marker.isFile) {
                throw IOException("The $NOSTAR_MARKER_NAME marker exists but is not a file.")
            }
            return true
        }
        if (!marker.createNewFile() && !marker.isFile) {
            throw IOException("Could not create the $NOSTAR_MARKER_NAME marker.")
        }
        return true
    }

    /** Removes `._nostar` so the Star minigame can appear again on the next compile. */
    @Synchronized
    @Throws(IOException::class)
    fun disableNoStar(context: Context): Boolean = disableNoStarAtRoot(AppStorage.documentsRoot(context))

    @Synchronized
    @Throws(IOException::class)
    fun disableNoStarAtRoot(pawnMcRoot: File?): Boolean {
        val marker = pawnMcRoot?.let { File(it, NOSTAR_MARKER_NAME) }
            ?: throw IOException("Documents/PawnMC is not available for the $NOSTAR_MARKER_NAME marker.")
        if (!marker.exists()) return true
        if (!marker.isFile) {
            throw IOException("The $NOSTAR_MARKER_NAME marker exists but is not a file.")
        }
        if (!marker.delete() && marker.exists()) {
            throw IOException("Could not remove the $NOSTAR_MARKER_NAME marker.")
        }
        return true
    }

    /** Result of checking `._nostar` without mutating anything. */
    sealed interface NoStarStatus {
        /** Marker is absent: the Star panel may appear on the next compile. */
        data object Enabled : NoStarStatus

        /** Marker is present at [path]: the Star panel stays hidden. */
        data class Disabled(val path: String) : NoStarStatus

        /** Shared storage is unavailable, so the marker state cannot be read. */
        data object Unavailable : NoStarStatus
    }
}
