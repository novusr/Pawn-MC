package com.rvdjv.pawnmc.apps_data.data_compiler

import android.util.Log
import com.rvdjv.pawnmc.apps_data.data_compiler.Names.CONVERTIBLE_EXTENSIONS
import com.rvdjv.pawnmc.apps_data.data_compiler.Names.BACKUP_DIR_SUFFIX
import java.io.File

/**
 * "Ignore case" filesystem conversion of a project folder.
 */
object CaseConversion {

    private val INCLUDE_DIRECTIVE_REGEX =
        Regex("""(?im)^(?![ \t]*(?://|/\*|\*))[ \t]*#include[ \t]*(?:\"([^\"]+)\"|'([^']+)'|<([^>]+)>)""")

    /** Outcome of the "Ignore case" filesystem conversion for one folder. */
    enum class ConversionStatus {
        /** The folder was backed up and converted during this call. */
        CONVERTED,

        /** The backup folder already existed, so nothing was touched. */
        ALREADY_CONVERTED,

        /** Nothing had to be converted (empty folder, or no Pawn file in it). */
        NOT_NEEDED,

        /** The conversion failed; the original folder is left untouched. */
        FAILED
    }

    data class ConversionResult(
        val status: ConversionStatus,
        val workingDir: File,
        val backupDir: File,
        val sourceFile: String,
        val renamedEntries: Int = 0,
        val rewrittenIncludes: Int = 0
    )

    /** Lowercases static includes while leaving comments and other source text untouched. */
    fun lowercaseIncludeReferences(content: String): String =
        content.lineSequence().joinToString("\n") { line ->
            val match = INCLUDE_DIRECTIVE_REGEX.matchEntire(line) ?: return@joinToString line
            val path = match.groupValues[1]
                .ifBlank { match.groupValues[2] }
                .ifBlank { match.groupValues[3] }
            if (path.isBlank()) return@joinToString line
            val prefix = line.substringBefore(path)
            val suffix = line.substringAfterLast(path)
            "$prefix${path.lowercase()}$suffix"
        }

    /**
     * Rewrites only the include paths that point at entries actually renamed
     * ([renames]: old name -> lowercase new name). Includes that reference files outside
     * the converted folder stay exactly as the user wrote them.
     */
    fun lowercaseRenamedIncludeReferences(content: String, renames: Map<String, String>): String =
        content.lineSequence().joinToString("\n") { line ->
            val match = INCLUDE_DIRECTIVE_REGEX.matchEntire(line) ?: return@joinToString line
            val path = match.groupValues[1]
                .ifBlank { match.groupValues[2] }
                .ifBlank { match.groupValues[3] }
            if (path.isBlank()) return@joinToString line
            val newPath = path.split('/', '\\').joinToString(
                if (path.contains('\\')) "\\" else "/"
            ) { segment ->
                val renamed = renames.entries.firstOrNull {
                    it.key.equals(segment, ignoreCase = true) && it.key != it.value
                }
                renamed?.value ?: segment
            }
            if (newPath == path) return@joinToString line
            val prefix = line.substringBefore(path)
            val suffix = line.substringAfterLast(path)
            "$prefix$newPath$suffix"
        }

    /** Folder that receives the untouched copy of [workingDir]. */
    fun backupDirFor(workingDir: File): File {
        val n_parent = workingDir.parentFile ?: return workingDir
        return File(n_parent, "${workingDir.name}$BACKUP_DIR_SUFFIX")
    }

    /**
     * Makes sure the backup of [workingDir] exists, without ever replacing it.
     *
     * The backup is the untouched copy taken once, before the lowercase rename; a backup
     * already on disk is the original snapshot and is kept as it is (the old behaviour
     * overwrote it with the already-lowercased folder on every compile, turning the
     * backup into a duplicate of the renamed tree). Only a missing backup is created.
     */
    fun refreshBackupForCompile(workingDir: File): Boolean {
        if (!workingDir.isDirectory) return false
        val backup = backupDirFor(workingDir)
        if (backup.isDirectory) return true
        val parent = backup.parentFile ?: return false
        val suffix = System.nanoTime().toString()
        val staging = File(parent, ".${backup.name}.staging-$suffix")

        return try {
            copyDirectoryRecursively(workingDir, staging)
            if (backup.exists()) {
                // Another snapshot appeared meanwhile: keep it, drop ours.
                staging.deleteRecursively()
                return true
            }
            if (!staging.renameTo(backup)) {
                staging.deleteRecursively()
                return false
            }
            true
        } catch (e: Exception) {
            staging.deleteRecursively()
            Log.e("Compiler", "Could not create backup for ${workingDir.absolutePath}", e)
            false
        }
    }

