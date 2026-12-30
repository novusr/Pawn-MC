package com.pocketsamp.server.engine_handler

import android.content.Context
import android.util.Log
import com.pocketsamp.server.configuration._DirectoryManager
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.io.File
import java.io.RandomAccessFile
import kotlinx.coroutines.ExperimentalCoroutinesApi

class Server(private val context: Context) {

    companion object {
        private const val TAG = "Server"
    }

    var onExit: ((exitCode: Int) -> Unit)? = null

    private val processRunner = ThirdProcess("SA-MP") { exitCode ->
        onExit?.invoke(exitCode)
    }
    private var logPollingJob: Job? = null

    /**
     * Single relay from the engine process to [serverLogs].
     *
     * `processRunner.logs` is a SharedFlow that never completes, so the collector
     * started here lives for the whole service scope. Launching one per [start]
     * left every earlier collector running, and after N restarts every engine line
     * reached the console N times — the duplicated-output report.
     */
    private var logRelayJob: Job? = null

    private val _serverLogs = MutableSharedFlow<String>(
        replay = 100,
        extraBufferCapacity = 1000,
        onBufferOverflow = kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST
    )
    val serverLogs: SharedFlow<String> = _serverLogs.asSharedFlow()

    val isRunning: Boolean
        get() = processRunner.isRunning

    /** Last failure reason when [start] returned false, forwarded from [processRunner]. */
    val lastStartFailure: String? get() = processRunner.lastStartFailure

    /**
     * Library path of the staged private runtime, or an empty string when the
     * server folder is not on shared storage (nothing was staged).
     */
    private fun privateRuntimeLibraryPath(filesDir: File): String {
        val staged = File(filesDir, "bin/private_samp")
        if (!staged.isDirectory) return ""
        return listOf(
            "${staged.absolutePath}/usr/lib/i386-linux-gnu",
            "${staged.absolutePath}/lib/i386-linux-gnu"
        ).filter { File(it).isDirectory }.joinToString(":")
    }

    private fun findQemuBinary(context: Context): File? {
        /*
         * Staged on demand, not only at first extraction: a translator copied into a
         * noexec location, or one removed by a system cleanup, must not turn every
         * start into "Permission denied" when a runnable copy is one copy away.
         */
        ThirdLauncher.stageTranslator(context)
        return ThirdLauncher.findQemu(context)
    }

