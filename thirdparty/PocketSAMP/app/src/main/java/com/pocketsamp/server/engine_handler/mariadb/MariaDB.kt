package com.pocketsamp.server.engine_handler.mariadb

import android.content.Context
import android.util.Log
import com.pocketsamp.server.engine_handler.ThirdLauncher
import com.pocketsamp.server.engine_handler.ThirdProcess
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.io.File
import java.io.IOException

class ThirdMariaDb(private val context: Context) {

    companion object {
        private const val TAG = "MariaDb"
        /** Default database created once MariaDB is ready, before any user `create`. */
        const val DEFAULT_DATABASE = "test2"
    }

    var onUnavailable: (() -> Unit)? = null

    private val processRunner = ThirdProcess("MariaDB") {
        onUnavailable?.invoke()
    }

    @Volatile
    private var bootstrapProcess: Process? = null

    /**
     * Single relay from the daemon process to [dbLogs].
     *
     * `processRunner.logs` never completes, so a collector launched per [start]
     * stayed alive forever and every restart duplicated each MariaDB line.
     */
    private var dbRelayJob: Job? = null

    private val _dbLogs = MutableSharedFlow<String>(
        replay = 50,
        extraBufferCapacity = 500,
        onBufferOverflow = kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST
    )
    val dbLogs: SharedFlow<String> = _dbLogs.asSharedFlow()

    val isRunning: Boolean
        get() = processRunner.isRunning

    private fun findMariadbdBinary(mariadbDir: File): File? {
        val candidates = listOf(
            File(mariadbDir, "bin/mariadbd"),
            File(mariadbDir, "bin/mysqld")
        )
        return firstRunnable(candidates)
    }

    /** First Android ARM64 daemon that can be started by the system linker. */
    private fun firstRunnable(candidates: List<File>): File? =
        candidates.firstOrNull { isUsableBinary(it) && isRunnableOnThisDevice(it) }

    /** Native ARM binaries are opened by Android's linker, so they need to be readable. */
    private fun isUsableBinary(file: File): Boolean =
        if (ThirdLauncher.kindOf(file) == ThirdLauncher.Kind.AARCH64) {
            file.isFile && file.length() > 0L && file.canRead()
        } else {
            ThirdLauncher.isExecutableFile(file)
        }

    /** Whether the host can execute [binary]. */
    private fun isRunnableOnThisDevice(binary: File): Boolean {
        return ThirdLauncher.kindOf(binary) == ThirdLauncher.Kind.AARCH64 &&
            android.os.Build.SUPPORTED_ABIS.any { it == "arm64-v8a" }
    }

    /** Legacy SA-MP sysroot; MariaDB never executes through QEMU. */
    private fun rootfsDir(): File = File(context.filesDir, "rootfs_i386")

    /** The install tree the daemon is resolved from, `filesDir/mariadb`. */
    private fun mariadbInstallRoot(): File = File(context.filesDir, "mariadb")

    /**
     * Classifies why the bundled daemon cannot run on this device.
     *
     * `BROKEN` — the file is not a valid ELF at all (truncated extraction,
     * placeholder, wrong content): re-extracting is the fix.
     * `WRONG_ARCH` — a valid ELF whose machine the host cannot execute (an
     * ARM64 daemon on an x86_64 emulator, for instance): the archive is fine,
     * MariaDB is simply unavailable on this device and stays optional.
     */
    private fun daemonFailure(mariadbd: File): String = when {
        !mariadbd.isFile || mariadbd.length() < 1_000_000L -> "BROKEN"
        ThirdLauncher.kindOf(mariadbd) == ThirdLauncher.Kind.AARCH64 ->
            if (android.os.Build.SUPPORTED_ABIS.any { it == "arm64-v8a" }) "NONE" else "WRONG_ARCH"
        else -> "BROKEN"
    }

    private fun versionParts(value: String): List<Int>? {
        val match = Regex("""(\d+)\.(\d+)\.(\d+)""").find(value) ?: return null
        val parts = match.groupValues.drop(1).map { part -> part.toIntOrNull() }
        return if (parts.all { it != null }) parts.filterNotNull() else null
    }

