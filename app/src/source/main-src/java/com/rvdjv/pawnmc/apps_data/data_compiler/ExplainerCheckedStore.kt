package com.rvdjv.pawnmc.apps_data.data_compiler

import android.content.Context
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

/**
 * Remembers the files the post-compile bracket scan has already checked.
 *
 * Stored as `Documents/PawnMC/compiler/explainer_checked.json` (same folder as
 * `injector_data.json`). A file listed here is skipped by later compiles; the
 * list is replaced by the next compile's scan so fresh workspace files are
 * checked again instead of being stuck forever.
 */
object ExplainerCheckedStore {

    private const val FILE_NAME = "explainer_checked.json"

    data class Entry(val name: String, val path: String)

    private val lock = Any()

    fun fileFor(context: Context?): File {
        val root = context?.let { candidate ->
            runCatching {
                com.rvdjv.pawnmc.apps_data.data_config.AppStorage.dataRoot(candidate)
            }.getOrNull()
        } ?: context?.getExternalFilesDir(null) ?: context?.filesDir ?: File(".")
        return File(File(root, "compiler"), FILE_NAME)
    }

    fun load(file: File): List<Entry> {
        val result = mutableListOf<Entry>()
        val json = runCatching {
            if (!file.isFile) return result
            JSONArray(file.readText())
        }.getOrNull() ?: return result
        for (i in 0 until json.length()) {
            val row = json.optJSONObject(i) ?: continue
            val path = row.optString("path")
            if (path.isBlank()) continue
            result += Entry(name = row.optString("name").ifBlank { File(path).name }, path = path)
        }
        return result
    }

    fun save(file: File, entries: List<Entry>) {
        val json = JSONArray()
        for (entry in entries) {
            json.put(JSONObject().put("name", entry.name).put("path", entry.path))
        }
        synchronized(lock) {
            file.parentFile?.let { parent ->
                if (!parent.isDirectory && !parent.mkdirs()) return
            }
            runCatching { file.writeText(json.toString(2)) }
        }
    }

    /** Paths already checked by a previous compile. */
    fun checkedPaths(context: Context?): Set<String> =
        load(fileFor(context)).map { it.path }.toSet()

    /** Replaces the checked list with [entries]. */
    fun replace(context: Context?, entries: List<Entry>) {
        save(fileFor(context), entries)
    }
}
