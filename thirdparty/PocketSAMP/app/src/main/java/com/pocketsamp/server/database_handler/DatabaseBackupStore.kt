package com.pocketsamp.server.database_handler

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter

/**
 * The "always-on" SQL backup kept in `Documents/PawnMC/storage/database/`.
 *
 * Every portal `import` replaces this single `.sql` file, so the last imported
 * database is always recoverable even after the app restarts. On startup the
 * file is imported again automatically, and the portal announces it is ready.
 */
object DatabaseBackupStore {

    /** Name of the single rolling backup file in the database folder. */
    const val FILE_NAME = "pocketsamp_backup.sql"

    /** `Documents/PawnMC/storage/database/` under [documentsPawnMcDir]. */
    fun databaseFolder(documentsPawnMcDir: File): File =
        File(File(documentsPawnMcDir, "storage"), "database")

    /** The rolling backup file inside [documentsPawnMcDir]/storage/database. */
    fun backupFile(documentsPawnMcDir: File): File =
        File(databaseFolder(documentsPawnMcDir), FILE_NAME)

    /** True when the rolling backup exists and is non-empty. */
    fun hasBackup(documentsPawnMcDir: File): Boolean =
        backupFile(documentsPawnMcDir).let { it.isFile && it.length() > 0L }

    /** Deletes the rolling backup; returns true when it no longer exists. */
    fun deleteBackup(documentsPawnMcDir: File): Boolean {
        val file = backupFile(documentsPawnMcDir)
        return !file.exists() || file.delete()
    }

    /**
     * Exports [database] (or every user database when [database] is null) from
     * [manager] into the rolling backup file, replacing any previous backup.
     *
     * Written to a temporary file first and renamed over the destination so a
     * failed export never destroys the previous backup.
     */
    suspend fun backup(
        documentsPawnMcDir: File,
        manager: DatabaseManager,
        database: String?
    ): Pair<Boolean, String> {
        val folder = databaseFolder(documentsPawnMcDir)
        if (!folder.isDirectory && !folder.mkdirs()) {
            return false to "Could not create the backup folder: ${folder.absolutePath}"
        }
        val target = backupFile(documentsPawnMcDir)
        val temp = File(folder, "$FILE_NAME.part")
        val options = if (database.isNullOrBlank()) {
            SqlExporter.Options(includeData = true, allDatabases = true)
        } else {
            SqlExporter.Options(includeData = true, allDatabases = false)
        }
        return try {
            FileOutputStream(temp).use { out ->
                val writer = OutputStreamWriter(out, Charsets.UTF_8)
                val (ok, message) = manager.exportSql(database, options, writer)
                writer.flush()
                if (!ok) {
                    temp.delete()
                    return false to message
                }
            }
            if (target.exists() && !target.delete()) {
                temp.delete()
                return false to "Could not replace the previous backup: ${target.absolutePath}"
            }
            if (!temp.renameTo(target)) {
                try {
                    temp.copyTo(target, overwrite = true)
                    temp.delete()
                } catch (copyError: Throwable) {
                    temp.delete()
                    return false to "Could not write the backup: ${target.absolutePath} (${copyError.message ?: copyError.javaClass.simpleName})"
                }
            }
            true to "Backup saved to ${target.absolutePath}"
        } catch (e: Throwable) {
            temp.delete()
            false to (e.message ?: "Backup failed")
        }
    }

    /**
     * Copies an imported `.sql` file into the rolling backup location (overwriting
     * the previous backup). Used after a successful portal `import`.
     */
    fun replaceBackupFrom(documentsPawnMcDir: File, source: File): Boolean {
        val folder = databaseFolder(documentsPawnMcDir)
        if (!folder.isDirectory && !folder.mkdirs()) return false
        val target = backupFile(documentsPawnMcDir)
        return try {
            source.copyTo(target, overwrite = true)
            true
        } catch (e: Throwable) {
            false
        }
    }

    /**
     * Streams the rolling backup file from [documentsPawnMcDir] into
     * [onReader] via [DatabaseManager.importSql].
     */
    suspend fun restore(
        documentsPawnMcDir: File,
        manager: DatabaseManager,
        database: String?,
        onEvent: (DatabaseOperationEvent) -> Unit = {}
    ): Pair<Boolean, String> {
        val file = backupFile(documentsPawnMcDir)
        if (!file.isFile || file.length() == 0L) {
            return false to "No backup found at ${file.absolutePath}"
        }
        return try {
            FileInputStream(file).use { input ->
                InputStreamReader(input, Charsets.UTF_8).use { reader ->
                    manager.importSql(database, reader, onEvent)
                }
            }
        } catch (e: Throwable) {
            false to (e.message ?: "Restore failed")
        }
    }

    /**
     * Restores the rolling backup when it exists, so the last imported database
     * is loaded again after a restart without the user typing `import`.
     *
     * @return null when there is no backup to restore, otherwise the outcome.
     */
    suspend fun restoreOnStartup(
        documentsPawnMcDir: File,
        manager: DatabaseManager,
        onEvent: (DatabaseOperationEvent) -> Unit = {}
    ): Pair<Boolean, String>? {
        if (!hasBackup(documentsPawnMcDir)) return null
        return restore(documentsPawnMcDir, manager, database = null, onEvent = onEvent)
    }
}