    /** True when [workingDir] still has to be converted. */
    fun needsConversion(workingDir: File, rememberedBackupDir: String? = null): Boolean {
        val n_backup = backupDirFor(workingDir)
        if (n_backup.isDirectory) return false
        if (!hasConvertibleEntry(workingDir)) return false
        // The stored key alone is not enough: the backup must still be on disk.
        if (!rememberedBackupDir.isNullOrBlank()) {
            val n_remembered = File(rememberedBackupDir)
            if (n_remembered.absolutePath != n_backup.absolutePath && n_remembered.isDirectory) return false
        }
        return true
    }

    /** Backs up the folder of the browsed file and lowercases it in place. */
    fun convertFolderToLowerCase(
        selectedFilePath: String,
        rememberedBackupDir: String? = null
    ): ConversionResult {
        val n_source = File(selectedFilePath)
        if (!n_source.isFile) {
            val n_backupDir = n_source.parentFile
            return ConversionResult(
                status = ConversionStatus.FAILED,
                workingDir = n_backupDir ?: File("."),
                backupDir = n_backupDir?.let { backupDirFor(it) } ?: File("."),
                sourceFile = selectedFilePath
            )
        }

        val n_working = n_source.parentFile
            ?: return ConversionResult(
                status = ConversionStatus.FAILED,
                workingDir = File("."),
                backupDir = File("."),
                sourceFile = selectedFilePath
            )
        val n_backup = backupDirFor(n_working)
        val n_sourceInWorking = findFileIgnoreCase(n_working, n_source.name) ?: n_source

        if (!needsConversion(n_working, rememberedBackupDir)) {
            val n_alreadyConverted = n_backup.isDirectory
            return ConversionResult(
                status = if (n_alreadyConverted) {
                    ConversionStatus.ALREADY_CONVERTED
                } else {
                    ConversionStatus.NOT_NEEDED
                },
                workingDir = n_working,
                backupDir = n_backup,
                sourceFile = n_sourceInWorking.absolutePath
            )
        }

        return try {
            copyDirectoryRecursively(n_working, n_backup)

            val n_renamed = lowercaseEntryNames(n_working, n_sourceInWorking.name)
            val n_rewritten = rewriteIncludesInProject(n_working, n_renamed.renames)

            ConversionResult(
                status = ConversionStatus.CONVERTED,
                workingDir = n_working,
                backupDir = n_backup,
                sourceFile = findFileIgnoreCase(n_working, n_sourceInWorking.name)?.absolutePath
                    ?: File(n_working, n_sourceInWorking.name).absolutePath,
                renamedEntries = n_renamed.count,
                rewrittenIncludes = n_rewritten
            )
        } catch (e: Exception) {
            Log.e("Compiler", "Ignore-case conversion failed for ${n_working.absolutePath}", e)
            ConversionResult(
                status = ConversionStatus.FAILED,
                workingDir = n_working,
                backupDir = n_backup,
                sourceFile = n_source.absolutePath
            )
        }
    }

    private fun hasConvertibleEntry(workingDir: File): Boolean {
        if (!workingDir.isDirectory) return false
        val entries = workingDir.walkTopDown().filter { it != workingDir }.toList()
        val hasSource = entries.any { it.isFile && isConvertibleSource(it) }
        if (!hasSource) return false
        val hasMixedCaseEntry = entries.any { it.name != it.name.lowercase() }
        val hasMixedCaseInclude = entries.asSequence()
            .filter { it.isFile && isConvertibleSource(it) }
            .any { file ->
                runCatching {
                    val content = file.readText()
                    lowercaseIncludeReferences(content) != content
                }.getOrDefault(false)
            }
        return hasMixedCaseEntry || hasMixedCaseInclude
    }

    private fun isConvertibleSource(file: File): Boolean =
        file.extension.lowercase() in CONVERTIBLE_EXTENSIONS

