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
     * The JSON file for [surface], or null when the folder that must hold it is not
     * actually there.
     *
     * The paths only survive an uninstall because they sit in `Documents/PawnMC`, but
     * `AppStorage.dataRoot()` silently falls back to app-private storage while the
     * shared-storage grant is missing. Creating the file at such a fallback location is
     * exactly what made a reinstall open the wrong folder: the real `workspace.json` in
     * `Documents/PawnMC/workspace` stays untouched while a second, empty store appears
     * somewhere else. So nothing is read *or written* unless the folder already exists.
     */
    fun fileFor(context: Context, surface: String): File? {
        val dir = File(AppStorage.dataRoot(context), surface)
        return if (dir.isDirectory) File(dir, "$surface.json") else null
    }

    /** True when the folder of [surface] exists (and a write can land there). */
    fun isAvailable(context: Context, surface: String = "workspace"): Boolean =
        fileFor(context, surface) != null

    /** Reads the saved string list for [surface]. */
    fun readPaths(context: Context, surface: String): List<String> {
        val file = fileFor(context, surface) ?: return emptyList()
        if (!file.isFile) return emptyList()
        return runCatching {
            val root = JSONObject(file.readText())
            root.optJSONArray("paths")?.let { array ->
                (0 until array.length()).mapNotNull { index ->
                    val value = array.optString(index, "").trim()
                    value.takeIf { it.isNotEmpty() }
                }
            } ?: emptyList()
        }.getOrDefault(emptyList())
    }

    /** Writes [paths] for [surface]; paths that no longer exist are dropped. */
    fun writePaths(context: Context, surface: String, paths: List<String>): List<String> {
        val survivors = paths
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .filter { File(it).exists() }

        // No folder, no write: see [fileFor]. Returns the survivors so callers keep the
        // same contract when the write was skipped.
        val file = fileFor(context, surface) ?: return survivors
        runCatching {
            file.parentFile?.mkdirs()
            val root = JSONObject()
            root.put("schema", 1)
            root.put("updated", System.currentTimeMillis())
            val array = JSONArray()
            survivors.forEach { array.put(it) }
            root.put("paths", array)
            file.writeText(root.toString(2))
        }
        return survivors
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
