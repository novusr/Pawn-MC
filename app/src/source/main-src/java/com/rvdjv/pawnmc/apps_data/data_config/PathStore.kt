package com.rvdjv.pawnmc.apps_data.data_config

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Reusable path persistence for PawnMC's two "remembered folder" surfaces.
 *
 * A single JSON file per surface lives under `Documents/PawnMC/` so the paths
 * survive an uninstall + reinstall of the app itself:
 *
 *  - `workspace/workspace.json`   — Xed Editor workspace folders and their tabs
 *  - `filemanager/filemanager.json` — PocketSAMP File Manager / server folder
 *
 * When a stored path no longer exists on disk it is silently dropped from the
 * file, which keeps the restore pass from burning IO on dead entries.
 */
object PathStore {

    /**
     * Candidate JSON files for [surface], in order of preference.
     *
     * `AppStorage.dataRoot()` only answers with the public `Documents/PawnMC` tree while
     * the "All files access" grant is present, and falls back to the app-private
     * `Android/data/...` tree otherwise. Reading only through it meant a store that is
     * plainly readable on disk (the one that survived the reinstall) was missed whenever
     * the grant was not reported yet. Every root is tried, public first.
     */
    private fun candidateFiles(context: Context, surface: String): List<File> {
        val roots = linkedSetOf<File>()
        AppStorage.documentsRoot(context)?.let { roots += it }
        runCatching { context.getExternalFilesDir(null) }.getOrNull()
            ?.let { roots += File(it, AppStorage.PUBLIC_DIR_NAME) }
        roots += AppStorage.privateRoot(context)
        return roots.map { root -> File(File(root, surface), "$surface.json") }
    }

    /**
     * Roots the store is looked up in, public Documents first.
     *
     * Exposed for the unit tests that pin the preference order: the store that survives an
     * uninstall is the public one, and it must win over the app-scoped copy of the same
     * name even when both exist.
     */
    internal fun candidateRoots(context: Context, surface: String): List<File> =
        candidateFiles(context, surface).mapNotNull { it.parentFile?.parentFile }

    /**
     * The JSON file for [surface], or null when no folder that could hold it is there.
     *
     * Nothing is read *or written* unless the surface folder already exists: creating the
     * file at a fallback location is exactly what made a reinstall open the wrong folder
     * (the real `workspace.json` stayed untouched while a second, empty store appeared
     * somewhere else).
     */
    fun fileFor(context: Context, surface: String): File? =
        candidateFiles(context, surface).firstOrNull { it.parentFile?.isDirectory == true }

    /** True when some folder for [surface] exists (and a write can land there). */
    fun isAvailable(context: Context, surface: String = "workspace"): Boolean =
        fileFor(context, surface) != null

    /** Reads the saved string list for [surface]. */
    fun readPaths(context: Context, surface: String): List<String> {
        // Every candidate is tried, not just the preferred one: the store that survived an
        // uninstall is the only one with content, and it may sit in either root.
        for (file in candidateFiles(context, surface)) {
            if (!file.isFile) continue
            val paths = runCatching {
                val root = JSONObject(file.readText())
                root.optJSONArray("paths")?.let { array ->
                    (0 until array.length()).mapNotNull { index ->
                        val value = array.optString(index, "").trim()
                        value.takeIf { it.isNotEmpty() }
                    }
                } ?: emptyList()
            }.getOrDefault(emptyList())
            if (paths.isNotEmpty()) return paths
        }
        return emptyList()
    }

    /**
     * Writes [paths] for [surface] and returns what the store now holds.
     *
     * Only entries that no longer exist are dropped, and an entry under the app's own cache
     * is dropped too: a staged outside document used to register its `cache/` folder as a
     * workspace, and that folder is wiped on reinstall - the next launch then spent a slot
     * on a dead entry. The same rules apply to what was already stored, so a stale or
     * cache entry is pruned rather than preserved by the merge.
     */
    fun writePaths(context: Context, surface: String, paths: List<String>): List<String> {
        val survivors = sanitize(context, paths)

        // No folder, no write: see [fileFor]. Returns the survivors so callers keep the
        // same contract when the write was skipped.
        val file = fileFor(context, surface) ?: return survivors
        runCatching {
            file.parentFile?.mkdirs()

            // Merge instead of replace: an empty in-memory list (a session that never
            // restored, or one whose folders all failed to open) is not evidence that the
            // user closed every workspace. Overwriting the file with `paths: []` is what
            // wiped the store that should have been restored. Only [clearPaths] empties it.
            val existing = if (file.isFile) readPathsFromFile(file) else emptyList()
            val merged = (survivors + sanitize(context, existing)).distinct()

            writeQuietly(file, merged)
            return merged
        }
        return survivors
    }

    /** The set of rules a path has to pass to be stored: exists, not app cache. */
    private fun sanitize(context: Context, paths: List<String>): List<String> = paths
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinct()
        .filter { File(it).exists() }
        .filterNot { isAppCachePath(context, it) }

    /** Raw `paths` array of [file], or empty when it is absent or unreadable. */
    private fun readPathsFromFile(file: File): List<String> = runCatching {
        JSONObject(file.readText()).optJSONArray("paths")?.let { array ->
            (0 until array.length()).mapNotNull { index ->
                array.optString(index, "").trim().takeIf { it.isNotEmpty() }
            }
        }
    }.getOrNull().orEmpty()

    private fun writeQuietly(file: File, paths: List<String>) = runCatching {
        val root = JSONObject()
        root.put("schema", 1)
        root.put("updated", System.currentTimeMillis())
        val array = JSONArray()
        paths.forEach { array.put(it) }
        root.put("paths", array)
        file.writeText(root.toString(2))
    }

    /**
     * Drops entries from [surface] without touching the rest (dead folders, app cache).
     *
     * A read-modify-write of the whole file: used by the restore once it knows which of
     * the stored folders can never work again, so nothing is lost just because this
     * launch only had room/eyes for part of the list.
     */
    fun removePaths(context: Context, surface: String, remove: Collection<String>): List<String> {
        if (remove.isEmpty()) return readPaths(context, surface)
        val doomed = remove.toSet()
        val kept = readPaths(context, surface).filterNot { it in doomed }
        val file = fileFor(context, surface) ?: return kept
        writeQuietly(file, kept)
        return kept
    }

    /** True when [path] is inside this app's private or external cache directory. */
    fun isAppCachePath(context: Context, path: String): Boolean {
        if (path.isBlank()) return false
        val target = runCatching { File(path).canonicalPath }.getOrNull() ?: return false
        val caches = listOfNotNull(
            runCatching { context.cacheDir }.getOrNull(),
            runCatching { context.externalCacheDir }.getOrNull()
        )
        return caches.any { cache ->
            val root = runCatching { cache.canonicalPath }.getOrNull() ?: return@any false
            target == root || target.startsWith(root + File.separator)
        }
    }

    /** Restores [paths] but keeps only the ones that still exist on disk. */
    fun restoreExisting(paths: List<String>): List<String> =
        paths.filter { runCatching { File(it).exists() }.getOrDefault(false) }

    /** Deletes the stored list for [surface], e.g. when the user closed every workspace. */
    fun clearPaths(context: Context, surface: String) {
        val file = fileFor(context, surface) ?: return
        runCatching { file.delete() }
    }
}