    private fun compareVersions(left: List<Int>, right: List<Int>): Int {
        for (index in 0..2) {
            val comparison = left[index].compareTo(right[index])
            if (comparison != 0) return comparison
        }
        return 0
    }

    suspend fun initializeIfNeeded(scope: CoroutineScope): Boolean = withContext(Dispatchers.IO) {
        val installed = mariadbInstallRoot()
        val mariadbDir = File(context.filesDir, "mariadb")
        val dataDir = File(mariadbDir, "data")
        val tmpDir = File(mariadbDir, "tmp")
        val markerFile = File(dataDir, ".pawnmc-initialized")
        val bootstrapLog = File(mariadbDir, "bootstrap.log")
        val bootstrapAttemptMarker = File(mariadbDir, ".bootstrap-in-progress")

        if (!tmpDir.isDirectory && !tmpDir.mkdirs()) {
            _dbLogs.emit(
                "\$System [SQL] Database initialization failed (exit -1): Could not create MariaDB temporary directory: ${tmpDir.absolutePath}"
            )
            return@withContext false
        }
        val recoverableBootstrapAttempt = bootstrapAttemptMarker.isFile ||
            (bootstrapLog.isFile && try {
                isRecoverableMariaDbBootstrapFailure(bootstrapLog.readText().takeLast(10_000))
            } catch (error: IOException) {
                Log.w(TAG, "Could not inspect previous bootstrap log", error)
                false
            })

        val bundleVersionFile = File(installed, "share/mariadb/pawnmc-version.txt")
        if (!bundleVersionFile.isFile) {
            _dbLogs.emit("\$System [SQL] Bundle version metadata missing; runtime did not start.")
            return@withContext false
        }
        val bundleVersionText = try {
            bundleVersionFile.readText().trim()
        } catch (e: IOException) {
            _dbLogs.emit("\$System [SQL] Could not read runtime version: ${e.message.orEmpty()}")
            return@withContext false
        }
        val bundleVersion = versionParts(bundleVersionText)
        if (bundleVersion == null) {
            _dbLogs.emit("\$System [SQL] Unrecognized bundle version: $bundleVersionText.")
            return@withContext false
        }

        val systemDbDir = File(dataDir, "mysql")
        var existingVersionMatchesBundle = false
        var existingVersionKnown = false
        if (systemDbDir.isDirectory) {
            val versionFiles = listOf(
                File(dataDir, "mysql_upgrade_info"),
                markerFile
            )
            var recordedVersionText: String? = null
            for (file in versionFiles) {
                if (!file.isFile) continue
                val value = try {
                    file.readText().trim()
                } catch (e: IOException) {
                    _dbLogs.emit("\$System [SQL] Could not read runtime version: ${e.message.orEmpty()}")
                    return@withContext false
                }
                if (versionParts(value) != null) {
                    recordedVersionText = value
                    break
                }
            }
            val existingVersionText = recordedVersionText
            val recordedVersion = existingVersionText?.let(::versionParts)
            if (recordedVersion == null) {
                if (!recoverableBootstrapAttempt) {
                    _dbLogs.emit("\$System [SQL] Existing database version unknown; its files were left alone.")
                    return@withContext false
                }
            } else {
                existingVersionKnown = true
                if (compareVersions(recordedVersion, bundleVersion) > 0) {
                    _dbLogs.emit(
                        "\$System [SQL] Data ${existingVersionText.orEmpty()} is newer than server $bundleVersionText; files untouched. Export, then import into a compatible runtime."
                    )
                    return@withContext false
                }
                existingVersionMatchesBundle = compareVersions(recordedVersion, bundleVersion) == 0
            }
        }

        val dataDirectoryHasContents = dataDir.exists() &&
            (!dataDir.isDirectory || dataDir.listFiles()?.isNotEmpty() != false)
        val dataState = classifyMariaDbDataState(
            systemDatabasePresent = systemDbDir.isDirectory,
            markerPresent = markerFile.isFile,
            existingVersionMatchesBundle = existingVersionMatchesBundle,
            dataDirectoryHasContents = dataDirectoryHasContents
        )
        val retryIncompleteBootstrap = dataState == MariaDbDataState.INCOMPLETE &&
            recoverableBootstrapAttempt &&
            !markerFile.isFile &&
            !existingVersionKnown
        if (dataState == MariaDbDataState.INCOMPLETE && !retryIncompleteBootstrap) {
            _dbLogs.emit("\$System [SQL] Existing MariaDB data is incomplete or from another version; bootstrap was skipped to avoid overwriting it.")
            return@withContext false
        }
        if (dataState == MariaDbDataState.EXISTING && !markerFile.isFile) {
            markerFile.writeText(bundleVersionText)
        }
        if (dataState == MariaDbDataState.EXISTING && bootstrapAttemptMarker.exists()) {
            if (!bootstrapAttemptMarker.delete()) {
                Log.w(TAG, "Could not remove stale bootstrap attempt marker")
            }
        }

        if (dataState == MariaDbDataState.FRESH || retryIncompleteBootstrap) {
            val mariadbd = findMariadbdBinary(installed)

            if (mariadbd == null) {
                val binDir = File(mariadbDir, "bin")
                if (!binDir.isDirectory) {
                    _dbLogs.emit("\$System [SQL] The MariaDB bundle has no bin/ directory.")
                    _dbLogs.emit("\$System [SQL] It must hold the ARM64 bin/mariadbd, lib/ and share/mariadb/.")
                } else {
                    _dbLogs.emit("\$System [SQL] MariaDB daemon not found in ${binDir.absolutePath}.")
                }
                _dbLogs.emit("\$System [SQL] The database is optional for SQLite/file gamemodes.")
                return@withContext false
            }

            when (daemonFailure(mariadbd)) {
                /*
                 * A daemon that is not a valid ARM64 ELF cannot be helped by any
                 * launcher prefix; running it would only print the linker banner
                 * and exit 0. Report the real state instead of a bare banner.
                 */
                "BROKEN" -> {
                    _dbLogs.emit(
                        "\$System [SQL] ${mariadbd.name} is not runnable (${ThirdLauncher.kindOf(mariadbd).name}, ${mariadbd.length() / 1024} KB) — the MariaDB extraction is probably broken. Delete the runtime folder and rerun so it downloads again."
                    )
                    _dbLogs.emit("\$System [SQL] The database is optional for SQLite/file gamemodes.")
                    return@withContext false
                }
                /*
                 * A valid ELF of a foreign architecture (ARM64 daemon on an
                 * x86_64 emulator, for example): the archive is fine, this
                 * device just cannot execute it natively. MariaDB stays
                 * optional — the SA-MP server runs without it.
                 */
                "WRONG_ARCH" -> {
                    _dbLogs.emit(
                        "\$System [SQL] MariaDB skipped: the daemon is ${ThirdLauncher.kindOf(mariadbd).name} while this device runs ${android.os.Build.SUPPORTED_ABIS.take(2).joinToString(" / ")} — it cannot execute it natively. The SA-MP server still runs without SQL."
                    )
                    _dbLogs.emit("\$System [SQL] The database is optional for SQLite/file gamemodes.")
                    return@withContext false
                }
            }

            val runtimeHome = File(mariadbDir, "runtime-home")
            if (!runtimeHome.isDirectory && !runtimeHome.mkdirs()) {
                _dbLogs.emit(
                    "\$System [SQL] Database initialization failed (exit -1): Could not create MariaDB runtime home: ${runtimeHome.absolutePath}"
                )
                return@withContext false
            }
            val bootstrapSqlFiles = mariaDbBootstrapSqlFiles(installed)
            val missingSqlFile = bootstrapSqlFiles.firstOrNull { !it.isFile }
            if (missingSqlFile != null) {
                _dbLogs.emit(
                    "\$System [SQL] Bootstrap SQL file not found: ${missingSqlFile.absolutePath}"
                )
                return@withContext false
            }
            val bootstrapDataDir = File(mariadbDir, "data.bootstrap")
            if (!clearBootstrapStagingDirectory(bootstrapDataDir)) {
                _dbLogs.emit(
                    "\$System [SQL] Database initialization failed (exit -1): Could not clear previous bootstrap staging data: ${bootstrapDataDir.absolutePath}"
                )
                return@withContext false
            }
            if (!bootstrapDataDir.mkdirs() && !bootstrapDataDir.isDirectory) {
                _dbLogs.emit(
                    "\$System [SQL] Database initialization failed (exit -1): Could not create bootstrap staging directory: ${bootstrapDataDir.absolutePath}"
                )
                return@withContext false
            }
            bootstrapAttemptMarker.writeText(bundleVersionText)

            val pluginDir = File(installed, "lib/plugin")
            if (!pluginDir.isDirectory && !pluginDir.mkdirs()) {
                _dbLogs.emit(
                    "\$System [SQL] Database initialization failed (exit -1): Could not create MariaDB plugin directory: ${pluginDir.absolutePath}"
                )
                return@withContext false
            }
            val installerArgs = listOf(
                "--no-defaults",
                "--bootstrap",
                "--datadir=${bootstrapDataDir.absolutePath}",
                "--basedir=${installed.absolutePath}",
                "--lc-messages-dir=${File(installed, "share/mariadb").absolutePath}",
                "--plugin-dir=${File(installed, "lib/plugin").absolutePath}",
                "--log-warnings=0",
                "--max_allowed_packet=8M",
                "--net_buffer_length=16K",
                // With --no-defaults the cnf is not read, so the bootstrap used to
                // start with the built-in 128M InnoDB buffer pool — memory a phone
                // under pressure does not have, and exactly the kind of spike that
                // gets the whole process group OOM-killed mid-initialize.
                "--innodb_buffer_pool_size=16M",
                "--innodb_log_buffer_size=2M",
                "--performance_schema=OFF",
                "--skip-grant-tables"
            )
            val installerCommand = ThirdLauncher.command(
                binary = mariadbd,
                arguments = installerArgs,
                qemu = null,
                rootfsDir = rootfsDir(),
                guestLibraryPath = File(installed, "lib").absolutePath
            )
            if (installerCommand == null) {
                _dbLogs.emit("\$System [SQL] ${mariadbd.name} is not a supported Android ARM64 executable.")
                return@withContext false
            }
            val installBuilder = ProcessBuilder(installerCommand)
                .directory(installed)
                .redirectErrorStream(true)
                .redirectOutput(bootstrapLog)
            installBuilder.environment()["HOME"] = runtimeHome.absolutePath
            installBuilder.environment()["TMPDIR"] = tmpDir.absolutePath
            installBuilder.environment()["LD_LIBRARY_PATH"] = listOf(
                File(installed, "lib").absolutePath,
                File(installed, "lib/plugin").absolutePath,
                context.applicationInfo.nativeLibraryDir,
                System.getenv("LD_LIBRARY_PATH").orEmpty()
            ).filter { it.isNotBlank() }.joinToString(":")
            val bootstrapResult = runBootstrapProcess(
                startProcess = {
                    installBuilder.start().also { bootstrapProcess = it }
                },
                sqlFiles = bootstrapSqlFiles,
                onProcessFinished = { process ->
                    if (bootstrapProcess === process) bootstrapProcess = null
                }
            )
            val exitCode = bootstrapResult.exitCode ?: -1
            val output = bootstrapLog.takeIf { it.isFile }?.readText().orEmpty()
            val systemDb = File(bootstrapDataDir, "mysql")
            val initialized = File(bootstrapDataDir, "mysql/global_priv.MAD").exists() ||
                File(bootstrapDataDir, "mysql/db.opt").exists() ||
                File(bootstrapDataDir, "mysql/user.MYD").exists() ||
                File(systemDb, "user.frm").exists()
            if (bootstrapResult.ioError != null || exitCode != 0 || !initialized) {
                val ioError = bootstrapResult.ioError
                if (ioError?.message.orEmpty().contains("pipe", ignoreCase = true)) {
                    _dbLogs.emit(
                        "\$System [SQL] The MariaDB bootstrap exited early ($exitCode); the SQL input could not be written (${ioError?.message.orEmpty()})."
                    )
                }
                /*
                 * `/system/bin/linker64` printing its banner ("This is
                 * /system/bin/linker64, the helper program for dynamic
                 * executables") means the launcher prefix ran the linker without
                 * a binary it accepted — the daemon never started. Say so
                 * explicitly instead of dumping the raw banner.
                 */
                val rawOutput = output.takeLast(2000)
                val cleanupOutput = if (clearBootstrapStagingDirectory(bootstrapDataDir)) {
                    ""
                } else {
                    "Could not remove incomplete bootstrap data: ${bootstrapDataDir.absolutePath}"
                }
                val friendly = if (rawOutput.contains("helper program for dynamic executables")) {
                    listOf("\$System [SQL] Android's linker refused mariadbd — the daemon never came alive. Reinstall the MariaDB runtime.", cleanupOutput)
                        .filter { it.isNotBlank() }
                        .joinToString("\n")
                } else {
                    listOf(rawOutput, ioError?.message.orEmpty(), cleanupOutput)
                        .filter { it.isNotBlank() }
                        .joinToString("\n")
                }
                _dbLogs.emit(
                    "\$System [SQL] Database initialization failed (exit $exitCode): $friendly"
                )
                // Same graceful path: an aborted bootstrap leaves the daemon
                // unusable for now, not the server. The SA-MP run continues.
                _dbLogs.emit("\$System [SQL] The database is optional for SQLite/file gamemodes.")
                return@withContext false
            }

            File(bootstrapDataDir, ".pawnmc-initialized").writeText(bundleVersionText)
            val promotion = promoteBootstrapDataDirectory(
                stagingDirectory = bootstrapDataDir,
                dataDirectory = dataDir,
                preserveExistingData = retryIncompleteBootstrap
            )
            if (!promotion.promoted) {
                _dbLogs.emit(
                    "\$System [SQL] Database initialization failed (exit -1): ${promotion.failureReason.orEmpty()}"
                )
                _dbLogs.emit("\$System [SQL] The database is optional for SQLite/file gamemodes.")
                return@withContext false
            }
            promotion.preservedDataBackup?.let { backup ->
                _dbLogs.emit("\$System [SQL] Previous database files were preserved at ${backup.absolutePath}.")
            }
            if (bootstrapAttemptMarker.exists() && !bootstrapAttemptMarker.delete()) {
                Log.w(TAG, "Could not remove bootstrap attempt marker")
            }
            if (bootstrapLog.exists() && !bootstrapLog.delete()) {
                Log.w(TAG, "Could not remove successful bootstrap log")
            }
            if (output.isNotBlank()) _dbLogs.emit(output.takeLast(2000))
        }

        _dbLogs.emit("\$System [SQL] Local database initialized.")
        true
    }