    /** Finds a file inside [dir] whose name matches [name] ignoring case. */
    fun findFileIgnoreCase(dir: File, name: String): File? =
        dir.walkTopDown().firstOrNull { it.isFile && it.name.equals(name, ignoreCase = true) }

    /**
     * Renames every entry of [rootDir] to lowercase, except the file called
     * [keepName], which is the file the user selected and must stay resolvable by
     * the exact name that is shown in the UI.
     *
     * Returns the renamed-entry count and the old-name -> lowercase-name map used by
     * the include rewrite (only includes pointing at a renamed entry get rewritten).
     */
    private data class RenameSummary(val count: Int, val renames: Map<String, String>)

    private fun lowercaseEntryNames(rootDir: File, keepName: String): RenameSummary {
        // Files first, then folders from the deepest level up, so a folder is only
        // renamed once its contents have been moved out of the way.
        val n_files = rootDir.walkTopDown().filter { it.isFile }.toList()
        val n_dirs = rootDir.walkTopDown().filter { it.isDirectory }
            .sortedByDescending { it.path.count { ch -> ch == File.separatorChar } }
            .toList()

        var n_renamed = 0
        val renames = linkedMapOf<String, String>()
        n_files.forEach { file ->
            if (file.name.equals(keepName, ignoreCase = true)) return@forEach
            val oldName = file.name
            if (renameToLowercase(file)) {
                n_renamed++
                renames[oldName] = oldName.lowercase()
            }
        }
        n_dirs.forEach { dir ->
            if (dir.absolutePath == rootDir.absolutePath) return@forEach
            val oldName = dir.name
            if (renameToLowercase(dir)) {
                n_renamed++
                renames[oldName] = oldName.lowercase()
            }
        }
        return RenameSummary(n_renamed, renames)
    }

    /**
     * Renames a single entry to its lowercase form.
     *
     * The entry is first moved to a temporary name so a case-only rename cannot be
     * mistaken for a no-op, and a name that is already taken gains a numeric
     * suffix instead of overwriting the other entry.
     */
    private fun renameToLowercase(entry: File): Boolean {
        val n_lower = entry.name.lowercase()
        if (n_lower == entry.name) return false

        val n_parent = entry.parentFile ?: return false
        val n_temporary = File(n_parent, ".rename_${System.nanoTime()}_${entry.name.take(8)}")
        if (!entry.renameTo(n_temporary)) return false

        val n_target = uniqueTarget(n_parent, n_lower)
        if (!n_temporary.renameTo(n_target)) {
            // Put the original name back rather than losing the file.
            n_temporary.renameTo(entry)
            return false
        }
        return true
    }

    /** Appends ` (n)` before the extension until the name is free. */
    private fun uniqueTarget(parent: File, lowerName: String): File {
        var n_candidate = File(parent, lowerName)
        if (!n_candidate.exists()) return n_candidate

        val n_base = lowerName.substringBeforeLast('.', lowerName)
        val n_ext = lowerName.substringAfterLast('.', "")
        var n_index = 2
        while (n_candidate.exists()) {
            val n_name = if (n_ext.isEmpty()) "$n_base ($n_index)" else "$n_base ($n_index).$n_ext"
            n_candidate = File(parent, n_name)
            n_index++
        }
        return n_candidate
    }

    /** Lowercases the include references of every Pawn source inside [rootDir], only for renamed entries. */
    private fun rewriteIncludesInProject(rootDir: File, renames: Map<String, String>): Int {
        var n_rewrittenFiles = 0
        rootDir.walkTopDown().filter { it.isFile }.forEach { file ->
            if (!isConvertibleSource(file)) return@forEach

            val n_content = file.readText()
            val n_rewritten = lowercaseRenamedIncludeReferences(n_content, renames)
            if (n_rewritten != n_content) {
                file.writeText(n_rewritten)
                n_rewrittenFiles++
            }
        }
        return n_rewrittenFiles
    }

    private fun copyDirectoryRecursively(source: File, target: File) {
        if (!source.exists()) return
        target.mkdirs()
        source.listFiles()?.forEach { child ->
            val destination = File(target, child.name)
            if (child.isDirectory) {
                copyDirectoryRecursively(child, destination)
            } else {
                child.copyTo(destination, overwrite = true)
            }
        }
    }
}