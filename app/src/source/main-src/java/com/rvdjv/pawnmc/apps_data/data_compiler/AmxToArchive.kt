package com.rvdjv.pawnmc.apps_data.data_compiler

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Turns a compiled .amx output into a ZIP archive (".amx → .zip") and saves it.
 */
internal object AmxToArchive {
    /**
     * Minimum size an acceptable `.amx` must have to be offered for the archive
     * flow. A tiny file is a failed or bogus output, never a real script.
     */
    const val MIN_ARCHIVE_BYTES = 4L * 1024L * 1024L

    /**
     * Largest `.amx` that a failed compile leaves behind and that is still deleted:
     * a failed compile must not leave a usable-looking output, and a 0-byte or small
     * remnant (under 2 KB) written before the error is forced away.
     */
    const val FAILED_OUTPUT_REMNANT_BYTES = 2L * 1024L

    /**
     * Deletes a `.amx` left behind by a failed compile when it is smaller than
     * [FAILED_OUTPUT_REMNANT_BYTES]. Returns true when a file was removed.
     */
    fun discardFailedOutput(sourcePath: String, options: List<String>): Boolean {
        val output = outputFileFor(sourcePath, options)
        if (!output.isFile) return false
        if (output.length() >= FAILED_OUTPUT_REMNANT_BYTES) return false
        return runCatching { output.delete() }.getOrDefault(false)
    }

    /**
     * True when [file] is a valid `.amx` and large enough to be offered for the
     * archive flow (at least [MIN_ARCHIVE_BYTES]).
     */
    fun isArchiveableOutput(file: File): Boolean =
        isValidOutput(file) && file.length() >= MIN_ARCHIVE_BYTES

    fun outputFileFor(sourcePath: String, options: List<String>): File {
        val source = File(sourcePath).absoluteFile
        val outputPath = explicitOutputPath(options)
            ?: "${source.nameWithoutExtension}.amx"
        val normalizedOutputPath = if (File(outputPath).extension.isBlank()) {
            "$outputPath.amx"
        } else {
            outputPath
        }
        val output = File(normalizedOutputPath)
        return if (output.isAbsolute) output else File(source.parentFile ?: File("."), normalizedOutputPath)
    }

    fun isValidOutput(file: File): Boolean =
        file.isFile && file.extension.equals("amx", ignoreCase = true) && file.length() > 0L

    fun createZip(amxFile: File, cacheDir: File): File {
        if (!isValidOutput(amxFile)) {
            throw IOException("The compiled .amx output is missing or empty.")
        }

        val workDir = File(cacheDir, "amx-archive-${System.nanoTime()}")
        if (!workDir.mkdirs() && !workDir.isDirectory) {
            throw IOException("Could not create temporary .amx archive directory.")
        }
        val archive = File(workDir, "${amxFile.name}.zip")
        val staged = File(workDir, ".${archive.name}.tmp")
        val sourceLength = amxFile.length()

        try {
            var copied = 0L
            ZipOutputStream(FileOutputStream(staged).buffered()).use { zip ->
                zip.putNextEntry(ZipEntry(amxFile.name))
                FileInputStream(amxFile).buffered().use { input ->
                    copied = input.copyTo(zip)
                }
                zip.closeEntry()
            }
            if (copied != sourceLength || !isValidOutput(amxFile)) {
                throw IOException("The .amx output changed while the archive was being created.")
            }
            if (staged.length() <= 0L || !staged.renameTo(archive)) {
                throw IOException("Could not finish the .amx archive.")
            }
            return archive
        } catch (failure: Exception) {
            listOf(staged, archive).forEach { partial ->
                if (partial.exists() && !partial.delete()) {
                    failure.addSuppressed(IOException("Could not remove incomplete archive ${partial.name}."))
                }
            }
            if (workDir.exists() && !workDir.delete()) {
                failure.addSuppressed(IOException("Could not remove temporary archive directory."))
            }
            throw failure
        }
    }

    fun saveToFolder(context: Context, archive: File, treeUri: Uri): Uri {
        val resolver = context.contentResolver
        val treeDocumentUri = DocumentsContract.buildDocumentUriUsingTree(
            treeUri,
            DocumentsContract.getTreeDocumentId(treeUri)
        )
        val destination = DocumentsContract.createDocument(
            resolver,
            treeDocumentUri,
            "application/zip",
            archive.name
        ) ?: throw IOException("The selected folder could not create the ZIP archive.")

        try {
            val output = resolver.openOutputStream(destination, "w")
                ?: throw IOException("Could not open the selected destination.")
            val copied = output.use { rawOutput ->
                rawOutput.buffered().use { bufferedOutput ->
                    FileInputStream(archive).buffered().use { input ->
                        input.copyTo(bufferedOutput)
                    }
                }
            }
            if (copied != archive.length()) {
                throw IOException("The ZIP archive was not completely copied.")
            }
            return destination
        } catch (failure: Exception) {
            try {
                if (!DocumentsContract.deleteDocument(resolver, destination)) {
                    throw IOException("Could not remove the incomplete destination archive.")
                }
            } catch (cleanupFailure: Exception) {
                failure.addSuppressed(cleanupFailure)
            }
            throw failure
        }
    }

    fun deleteTemporaryZip(archive: File) {
        val workDir = archive.parentFile
            ?: throw IOException("Temporary archive has no parent directory.")
        if (!workDir.name.startsWith("amx-archive-")) {
            throw IOException("Refusing to remove an unexpected archive directory.")
        }
        if (archive.exists() && !archive.delete()) {
            throw IOException("Could not remove temporary archive ${archive.name}.")
        }
        if (workDir.exists() && !workDir.delete()) {
            throw IOException("Could not remove temporary archive directory.")
        }
    }

    private fun explicitOutputPath(options: List<String>): String? {
        var index = 0
        while (index < options.size) {
            val option = options[index]
            val value = when {
                option == "-o" -> options.getOrNull(index + 1).also { index++ }
                option.startsWith("-o=") -> option.substring(3)
                option.startsWith("-o") && option.length > 2 -> option.substring(2)
                else -> null
            }?.trim()?.removeSurrounding("\"")?.removeSurrounding("'")

            if (!value.isNullOrBlank()) return value
            index++
        }
        return null
    }
}
