package com.rvdjv.pawnmc.apps_data.data_logging

import java.io.File

/**
 * One-time rename of a legacy SQLite database file to its `_data_<domain>.db` name.
 *
 * The log stores used to live as `app_crash_logging.db`, `compiler_logging.db` and
 * `console_logging.db`. Renaming the file on first open keeps the history an existing
 * install already collected instead of starting the new-named database empty. The
 * SQLite side files (`-wal`, `-shm`) travel with the main file when present. Runs once:
 * when the new name already exists, nothing is touched.
 */
internal fun migrateLegacyDbFile(root: File, legacyName: String, newName: String) {
    runCatching {
        val target = File(root, newName)
        val legacy = File(root, legacyName)
        if (target.exists() || !legacy.isFile) return@runCatching
        if (legacy.renameTo(target)) {
            for (suffix in listOf("-wal", "-shm")) {
                val side = File(root, legacyName + suffix)
                if (side.isFile) side.renameTo(File(root, newName + suffix))
            }
        }
    }
}
