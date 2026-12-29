package com.pocketsamp.server.engine_handler

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream

import com.pocketsamp.server.configuration._DirectoryManager
import com.pocketsamp.server.configuration.Reader as _Reader

class ThirdExtractor(private val context: Context) {

    companion object {
        private const val TAG = "ThirdExtractor"
        private const val PREF_NAME = "pocketsamp_assets"
        private const val KEY_INSTALLED_VERSION = "assets_installed_version"
        /** Bump when the archive set changes. */
        private const val CURRENT_VERSION = 14
        /** The only MariaDB archive PocketSAMP uses. */
        private const val MARIADB_ARCHIVE = ThirdRuntime.MARIADB_ARCHIVE

        fun getServerDirectory(context: Context): File {
            return _DirectoryManager.getServerDirectory(context)
        }

        /**
         * Files from `r_template.tar.gz` that the server cannot do without, in the
         * order they matter most. Used to tell the user exactly what to restore
         * when something was deleted from the extracted template.
         */
        private val CRITICAL_TEMPLATE_FILES = listOf(
            "samp03svr" to "the SA-MP server executable",
            "server.cfg" to "the server configuration",
            "announce" to "the announce helper",
            "gamemodes/blank.amx" to "the default gamemode",
            "plugins/streamer.so" to "the streamer plugin",
            "plugins/sscanf.so" to "the sscanf plugin",
            "filterscripts/mapping.amx" to "the default filterscript"
        )
    }

    suspend fun isExtracted(): Boolean = withContext(Dispatchers.IO) {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val installedVersion = prefs.getInt(KEY_INSTALLED_VERSION, 0)
        val rootfsDir = File(context.filesDir, "rootfs_i386")
        val mariadbDir = File(context.filesDir, "mariadb")

        val marker = File(context.filesDir, "runtime.ready")
        // The samp template now lives in Download/.Pawn-MC/template (the shared
        // template location moved out of Documents, see _DirectoryManager).
        val templateDir = _DirectoryManager.templateDirectory()
        installedVersion == CURRENT_VERSION &&
            marker.isFile &&
            File(templateDir, "samp03svr").isFile &&
            File(rootfsDir, "lib").isDirectory &&
            // A translator that is not runnable (its staging copy was refused) is
            // not "extracted": leaving it out makes the next launch retry staging
            // instead of failing every start with the same exec error.
            ThirdLauncher.findQemu(context) != null &&
            File(mariadbDir, "bin/mariadbd").let {
                it.isFile && ThirdLauncher.kindOf(it) == ThirdLauncher.Kind.AARCH64
            }
    }

    /**
     * Lists the essential `r_template.tar.gz` files that are missing from the
     * extracted template folder, most important first.
     *
     * `samp03svr` is called out separately because a server without it cannot
     * start at all, whereas `server.cfg`/gamemode/plugins only disable a feature
     * until restored.
     */
    private fun missingCriticalTemplateFiles(): List<String> {
        val templateDir = _DirectoryManager.templateDirectory()
        return CRITICAL_TEMPLATE_FILES
            .map { (relative, description) -> relative to description }
            .filter { (relative, _) -> !File(templateDir, relative).isFile }
            .map { (relative, description) -> "$relative ($description)" }
    }

    /**
     * Emits an actionable list of the missing essential files, naming the file(s)
     * the user must restore manually instead of a vague "archive is missing".
     *
     * @return true when something essential is missing.
     */
    fun reportMissingCriticalFiles(onProgress: (String) -> Unit): Boolean {
        val missing = missingCriticalTemplateFiles()
        if (missing.isEmpty()) return false
        val templateDir = _DirectoryManager.templateDirectory()
        onProgress(
            "\$System [Prepare] Essential file(s) are missing from the template folder " +
                "(${templateDir.absolutePath}): ${missing.joinToString(", ")}."
        )
        if (missing.any { it.startsWith("samp03svr") }) {
            onProgress(
                "\$System [Prepare] samp03svr is the SA-MP server executable — re-add it first " +
                    "by re-extracting r_template.tar.gz or copying samp03svr from a backup/other server."
            )
        }
        onProgress(
            "\$System [Prepare] Re-extract r_template.tar.gz in File Manager (or re-download it) " +
                "to restore the missing files."
        )
        return true
    }

