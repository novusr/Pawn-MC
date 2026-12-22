package com.rvdjv.pawnmc.apps_data.data_config

import android.content.Context
import java.io.File
import java.io.IOException

/**
 * Filesystem side of the Star compile minigame and its NoStar visibility marker.
 *
 * Directory layout::
 *
 *     Documents/PawnMC/compiler/totalstar/<total>   how the running total is stored: the digits are the file name
 *     Documents/PawnMC/._nostar                     marker that suppresses the Star panel
 *
 * The score is the *name* of the single file in `totalstar/`; its content is irrelevant. At most one entry is
 * kept there, written through a temporary file that is renamed into place so the previous total survives a
 * crash or a failed write. Every entry point is called from a background dispatcher, never the main thread.
 */
internal object StarStorage {

    /** Public, user-visible path of the marker, used in the Developer Portal output. */
    const val NOSTAR_MARKER_DISPLAY_PATH: String = "Documents/PawnMC/._nostar"

    private const val NOSTAR_MARKER_NAME = "._nostar"
    private const val TOTALSTAR_DIR_NAME = "totalstar"
    private const val COMPILER_DIR_NAME = "compiler"

    private val TOTAL_PATTERN = Regex("[0-9]{1,18}")
    private val STAGE_PREFIX = ".star-"
    private val STAGE_SUFFIX = ".tmp"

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

    /** Parses a public total from [name]; `null` when it is not a valid decimal total. */
    private fun parseTotal(name: String): Long? =
        if (!TOTAL_PATTERN.matches(name)) null else name.toLongOrNull()

    /**
     * Reads the last persisted total. Missing directory, unreadable directory, staging leftovers and malformed
     * entries all collapse to `0`, which is the starting value the panel shows.
     */
    fun readTotal(context: Context): Long {
        val dir = totalStarDir(context) ?: return 0L
        return readTotalFrom(dir)
    }

    internal fun readTotalFrom(dir: File): Long {
        val entries = runCatching { dir.listFiles() }.getOrNull() ?: return 0L
        var best: Long? = null
        for (entry in entries) {
            if (isStagingFile(entry)) continue
            val parsed = parseTotal(entry.name) ?: continue
            if (best == null || parsed > best) best = parsed
        }
        return best ?: 0L
    }

    /**
     * Writes [total] as the one active file in `totalstar/`, staging the new name first and only deleting the
     * previous entry after the new one is ready. Returns `true` when [total] is the active entry afterwards.
     *
     * The staging file and the live entry can only share a folder when the shared-storage write is healthy;
     * if the rename is refused the staged file is dropped and the old entry is left untouched.
     */
    fun syncTotal(context: Context, total: Long): Boolean {
        val dir = totalStarDir(context) ?: return false
        return syncTotalIn(dir, total)
    }

    internal fun syncTotalIn(dir: File, total: Long): Boolean {
        if (total < 0L) return false
        val target = File(dir, total.toString())
        return try {
            if (!dir.isDirectory && !dir.mkdirs() && !dir.isDirectory) return false
            if (target.isFile && target.name == total.toString()) {
                // Same value already active: drop any other representation and stop without rewriting.
                pruneStaleEntriesExcept(dir, target)
                return true
            }
            // Keep a previous total of the same value intact; drop any clean-slate representation once the new
            // entry is in place. Do not touch the current live entry until the new one exists.
            pruneStagingFiles(dir)
            val staged = stagingFile(dir, System.nanoTime())
            try {
                if (!staged.createNewFile() && !staged.isFile) return false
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

    /** Removes every entry in [dir] except [keep], respecting the single-representation rule. */
    private fun pruneStaleEntriesExcept(dir: File, keep: File) {
        dir.listFiles()?.forEach { entry ->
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