    /**
     * Creates the built-in [DEFAULT_DATABASE] once the daemon is accepting
     * connections, using the same [DatabaseManager] path as the Database Portal's
     * `create` command, then selects it with `USE` like the portal's `use` command.
     *
     * Failure is logged, never thrown: a missing default database only means the
     * user starts from an empty list, not that the whole SQL service died.
     */
    suspend fun ensureDefaultDatabase() {
        val dbManager = com.pocketsamp.server.database_handler.DatabaseManager()
        val (created, createMessage) = dbManager.createDatabase(DEFAULT_DATABASE)
        if (!created) {
            _dbLogs.emit(
                "\$System [SQL] Could not ensure default database '$DEFAULT_DATABASE': $createMessage"
            )
            return
        }
        val (used, useMessage) = dbManager.useDatabase(DEFAULT_DATABASE)
        if (used) {
            _dbLogs.emit("\$System [SQL] Default database '$DEFAULT_DATABASE' ensured and selected ($useMessage).")
        } else {
            _dbLogs.emit(
                "\$System [SQL] Default database '$DEFAULT_DATABASE' created, but 'use' failed: $useMessage"
            )
        }
    }

    fun start(scope: CoroutineScope): Boolean {
        if (isRunning) return true

        val installed = mariadbInstallRoot()
        val mariadbDir = File(context.filesDir, "mariadb")
        val runtimeHome = File(mariadbDir, "runtime-home").apply { mkdirs() }
        val mariadbdBinary = findMariadbdBinary(installed)
        val cnfFile = File(mariadbDir, "mysql_list.cnf")
        val dataDir = File(mariadbDir, "data").apply { mkdirs() }
        val tmpDir = File(mariadbDir, "tmp").apply { mkdirs() }
        val shareDir = File(installed, "share/mariadb")

        if (mariadbdBinary == null) {
            scope.launch {
                _dbLogs.emit("\$System [SQL] MariaDB daemon not found in ${installed.absolutePath}/bin.")
                val blocked = File(installed, "bin/mariadbd").takeIf { it.isFile && it.length() > 0 }
                if (blocked != null) {
                    _dbLogs.emit("\$System [SQL] Found ${blocked.absolutePath} but it will not execute.")
                }
            }
            return false
        }

        when (daemonFailure(mariadbdBinary)) {
            "BROKEN" -> {
                scope.launch {
                    _dbLogs.emit(
                        "\$System [SQL] ${mariadbdBinary.name} is not runnable (${ThirdLauncher.kindOf(mariadbdBinary).name}, ${mariadbdBinary.length() / 1024} KB) — the MariaDB extraction is probably broken. Delete the runtime folder and rerun so it downloads again."
                    )
                }
                return false
            }
            "WRONG_ARCH" -> {
                scope.launch {
                    _dbLogs.emit(
                        "\$System [SQL] MariaDB skipped: the daemon is ${ThirdLauncher.kindOf(mariadbdBinary).name} while this device runs ${android.os.Build.SUPPORTED_ABIS.take(2).joinToString(" / ")} — it cannot execute it natively. The SA-MP server still runs without SQL."
                    )
                }
                return false
            }
        }

        val socketFile = File(tmpDir, "mysql.sock")
        val pidFile = File(tmpDir, "mysql.pid")

        val guestLibs = listOf(
            File(installed, "lib").absolutePath,
            File(installed, "lib/plugin").absolutePath
        ).joinToString(":")

        val startupLog = File(mariadbDir, "startup.log")
        val daemonArgs = listOf(
            "--defaults-file=${cnfFile.absolutePath}",
            "--basedir=${installed.absolutePath}",
            "--datadir=${dataDir.absolutePath}",
            "--socket=${socketFile.absolutePath}",
            "--pid-file=${pidFile.absolutePath}",
            "--tmpdir=${tmpDir.absolutePath}",
            "--lc-messages-dir=${shareDir.absolutePath}",
            "--log-error=${startupLog.absolutePath}",
            "--bind-address=127.0.0.1",
            "--port=3306",
            "--skip-name-resolve"
        )

        val command = ThirdLauncher.command(
            binary = mariadbdBinary,
            arguments = daemonArgs,
            qemu = null,
            rootfsDir = rootfsDir(),
            guestLibraryPath = guestLibs
        )
        if (command == null) {
            scope.launch {
                _dbLogs.emit("\$System [SQL] ${mariadbdBinary.name} is not a supported Android ARM64 executable.")
            }
            return false
        }

        scope.launch {
            _dbLogs.emit(
                "\$System [SQL] Firing up ${mariadbdBinary.name} (${ThirdLauncher.kindOf(mariadbdBinary).name}) via Android linker."
            )
        }

        val env = mapOf(
            "LD_LIBRARY_PATH" to listOf(
                File(installed, "lib").absolutePath,
                File(installed, "lib/plugin").absolutePath,
                context.applicationInfo.nativeLibraryDir,
                System.getenv("LD_LIBRARY_PATH").orEmpty()
            ).filter { it.isNotBlank() }.joinToString(":"),
            "TMPDIR" to tmpDir.absolutePath,
            "HOME" to runtimeHome.absolutePath,
            "USER" to android.os.Process.myUid().toString(),
            "MYSQL_HOME" to installed.absolutePath
        )

        val started = processRunner.start(
            command = command,
            workingDir = installed,
            environment = env,
            scope = scope
        )
        if (!started) return false

        if (dbRelayJob?.isActive != true) {
            dbRelayJob = scope.launch(Dispatchers.IO) {
                processRunner.logs.collect { line ->
                    _dbLogs.tryEmit(line)
                }
            }
        }
        return true
    }

    fun stop(gracePeriodMillis: Long = 2_000L) {
        bootstrapProcess?.let { process ->
            try {
                process.destroy()
                if (process.isAlive && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                    process.destroyForcibly()
                }
            } catch (error: Exception) {
                Log.e(TAG, "Failed to stop MariaDB bootstrap process: ${error.message}", error)
            }
        }
        dbRelayJob?.cancel()
        dbRelayJob = null
        processRunner.stop(gracePeriodMillis)
        onUnavailable?.invoke()
    }
}
