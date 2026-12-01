package com.pocketsamp.server.user_interface.screens

import android.os.Build
import androidx.annotation.RequiresApi
import java.io.File
import java.io.IOException
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files

internal class FileRenameConflictException(path: String, cause: Throwable? = null) :
    IOException("An item already exists at $path.", cause)

internal class FileRenamePermissionException(path: String, cause: Throwable? = null) :
    IOException("The parent directory is not writable: $path.", cause)

internal class FileRenameOutsideRootException(path: String) :
    IOException("The rename would leave the selected server folder: $path.")

internal class FileRenameSourceMissingException(path: String) :
    IOException("The search result no longer exists: $path.")

internal class InvalidReplacementNameException(name: String) :
    IOException("The replacement creates an invalid name: $name.")

internal fun replaceSearchResultNames(
    root: File,
    hits: List<FileSearchHit>,
    search: String,
    replacement: String
): Int {
    val needle = search.trim()
    if (needle.isEmpty()) return 0
    val safeRoot = root.canonicalFile
    val planned = hits.mapNotNull { hit ->
        val source = hit.file.absoluteFile
        if (!source.exists()) throw FileRenameSourceMissingException(source.absolutePath)
        if (!isWithin(safeRoot, source.canonicalFile)) {
            throw FileRenameOutsideRootException(source.absolutePath)
        }

        val newName = Regex(Regex.escape(needle), RegexOption.IGNORE_CASE)
            .replace(source.name) { replacement }
        if (newName == source.name) return@mapNotNull null
        if (!isSafeName(newName)) throw InvalidReplacementNameException(newName)

        val parent = source.parentFile
            ?: throw IOException("The source has no parent directory: ${source.absolutePath}")
        if (!parent.isDirectory) throw FileRenameSourceMissingException(parent.absolutePath)
        if (!parent.canWrite()) throw FileRenamePermissionException(parent.absolutePath)
        if (!isWithin(safeRoot, parent.canonicalFile)) {
            throw FileRenameOutsideRootException(parent.absolutePath)
        }

        val destination = File(parent, newName)
        if (!isWithin(safeRoot, destination.canonicalFile)) {
            throw FileRenameOutsideRootException(destination.absolutePath)
        }
        if (entryExists(destination)) {
            throw FileRenameConflictException(destination.absolutePath)
        }

        PlannedRename(source, destination, hit.relativePath.count { it == '/' })
    }.sortedByDescending { it.depth }

    val destinations = mutableSetOf<String>()
    planned.forEach { rename ->
        if (!destinations.add(rename.destination.canonicalPath)) {
            throw FileRenameConflictException(rename.destination.absolutePath)
        }
    }

    val completed = mutableListOf<PlannedRename>()
    try {
        planned.forEach { rename ->
            if (!rename.source.exists()) {
                throw FileRenameSourceMissingException(rename.source.absolutePath)
            }
            val parent = rename.source.parentFile
                ?: throw IOException("The source has no parent directory: ${rename.source.absolutePath}")
            if (!parent.canWrite()) {
                throw FileRenamePermissionException(parent.absolutePath)
            }
            moveWithoutReplacing(rename.source, rename.destination)
            completed += rename
        }
    } catch (failure: Exception) {
        val rollbackFailures = mutableListOf<Exception>()
        completed.asReversed().forEach { rename ->
            try {
                if (entryExists(rename.source)) {
                    throw FileRenameConflictException(rename.source.absolutePath)
                }
                moveWithoutReplacing(rename.destination, rename.source)
            } catch (rollbackFailure: Exception) {
                rollbackFailures += rollbackFailure
            }
        }
        if (rollbackFailures.isNotEmpty()) {
            val rollbackDetail = rollbackFailures.joinToString("; ") { it.message.orEmpty() }
            val transactionFailure = IOException(
                "Rename failed: ${failure.message.orEmpty()} Rollback was incomplete: $rollbackDetail",
                failure
            )
            rollbackFailures.forEach(transactionFailure::addSuppressed)
            throw transactionFailure
        }
        throw failure
    }
    return completed.size
}

private data class PlannedRename(
    val source: File,
    val destination: File,
    val depth: Int
)

private val renameLock = Any()

private fun moveWithoutReplacing(source: File, destination: File) {
    synchronized(renameLock) {
        if (entryExists(destination)) {
            throw FileRenameConflictException(destination.absolutePath)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            moveWithNio(source, destination)
        } else if (!source.renameTo(destination)) {
            if (entryExists(destination)) {
                throw FileRenameConflictException(destination.absolutePath)
            }
            val parent = source.parentFile
                ?: throw IOException("The source has no parent directory: ${source.absolutePath}")
            if (!parent.canWrite()) {
                throw FileRenamePermissionException(parent.absolutePath)
            }
            throw IOException("Android could not rename ${source.absolutePath} to ${destination.absolutePath}.")
        }
    }
}

@RequiresApi(Build.VERSION_CODES.O)
private fun moveWithNio(source: File, destination: File) {
    try {
        Files.move(source.toPath(), destination.toPath())
    } catch (error: FileAlreadyExistsException) {
        throw FileRenameConflictException(destination.absolutePath, error)
    } catch (error: SecurityException) {
        val parent = source.parentFile?.absolutePath ?: source.absolutePath
        throw FileRenamePermissionException(parent, error)
    }
}

private fun entryExists(file: File): Boolean =
    file.exists() || file.parentFile?.list()?.contains(file.name) == true