    suspend fun extractAll(onProgress: (String) -> Unit) = withContext(Dispatchers.IO) {
        val filesDir = context.filesDir

        onProgress("\$System [Prepare] Attempting to strip down an important archive...")
        val rootfsDir = File(filesDir, "rootfs_i386")
        if (!rootfsDir.exists()) rootfsDir.mkdirs()
        extractRuntimeArchive(ThirdRuntime.ROOTFS_ARCHIVE, rootfsDir)

        onProgress("\$System [Prepare] Attempting to rummage through an important archive...")
        // r_template.tar.gz is unpacked into the shared storage template area
        // (Download/.Pawn-MC/template/), so the base gamemode project is
        // user-visible and reusable; the File Manager defaults there when no
        // folder has been picked yet.
        val templateDir = _DirectoryManager.templateDirectory().apply { mkdirs() }
        extractRuntimeArchive(ThirdRuntime.SAMP_ARCHIVE, templateDir)
        File(templateDir, "samp03svr").setExecutable(true, false)
        // Shared-storage writes (FUSE) can come out truncated; a short samp03svr
        // would later fail with 'Exec format error' at launch. Re-extract just
        // this binary once when it does not read as an ELF.
        val extractedServer = File(templateDir, "samp03svr")
        if (extractedServer.isFile &&
            ThirdLauncher.kindOf(extractedServer) != ThirdLauncher.Kind.I386
        ) {
            Log.w(TAG, "Template samp03svr is not a valid i386 ELF (${extractedServer.length()} bytes); re-extracting")
            runCatching { extractRuntimeArchive(ThirdRuntime.SAMP_ARCHIVE, templateDir) }
            extractedServer.setExecutable(true, false)
        }

        onProgress("\$System [Prepare] Attempting to shake the archive's confidence...")
        val mariadbDir = File(filesDir, "mariadb")
        if (!mariadbDir.exists()) mariadbDir.mkdirs()

        if (archiveExists(MARIADB_ARCHIVE)) {
            extractRuntimeArchive(MARIADB_ARCHIVE, mariadbDir)
        } else {
            onProgress("\$System [Prepare] $MARIADB_ARCHIVE(gz) was not downloaded; SQL stays off.")
        }

        File(mariadbDir, "bin/mariadbd").let { if (it.exists()) it.setExecutable(true, false) }

        /*
         * Host-side ecosystem binaries (QEMU translator, MariaDB support .so) ship
         * in their own archive because they cannot be built on the device. The
         * archive is unpacked into filesDir, and `stageTranslator` below then copies
         * the translator to a directory Android will actually execute it from.
         */
        if (archiveExists(ThirdRuntime.ECOSYSTEM_ARCHIVE)) {
            extractRuntimeArchive(ThirdRuntime.ECOSYSTEM_ARCHIVE, filesDir)
            File(filesDir, "arm64-v8a").listFiles()?.forEach { library ->
                if (library.isFile) library.setExecutable(true, false)
            }
        } else {
            onProgress("\$System [Prepare] ${ThirdRuntime.ECOSYSTEM_ARCHIVE}(gz) was not downloaded; SQL stays off.")
        }

        /*
         * The archive lands in filesDir, which Android mounts `noexec`: the file is
         * there, the exec bit is set, and exec() still fails with EACCES — the
         * "error=13, Permission denied" every server start used to report. Stage a
         * runnable copy into the APK's native library directory (the one place exec
         * is guaranteed) before the QEMU check below reports anything.
         */
        if (!ThirdLauncher.stageTranslator(context)) {
            onProgress("\$System [Runtime] The QEMU translator could not be staged into an executable folder; the runtime re-prepares so the copy is retried.")
        }

        val daemon = File(mariadbDir, "bin/mariadbd")
        val mariadbComplete = daemon.isFile &&
            daemon.length() > 0L &&
            ThirdLauncher.kindOf(daemon) == ThirdLauncher.Kind.AARCH64
        if (!mariadbComplete) {
            onProgress("\$System [Prepare] The MariaDB archive lacks bin/mariadbd; SQL stays off.")
        } else {
            onProgress("\$System [Prepare] MariaDB daemon ready: ${daemon.length() / 1024} KB, ${ThirdLauncher.kindOf(daemon).name}.")
        }
        if (ThirdLauncher.findQemu(context) == null) {
            onProgress("\$System [Runtime] QEMU translator (libqemu-i386.so) unavailable; the x86 SA-MP server cannot run.")
            onProgress("\$System [Runtime] MariaDB runs native ARM64 — no QEMU needed.")
            onProgress(ThirdLauncher.translatorSearchNote(context))
        }

        onProgress("\$System [SQL] Tuning the low-memory database...")
        val mariadbConfig = File(mariadbDir, "mysql_list.cnf")
        val renderedConfig = context.assets.open("mysql_list.cnf").bufferedReader().use { it.readText() }
        mariadbConfig.writeText(renderedConfig)

        // Ship a starter server.cfg in the template folder so a base project
        // extracted from r_template.tar.gz starts without manual setup.
        if (!File(templateDir, "server.cfg").isFile) {
            runCatching { _Reader.ensureDefaultConfig(templateDir) }
        }

        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs.edit().putInt(KEY_INSTALLED_VERSION, CURRENT_VERSION).apply()
        // The marker is written only when every archive was present and unpacked.
        val allPresent = File(templateDir, "samp03svr").isFile &&
            File(rootfsDir, "lib").isDirectory &&
            mariadbComplete
        if (allPresent) {
            File(filesDir, "runtime.ready").writeText(CURRENT_VERSION.toString())
            // The callers announce completion themselves (MainActivity and
            // RuntimeService each append `log.x.complete` after extractAll
            // returns); emitting it here too produced the doubled
            // "Setup wrapped up!" pair in the console.
        } else {
            File(filesDir, "runtime.ready").delete()
            onProgress("\$System [Prepare] Runtime is incomplete; missing archives retry on next start.")
            // Name the actual files the user deleted rather than only saying the
            // runtime is incomplete: that line hid which essential file to restore.
            reportMissingCriticalFiles(onProgress)
        }
    }

    /** Checks whether [archiveName] has been downloaded. */
    private fun archiveExists(archiveName: String): Boolean =
        ThirdRuntime.archiveFile(context, archiveName).let { it.isFile && it.length() > 0 }

    /** Extracts [archiveName] into [outputDir]. */
    private fun extractRuntimeArchive(archiveName: String, outputDir: File) {
        val stored = ThirdRuntime.archiveFile(context, archiveName)
        if (!stored.isFile || stored.length() == 0L) {
            throw RuntimeFault(
                "\$System [Prepare] Archive $archiveName was not downloaded; expected at ${stored.absolutePath}"
            )
        }
        Log.i(TAG, "Unpacking ${stored.absolutePath} into ${outputDir.absolutePath}")
        FileInputStream(stored).use { ThirdUnpacker.extract(it, outputDir) }
    }
}
