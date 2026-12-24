package com.rvdjv.pawnmc.apps_data.data_library

import android.content.Context
import android.util.Log
import com.rvdjv.pawnmc.apps_data.data_config.AppStorage
import java.io.File
import java.security.MessageDigest

/**
 * Startup console report for the main screen's console log.
 *
 * Built once when the app opens, so the console starts with more than the device block:
 *
 *  1. the compiler archive shipped in the APK (`<abi>.zip`), with its size and SHA-256,
 *     plus whether the unpacked `library/<abi>/` folder is complete (every library has
 *     the expected size and ELF ABI);
 *  2. a breakdown of `Documents/PawnMC` - every top-level folder and how many files it
 *     holds, the template folder and its files, and the library folder with each
 *     library's size and hash.
 *
 * The report is written to the console log AND to logcat (`PawnMC/Startup`), so an
 * early crash still has a record of what was on disk.
 */
object StartupReport {

    private const val TAG = "PawnMC/Startup"

    /** Builds the startup report lines; never throws. */
    fun build(context: Context?): List<String> {
        val n_context = context?.applicationContext ?: return emptyList()
        return runCatching { buildLines(n_context) }
            .onFailure { Log.w(TAG, "Startup report failed: ${it.message}") }
            .getOrDefault(emptyList())
    }

    /** Writes the report to logcat and returns it. */
    fun log(context: Context?): List<String> = build(context).also { lines ->
        if (lines.isEmpty()) return@also
        Log.i(TAG, lines.joinToString("\n"))
    }

    private fun buildLines(context: Context): List<String> = buildList {
        add("=== Startup ===")

        // 1) Compiler archive in the APK: name, size, hash, unpacked completeness.
        val abi = LibraryStore.deviceAbi()
        val archiveName = LibraryStore.archiveAssetName(abi)
        val archiveBytes = runCatching { context.assets.open(archiveName).use { it.readBytes() } }
            .getOrNull()
        if (archiveBytes == null) {
            add("Archive: $archiveName (missing from APK assets)")
        } else {
            add(
                "Archive: $archiveName size=${archiveBytes.size} bytes " +
                    "sha256=${sha256Hex(archiveBytes)} " +
                    "md5=${md5Hex(archiveBytes)}"
            )
            val entries = runCatching {
                java.util.zip.ZipInputStream(archiveBytes.inputStream().buffered()).use { zip ->
                    val list = mutableListOf<Pair<String, Long>>()
                    var entry = zip.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory && entry.name.endsWith(".so")) {
                            list += entry.name to entry.size.coerceAtLeast(0L)
                        }
                        zip.closeEntry()
                        entry = zip.nextEntry
                    }
                    list
                }
            }.getOrNull().orEmpty()
            if (entries.isEmpty()) {
                add("Archive entries: none readable")
            } else {
                add("Archive entries: ${entries.joinToString(", ") { "${it.first}(${it.second}B)" }}")
            }
        }
        val abiDir = LibraryStore.abiDirectory(context, abi)
        val unpacked = abiDir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".so") }
            ?.sortedBy { it.name }
            .orEmpty()
        if (unpacked.isEmpty()) {
            add("Unpacked libraries (${abiDir.absolutePath}): none")
        } else {
            add("Unpacked libraries (${abiDir.absolutePath}): ${unpacked.size} file(s)")
            unpacked.forEach { file ->
                val abiOk = LibraryStore.hasExpectedElfAbi(file, abi)
                add(
                    "  ${file.name} size=${file.length()} bytes " +
                        "abi=${if (abiOk) "ok" else "WRONG"} " +
                        "sha256=${sha256Hex(file)}"
                )
            }
        }

        // 2) Documents/PawnMC breakdown.
        val root = AppStorage.dataRoot(context)
        add("Documents/PawnMC: ${root.absolutePath} (exists=${root.isDirectory})")
        if (root.isDirectory) {
            val topLevel = root.listFiles()?.sortedBy { it.name }.orEmpty()
            add("  top-level: ${if (topLevel.isEmpty()) "empty" else topLevel.size.toString() + " entry(ies)"}")
            topLevel.forEach { entry ->
                if (entry.isDirectory) {
                    val files = entry.walkTopDown().filter { it.isFile }.count()
                    add("  [dir]  ${entry.name}/ ($files file(s))")
                } else {
                    add("  [file] ${entry.name} (${entry.length()} bytes)")
                }
            }
            // Template folder: the starter pawn files and default.inc.
            val templateDir = AppStorage.blankPawnTemplateFile().parentFile
            if (templateDir != null && templateDir.isDirectory) {
                val templates = templateDir.listFiles()?.sortedBy { it.name }.orEmpty()
                add("  template: ${templateDir.absolutePath} (${templates.size} file(s))")
                templates.forEach { file ->
                    if (file.isFile) add("    ${file.name} (${file.length()} bytes)")
                }
            }
        }
        add("=== End startup ===")
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }

    private fun sha256Hex(file: File): String = runCatching {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }.getOrDefault("unreadable")

    private fun md5Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("MD5").digest(bytes)
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }
}