    fun start(scope: CoroutineScope): Boolean {
        if (isRunning) return true

        val nativeLibDir = context.applicationInfo.nativeLibraryDir
        val filesDir = context.filesDir

        val qemuBinary = findQemuBinary(context)
        val rootfsDir = File(filesDir, "rootfs_i386")
        val sampDir = _DirectoryManager.getServerDirectory(context)

        /**
         * Accepts [candidate] only when it is a plausible executable: non-empty,
         * either a real i386 ELF or a shell wrapper script. The extracted
         * template can hold a non-ELF placeholder named samp03svr, and handing
         * that to the loader is the 'Exec format error' users reported.
         */
        fun eligibleServerBinary(candidate: File): File? {
            if (!candidate.isFile || candidate.length() < 64) return null
            return when (ThirdLauncher.kindOf(candidate)) {
                ThirdLauncher.Kind.I386 -> candidate
                ThirdLauncher.Kind.UNKNOWN -> {
                    // A binary without an ELF header would have to be a script;
                    // anything that reads as text (placeholder, README) is rejected.
                    val head = runCatching {
                        candidate.inputStream().use { input ->
                            val bytes = ByteArray(4)
                            val read = input.read(bytes)
                            String(bytes, 0, read.coerceAtLeast(0), Charsets.ISO_8859_1)
                        }
                    }.getOrNull().orEmpty()
                    if (head.startsWith("#!")) candidate else null
                }
                else -> null
            }
        }

        // A samp03svr placed in the File Manager-selected folder wins over the
        // bundled one from r_template.tar.gz — but only when it is a real i386 ELF
        // or a shell wrapper; otherwise the packaged binary keeps running.
        var serverBinary = eligibleServerBinary(File(sampDir, "samp03svr"))
            ?: File(filesDir, "bin/samp03svr").takeIf { ThirdLauncher.kindOf(it) == ThirdLauncher.Kind.I386 }
            ?: File(filesDir, "samp_server/samp03svr").takeIf { ThirdLauncher.kindOf(it) == ThirdLauncher.Kind.I386 }
            ?: File(sampDir, "samp03svr")

        /*
         * Shared-storage paths (/storage/emulated/0/...) go through FUSE, which
         * reports exec-bit success but serves the binary through a mount that
         * refuses the exec() syscall — the exact same binary from a /mnt/media_rw
         * path starts fine. The workaround stages the chosen binary into private
         * filesDir (where exec is guaranteed) and still runs it with the user's
         * folder as the working directory.
         */
        val runFromPrivate = sampDir.absolutePath.startsWith("/storage/") &&
            serverBinary.absolutePath.startsWith("/storage/")
        if (runFromPrivate) {
            val privateCopy = File(filesDir, "bin/samp03svr.selected")
            runCatching {
                serverBinary.copyTo(privateCopy, overwrite = true)
                privateCopy.setExecutable(true, false)
            }.onSuccess {
                serverBinary = privateCopy
            }.onFailure { Log.w(TAG, "Could not stage samp03svr into private storage: ${it.message}") }
        }

        /*
         * Full private staging: when the server folder itself lives on shared
         * storage, everything the loader touches at startup (the dynamic linker,
         * libstdc++/libgcc, the plugin .so files) goes through FUSE as well. FUSE
         * mmap/exec is flaky on some vendor kernels — the same setup from a
         * private path starts every time — so when the working folder is on
         * /storage the loader tree is mirrored into filesDir and the process runs
         * entirely from private storage with only the gamemode files left shared.
         */
        if (sampDir.absolutePath.startsWith("/storage/")) {
            runCatching {
                val privateRoot = File(filesDir, "bin/private_samp").apply { mkdirs() }
                // Only re-mirror the loader tree when the source actually changed;
                // copying thousands of sysroot files on every start used to churn
                // the disk exactly when the OOM killer was likeliest to strike.
                val restage = com.pocketsamp.server.engine_handler.safety.PhantomGuard.needsRestage(rootfsDir, privateRoot)
                if (restage) {
                    listOf("lib", "usr/lib").forEach { relative ->
                        val source = File(rootfsDir, relative)
                        if (source.isDirectory) {
                            source.copyRecursively(File(privateRoot, relative), overwrite = true)
                        }
                    }
                }
                val plugins = File(sampDir, "plugins")
                if (plugins.isDirectory) {
                    val privatePlugins = File(privateRoot, "plugins").apply { mkdirs() }
                    plugins.listFiles()?.filter { it.isFile && it.extension.equals("so", true) }
                        ?.forEach { plugin ->
                            runCatching { plugin.copyTo(File(privatePlugins, plugin.name), overwrite = true) }
                        }
                }
            }.onFailure { Log.w(TAG, "Private runtime staging failed: ${it.message}") }
        }
        val tempDir = File(context.cacheDir, "samp_tmp").apply { mkdirs() }

        val isX86Host = android.os.Build.SUPPORTED_ABIS.any { it.contains("x86") }
        val ldLinuxCandidates = listOf(
            File(rootfsDir, "lib/ld-linux.so.2"),
            File(rootfsDir, "lib/i386-linux-gnu/ld-linux.so.2"),
            File("/lib/ld-linux.so.2")
        )
        val ldLinux = ldLinuxCandidates.firstOrNull { it.exists() }
        val useNativeX86 = isX86Host && (ldLinux != null || serverBinary.canExecute())

        if (qemuBinary == null && !useNativeX86) {
            scope.launch {
                _serverLogs.emit("\$System [Runtime] QEMU binary (libqemu-i386.so) is nowhere in $nativeLibDir.")
                _serverLogs.emit("\$System [Runtime] Needs the QEMU translator to run the 32-bit SA-MP server on ARM64.")
                /*
                 * Name the real reason. "QEMU binary is nowhere in <dir>" was
                 * printed even when the file was right there in filesDir/arm64-v8a:
                 * it existed but could not be executed, and the bare message sent
                 * everyone looking for a missing download instead of the exec bit.
                 */
                _serverLogs.emit(ThirdLauncher.translatorSearchNote(context))
            }
            return false
        }

        if (!serverBinary.isFile) {
            scope.launch {
                _serverLogs.emit("\$System [Runtime] samp03svr binary not found in ${serverBinary.parent.orEmpty()}")
                _serverLogs.emit("\$System [Runtime] samp03svr is the SA-MP server executable — restore it first " +
                    "(re-extract r_template.tar.gz, or copy samp03svr into ${sampDir.absolutePath}).")
            }
            return false
        }

        val cfgFile = File(sampDir, "server.cfg")
        if (!cfgFile.isFile) {
            scope.launch {
                _serverLogs.emit("\$System [Runtime] server cfg is not here: ${sampDir.absolutePath}")
                _serverLogs.emit("\$System [Runtime] Make sure the folder has a valid SA-MP gamemode, or set it in the Config tab.")
            }
            return false
        }

        // Auto-tune mobile networking in server.cfg to avoid query drops and high ping.
        try {
            var cfgContent = cfgFile.readText()
            var modified = false

            /*
             * The `plugins` line has to name files that actually exist in the
             * folder's `plugins/` directory: SA-MP reports "Loaded 0 plugins"
             * (and often exits 1 right after) when a listed .so is missing.
             * Restrict the line to what is really there instead of shipping a
             * wish list the folder cannot satisfy.
             */
            val availablePlugins = File(sampDir, "plugins")
                .listFiles()
                ?.filter { it.isFile && it.extension.equals("so", true) }
                ?.map { it.name }
                .orEmpty()
            if (availablePlugins.isEmpty()) {
                if (cfgContent.contains(Regex("(?i)^\\s*plugins\\s+\\S", RegexOption.MULTILINE))) {
                    cfgContent = cfgContent.replace(
                        Regex("(?i)^\\s*plugins\\s+.*$", RegexOption.MULTILINE),
                        "# plugins removed: the plugins folder holds no .so files"
                    )
                    modified = true
                    scope.launch { _serverLogs.emit("\$System [Plugins] Empty plugins folder — plugins line off so the server does not bail instantly.") }
                }
            } else {
                val currentListed = cfgContent
                    .lineSequence()
                    .firstOrNull { it.trim().startsWith("plugins", ignoreCase = true) }
                    ?.trim()
                    ?.split(Regex("\\s+"))
                    ?.drop(1)
                    .orEmpty()
                val wanted = availablePlugins.filter { name ->
                    currentListed.any { listed ->
                        listed.equals(name, ignoreCase = true) ||
                            listed.equals(name.removeSuffix(".so"), ignoreCase = true)
                    }
                }.ifEmpty { availablePlugins }
                val currentSignature = currentListed.joinToString(" ").lowercase()
                val wantedSignature = wanted.joinToString(" ").lowercase()
                if (currentSignature != wantedSignature) {
                    val pluginsLine = "plugins ${wanted.joinToString(" ")}"
                    cfgContent = if (cfgContent.contains(Regex("(?i)^\\s*plugins\\s", RegexOption.MULTILINE))) {
                        cfgContent.replace(
                            Regex("(?i)^\\s*plugins\\s+.*$", RegexOption.MULTILINE),
                            pluginsLine
                        )
                    } else {
                        "$pluginsLine\n$cfgContent"
                    }
                    modified = true
                    scope.launch {
                        _serverLogs.emit("\$System [Plugins] plugins line matched to the folder: ${wanted.joinToString(" ")}")
                    }
                }
            }

            /*
             * The `gamemode0` line has to name an .amx that exists in
             * `gamemodes/`: SA-MP exits 1 right after "Loaded N plugins" when
             * the gamemode is missing, with nothing in server_log.txt — the
             * silent-death report. Clamp the line to what is on disk the same
             * way the plugins line is handled.
             */
            val availableModes = File(sampDir, "gamemodes")
                .listFiles()
                ?.filter { it.isFile && it.extension.equals("amx", true) }
                ?.map { it.nameWithoutExtension }
                .orEmpty()
            if (availableModes.isNotEmpty()) {
                val currentMode = cfgContent
                    .lineSequence()
                    .firstOrNull { it.trim().startsWith("gamemode0", ignoreCase = true) }
                    ?.trim()
                    ?.split(Regex("\\s+"))
                    ?.getOrNull(1)
                if (currentMode == null || availableModes.none { it.equals(currentMode, true) }) {
                    val modeLine = "gamemode0 ${availableModes.first()}"
                    cfgContent = if (cfgContent.contains(Regex("(?i)^\\s*gamemode0\\s", RegexOption.MULTILINE))) {
                        cfgContent.replace(Regex("(?i)^\\s*gamemode0\\s+.*$", RegexOption.MULTILINE), modeLine)
                    } else {
                        "$modeLine\n$cfgContent"
                    }
                    modified = true
                    scope.launch {
                        _serverLogs.emit("\$System [Gamemode] gamemode0 line matched to the folder: ${availableModes.first()}")
                    }
                }
            } else {
                if (cfgContent.contains(Regex("(?i)^\\s*gamemode0\\s+\\S", RegexOption.MULTILINE))) {
                    cfgContent = cfgContent.replace(
                        Regex("(?i)^\\s*gamemode0\\s+.*$", RegexOption.MULTILINE),
                        "# gamemode0 removed: the gamemodes folder holds no .amx"
                    )
                    modified = true
                    scope.launch { _serverLogs.emit("\$System [Gamemode] No .amx in gamemodes — gamemode0 off so the server does not drop dead.") }
                }
            }

            if (cfgContent.contains(Regex("""(?i)^\s*lanmode\s+0""", RegexOption.MULTILINE))) {
                cfgContent = cfgContent.replace(Regex("""(?i)^\s*lanmode\s+0""", RegexOption.MULTILINE), "lanmode 1")
                modified = true
                scope.launch {
                    _serverLogs.emit("\$System [Tuning] 'lanmode 1' on, so queries stop dropping on mobile launchers.")
                }
            } else if (!cfgContent.contains(Regex("""(?i)^\s*lanmode""", RegexOption.MULTILINE))) {
                cfgContent = "lanmode 1\n$cfgContent"
                modified = true
            }

            // query 1 lets launchers read ping and player info.
            if (cfgContent.contains(Regex("""(?i)^\s*query\s+0""", RegexOption.MULTILINE))) {
                cfgContent = cfgContent.replace(Regex("""(?i)^\s*query\s+0""", RegexOption.MULTILINE), "query 1")
                modified = true
            } else if (!cfgContent.contains(Regex("""(?i)^\s*query""", RegexOption.MULTILINE))) {
                cfgContent = "query 1\n$cfgContent"
                modified = true
            }

            // sleep 1 keeps the emulated loop responsive.
            if (cfgContent.contains(Regex("""(?i)^\s*sleep\s+([3-9]|\d{2,})""", RegexOption.MULTILINE))) {
                cfgContent = cfgContent.replace(Regex("""(?i)^\s*sleep\s+([3-9]|\d{2,})""", RegexOption.MULTILINE), "sleep 1")
                modified = true
            } else if (!cfgContent.contains(Regex("""(?i)^\s*sleep""", RegexOption.MULTILINE))) {
                cfgContent += "\nsleep 1\n"
                modified = true
            }

            // ackslimit 3000 absorbs mobile packet bursts.
            if (!cfgContent.contains(Regex("""(?i)^\s*ackslimit""", RegexOption.MULTILINE))) {
                cfgContent += "\nackslimit 3000\n"
                modified = true
            }

            // No bind line, so the server listens on loopback and LAN.
            if (cfgContent.contains(Regex("""(?i)^\s*bind\s+""", RegexOption.MULTILINE))) {
                cfgContent = cfgContent.replace(Regex("""(?i)^\s*bind\s+.*$""", RegexOption.MULTILINE), "# bind removed for localhost+LAN support")
                modified = true
            }

            if (modified) {
                cfgFile.writeText(cfgContent)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Notice: could not auto-tune server.cfg: ${e.message}")
        }

        serverBinary.setExecutable(true, false)

        /*
         * Clear historical log file so the console only shows the current session
         */
        val logFile = File(sampDir, "server_log.txt")
        if (logFile.exists()) {
            logFile.delete()
        }

        /*
         * Execute SA-MP server via QEMU user-mode translation directly (-L provides the x86 sysroot),
         * or natively on x86/x86_64 hosts via ld-linux.so.2.
         */
        val guestLibPath = "/usr/lib/i386-linux-gnu:/lib/i386-linux-gnu:/usr/lib:/lib:./plugins:plugins"
        val command = if (qemuBinary != null) {
            listOf(
                qemuBinary.absolutePath,
                "-L", rootfsDir.absolutePath,
                "-E", "LD_LIBRARY_PATH=$guestLibPath",
                serverBinary.absolutePath
            )
        } else if (ldLinux != null) {
            ldLinux.setExecutable(true, false)
            listOf(
                ldLinux.absolutePath,
                "--library-path",
                "${rootfsDir.absolutePath}/usr/lib/i386-linux-gnu:${rootfsDir.absolutePath}/lib/i386-linux-gnu:${sampDir.absolutePath}/plugins:./plugins",
                serverBinary.absolutePath
            )
        } else {
            listOf(serverBinary.absolutePath)
        }

        /*
         * Pre-flight the runtime libraries the guest will need. The i386 sysroot
         * carries libstdc++/libgcc; when extraction materialized a symlink as a
         * copy under a different name the loader used to fail with
         * "libstdc++.so.6: cannot open shared object file" before the server
         * even started. Log the exact miss instead of a bare exec error.
         */
        runCatching {
            listOf("libstdc++.so.6", "libgcc_s.so.1", "libc.so.6", "libm.so.6").forEach { name ->
                val found = listOf(
                    File(rootfsDir, "usr/lib/i386-linux-gnu/$name"),
                    File(rootfsDir, "lib/i386-linux-gnu/$name"),
                    File(rootfsDir, "usr/lib/$name"),
                    File(rootfsDir, "lib/$name")
                ).any { it.exists() }
                if (!found) {
                    _serverLogs.tryEmit("[Runtime] Warning: $name missing from the i386 sysroot")
                }
            }
        }

        val env = mapOf(
            "TMPDIR" to tempDir.absolutePath,
            // When a private mirror of the sysroot exists (staged above for a
            // /storage working folder), the private copy leads the search path:
            // the loader then never mmaps ELF files through FUSE, which is where
            // the random "cannot open shared object file"/Exec format errors
            // came from.
            "LD_LIBRARY_PATH" to listOf(
                privateRuntimeLibraryPath(filesDir),
                "${rootfsDir.absolutePath}/usr/lib/i386-linux-gnu",
                "${rootfsDir.absolutePath}/lib/i386-linux-gnu",
                // The game mode folder itself is searched first so that any external
                // shared objects (.so) placed alongside samp03svr by the user are
                // automatically available to the dynamic linker before the server
                // binary starts. This avoids "cannot open shared object file"
                // errors for plugins or dependencies the gamemode needs.
                sampDir.absolutePath,
                "${sampDir.absolutePath}/plugins"
            ).filter { it.isNotBlank() }.joinToString(":"),
            "HOME" to sampDir.absolutePath,
            "USER" to "root"
        )

        val started = processRunner.start(
            command = command,
            workingDir = sampDir,
            environment = env,
            scope = scope
        )
        if (!started) {
            val reason = processRunner.lastStartFailure
            val detail = if (reason.isNullOrBlank()) "" else ": $reason"
            scope.launch {
                _serverLogs.tryEmit("\$System [Runtime] The server refused to start. Check its files and runtime in the folder.$detail")
                /*
                 * EACCES on the translator is **not** a missing file, even though
                 * the OS reports it as "cannot run program / Permission denied".
                 * Say which path was used and which one works, so the next log
                 * line already carries the fix instead of a dead end.
                 */
                if (reason.orEmpty().contains("error=13") ||
                    reason.orEmpty().contains("Permission denied", ignoreCase = true)
                ) {
                    _serverLogs.tryEmit("\$System [Runtime] The system refused to execute ${qemuBinary?.absolutePath.orEmpty()} (error 13, noexec): the file exists, but this app partition does not allow execution.")
                    _serverLogs.tryEmit(ThirdLauncher.translatorSearchNote(context))
                }
            }
            return false
        }

        /*
         * Relay stdout logs (one collector per Server instance, restarted only when
         * the previous one is no longer alive).
         */
        holdLogRelay(scope)

        /*
         * Tail server_log.txt for detailed SA-MP Pawn logs
         */
        startLogTailer(File(sampDir, "server_log.txt"), scope)
        return true
    }

    /** Keeps the single stdout relay collector alive for [scope] (one per instance). */
    private fun holdLogRelay(scope: CoroutineScope) {
        if (logRelayJob?.isActive == true) return
        logRelayJob = scope.launch(Dispatchers.IO) {
            processRunner.logs.collect { line ->
                _serverLogs.tryEmit(line)
            }
        }
    }

    /**
     * Drops the server log replay cache.
     *
     * The flow replays the last 100 lines to every new collector; without this
     * reset a restart re-broadcast the previous run's tail — the ambiguous
     * "Stream/write pipe failed" style lines the user saw at the top of the
     * console before the fresh samp03svr output arrived.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun resetLogHistory() {
        processRunner.resetHistory()
        _serverLogs.resetReplayCache()
    }

    private fun startLogTailer(logFile: File, scope: CoroutineScope) {
        logPollingJob?.cancel()
        logPollingJob = scope.launch(Dispatchers.IO) {
            var attempts = 0
            while (!logFile.exists() && attempts < 20 && isActive) {
                delay(250)
                attempts++
            }

            if (!logFile.exists()) return@launch

            var filePointer = 0L
            while (isActive && isRunning) {
                try {
                    val fileLength = logFile.length()
                    if (fileLength > filePointer) {
                        RandomAccessFile(logFile, "r").use { raf ->
                            raf.seek(filePointer)
                            var line: String? = raf.readLine()
                            while (line != null) {
                                _serverLogs.tryEmit(line)
                                line = raf.readLine()
                            }
                            filePointer = raf.filePointer
                        }
                    } else if (fileLength < filePointer) {
                        filePointer = 0L
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Log tailer reading warning: ${e.message}")
                }
                delay(500)
            }
        }
    }

    fun stop() {
        logPollingJob?.cancel()
        logRelayJob?.cancel()
        logRelayJob = null
        processRunner.stop()
    }
}
