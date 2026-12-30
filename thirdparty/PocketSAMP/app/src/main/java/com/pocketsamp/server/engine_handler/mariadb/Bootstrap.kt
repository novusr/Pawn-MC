package com.pocketsamp.server.engine_handler.mariadb

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import java.io.File
import java.io.IOException
import java.io.Writer

internal data class BootstrapRunResult(
    val exitCode: Int?,
    val ioError: IOException? = null
) {
    val succeeded: Boolean
        get() = exitCode == 0 && ioError == null
}

internal enum class MariaDbDataState {
    FRESH,
    EXISTING,
    INCOMPLETE
}

internal fun classifyMariaDbDataState(
    systemDatabasePresent: Boolean,
    markerPresent: Boolean,
    existingVersionMatchesBundle: Boolean,
    dataDirectoryHasContents: Boolean = false
): MariaDbDataState = when {
    !systemDatabasePresent && !markerPresent && !dataDirectoryHasContents -> MariaDbDataState.FRESH
    systemDatabasePresent && existingVersionMatchesBundle -> MariaDbDataState.EXISTING
    else -> MariaDbDataState.INCOMPLETE
}

internal fun isRecoverableMariaDbBootstrapFailure(logText: String): Boolean {
    val normalized = logText.lowercase()
    return normalized.contains("1046") && normalized.contains("no database selected")
}

internal data class BootstrapPromotionResult(
    val promoted: Boolean,
    val preservedDataBackup: File? = null,
    val failureReason: String? = null
)

internal fun clearBootstrapStagingDirectory(stagingDirectory: File): Boolean =
    !stagingDirectory.exists() || stagingDirectory.deleteRecursively()

internal fun mariaDbBootstrapSqlFiles(installedDirectory: File): List<File> = listOf(
    "mariadb_system_tables.sql",
    "mariadb_performance_tables.sql",
    "mariadb_system_tables_data.sql",
    "fill_help_tables.sql",
    "maria_add_gis_sp_bootstrap.sql",
    "mariadb_sys_schema.sql",
    "mariadb_test_db.sql"
).map { name -> File(installedDirectory, "share/mariadb/$name") }

internal fun promoteBootstrapDataDirectory(
    stagingDirectory: File,
    dataDirectory: File,
    preserveExistingData: Boolean
): BootstrapPromotionResult {
    if (!stagingDirectory.isDirectory) {
        return BootstrapPromotionResult(false, failureReason = "Staged database directory is missing")
    }

    val parent = dataDirectory.parentFile
        ?: return BootstrapPromotionResult(false, failureReason = "Database directory has no parent")
    var backup: File? = null

    if (dataDirectory.exists()) {
        if (preserveExistingData) {
            backup = File(
                parent,
                "${dataDirectory.name}.failed-${System.currentTimeMillis()}-${System.nanoTime()}"
            )
            if (!dataDirectory.renameTo(backup)) {
                return BootstrapPromotionResult(false, failureReason = "Could not preserve existing database files")
            }
        } else {
            if (!dataDirectory.isDirectory) {
                return BootstrapPromotionResult(false, failureReason = "Existing database path is not a directory")
            }
            if (dataDirectory.listFiles()?.isNotEmpty() == true) {
                return BootstrapPromotionResult(false, failureReason = "Refusing to replace non-empty database files")
            }
            if (!dataDirectory.delete()) {
                return BootstrapPromotionResult(false, failureReason = "Could not replace the empty database directory")
            }
        }
    }

    if (!stagingDirectory.renameTo(dataDirectory)) {
        val restored = backup == null || backup.renameTo(dataDirectory)
        val restoreReason = if (restored) "" else "; prior data preserved at ${backup?.absolutePath}"
        return BootstrapPromotionResult(
            false,
            preservedDataBackup = backup?.takeIf { !restored },
            failureReason = "Could not activate staged database directory$restoreReason"
        )
    }

    return BootstrapPromotionResult(promoted = true, preservedDataBackup = backup)
}

internal fun writeBootstrapSql(writer: Writer, sqlFiles: List<File>) {
    writer.append("CREATE DATABASE IF NOT EXISTS mysql;\n")
    writer.append("USE mysql;\n")
    writer.append("SET @auth_root_socket=NULL;\n\n")
    sqlFiles.forEach { sqlFile ->
        sqlFile.bufferedReader(Charsets.UTF_8).use { reader -> reader.copyTo(writer) }
        writer.append('\n')
    }
}

internal suspend fun runBootstrapProcess(
    startProcess: () -> Process,
    sqlFiles: List<File>,
    onProcessStarted: (Process) -> Unit = {},
    onProcessFinished: (Process) -> Unit = {}
): BootstrapRunResult {
    val process = try {
        startProcess()
    } catch (error: IOException) {
        return BootstrapRunResult(exitCode = null, ioError = error)
    }

    onProcessStarted(process)
    try {
        try {
            process.outputStream.bufferedWriter(Charsets.UTF_8).use { writer ->
                writeBootstrapSql(writer, sqlFiles)
            }
        } catch (error: IOException) {
            process.destroy()
            val exitCode = runInterruptible(Dispatchers.IO) { process.waitFor() }
            return BootstrapRunResult(exitCode = exitCode, ioError = error)
        }

        return BootstrapRunResult(
            exitCode = runInterruptible(Dispatchers.IO) { process.waitFor() }
        )
    } finally {
        if (process.isAlive) process.destroy()
        onProcessFinished(process)
    }
}
