package com.pocketsamp.server.engine_handler

import android.content.Context
import android.util.Log
import com.pocketsamp.server.Locales
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.io.File
import java.io.IOException

class ThirdMariaDb(private val context: Context) {

    private fun t(key: String): String = Locales.text(Locales.current, key)

    companion object {
        private const val TAG = "MariaDb"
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
                t("log.mdb.init.failed")
                    .replace("{code}", "-1")
                    .replace("{output}", "Could not create MariaDB temporary directory: ${tmpDir.absolutePath}")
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
            _dbLogs.emit(t("log.mdb.version.missing"))
            return@withContext false
        }
        val bundleVersionText = try {
            bundleVersionFile.readText().trim()
        } catch (e: IOException) {
            _dbLogs.emit(t("log.mdb.version.read.failed").replace("{reason}", e.message.orEmpty()))
            return@withContext false
        }
        val bundleVersion = versionParts(bundleVersionText)
        if (bundleVersion == null) {
            _dbLogs.emit(t("log.mdb.version.unknown").replace("{version}", bundleVersionText))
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
                    _dbLogs.emit(t("log.mdb.version.read.failed").replace("{reason}", e.message.orEmpty()))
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
                    _dbLogs.emit(t("log.mdb.version.unknown.existing"))
                    return@withContext false
                }
            } else {
                existingVersionKnown = true
                if (compareVersions(recordedVersion, bundleVersion) > 0) {
                    _dbLogs.emit(
                        t("log.mdb.version.downgrade")
                            .replace("{existing}", existingVersionText.orEmpty())
                            .replace("{bundle}", bundleVersionText)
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
            _dbLogs.emit(t("log.mdb.data.incomplete"))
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
                    _dbLogs.emit(t("log.mdb.nobin"))
                    _dbLogs.emit(t("log.mdb.nobin.note"))
                } else {
                    _dbLogs.emit(t("log.mdb.daemon.notfound").replace("{dir}", binDir.absolutePath))
                }
                _dbLogs.emit(t("log.mdb.optional"))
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
                        t("log.mdb.daemon.invalid")
                            .replace("{name}", mariadbd.name)
                            .replace("{size}", (mariadbd.length() / 1024).toString())
                            .replace("{kind}", ThirdLauncher.kindOf(mariadbd).name)
                    )
                    _dbLogs.emit(t("log.mdb.optional"))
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
                        t("log.mdb.daemon.wrongarch")
                            .replace("{kind}", ThirdLauncher.kindOf(mariadbd).name)
                            .replace("{abis}", android.os.Build.SUPPORTED_ABIS.take(2).joinToString(" / "))
                    )
                    _dbLogs.emit(t("log.mdb.optional"))
                    return@withContext false
                }
            }

            val runtimeHome = File(mariadbDir, "runtime-home")
            if (!runtimeHome.isDirectory && !runtimeHome.mkdirs()) {
                _dbLogs.emit(
                    t("log.mdb.init.failed")
                        .replace("{code}", "-1")
                        .replace("{output}", "Could not create MariaDB runtime home: ${runtimeHome.absolutePath}")
                )
                return@withContext false
            }
            val bootstrapSqlFiles = mariaDbBootstrapSqlFiles(installed)
            val missingSqlFile = bootstrapSqlFiles.firstOrNull { !it.isFile }
            if (missingSqlFile != null) {
                _dbLogs.emit(
                    t("log.mdb.bootstrap.sql.missing")
                        .replace("{path}", missingSqlFile.absolutePath)
                )
                return@withContext false
            }
            val bootstrapDataDir = File(mariadbDir, "data.bootstrap")
            if (!clearBootstrapStagingDirectory(bootstrapDataDir)) {
                _dbLogs.emit(
                    t("log.mdb.init.failed")
                        .replace("{code}", "-1")
                        .replace("{output}", "Could not clear previous bootstrap staging data: ${bootstrapDataDir.absolutePath}")
                )
                return@withContext false
            }
            if (!bootstrapDataDir.mkdirs() && !bootstrapDataDir.isDirectory) {
                _dbLogs.emit(
                    t("log.mdb.init.failed")
                        .replace("{code}", "-1")
                        .replace("{output}", "Could not create bootstrap staging directory: ${bootstrapDataDir.absolutePath}")
                )
                return@withContext false
            }
            bootstrapAttemptMarker.writeText(bundleVersionText)

            val pluginDir = File(installed, "lib/plugin")
            if (!pluginDir.isDirectory && !pluginDir.mkdirs()) {
                _dbLogs.emit(
                    t("log.mdb.init.failed")
                        .replace("{code}", "-1")
                        .replace("{output}", "Could not create MariaDB plugin directory: ${pluginDir.absolutePath}")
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
                _dbLogs.emit(t("log.mdb.runtime.invalid").replace("{name}", mariadbd.name))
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
                        t("log.mdb.init.brokenpipe")
                            .replace("{code}", exitCode.toString())
                            .replace("{reason}", ioError?.message.orEmpty())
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
                    listOf(t("log.mdb.init.linkerbanner"), cleanupOutput)
                        .filter { it.isNotBlank() }
                        .joinToString("\n")
                } else {
                    listOf(rawOutput, ioError?.message.orEmpty(), cleanupOutput)
                        .filter { it.isNotBlank() }
                        .joinToString("\n")
                }
                _dbLogs.emit(
                    t("log.mdb.init.failed")
                        .replace("{code}", exitCode.toString())
                        .replace("{output}", friendly)
                )
                // Same graceful path: an aborted bootstrap leaves the daemon
                // unusable for now, not the server. The SA-MP run continues.
                _dbLogs.emit(t("log.mdb.optional"))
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
                    t("log.mdb.init.failed")
                        .replace("{code}", "-1")
                        .replace("{output}", promotion.failureReason.orEmpty())
                )
                _dbLogs.emit(t("log.mdb.optional"))
                return@withContext false
            }
            promotion.preservedDataBackup?.let { backup ->
                _dbLogs.emit(t("log.mdb.data.backup").replace("{path}", backup.absolutePath))
            }
            if (bootstrapAttemptMarker.exists() && !bootstrapAttemptMarker.delete()) {
                Log.w(TAG, "Could not remove bootstrap attempt marker")
            }
            if (bootstrapLog.exists() && !bootstrapLog.delete()) {
                Log.w(TAG, "Could not remove successful bootstrap log")
            }
            if (output.isNotBlank()) _dbLogs.emit(output.takeLast(2000))
        }

        _dbLogs.emit(t("log.mdb.initialized"))
        true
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
                _dbLogs.emit(t("log.mdb.daemon.missing").replace("{dir}", installed.absolutePath))
                val blocked = File(installed, "bin/mariadbd").takeIf { it.isFile && it.length() > 0 }
                if (blocked != null) {
                    _dbLogs.emit(t("log.mdb.notexecutable").replace("{path}", blocked.absolutePath))
                }
            }
            return false
        }

        when (daemonFailure(mariadbdBinary)) {
            "BROKEN" -> {
                scope.launch {
                    _dbLogs.emit(
                        t("log.mdb.daemon.invalid")
                            .replace("{name}", mariadbdBinary.name)
                            .replace("{size}", (mariadbdBinary.length() / 1024).toString())
                            .replace("{kind}", ThirdLauncher.kindOf(mariadbdBinary).name)
                    )
                }
                return false
            }
            "WRONG_ARCH" -> {
                scope.launch {
                    _dbLogs.emit(
                        t("log.mdb.daemon.wrongarch")
                            .replace("{kind}", ThirdLauncher.kindOf(mariadbdBinary).name)
                            .replace("{abis}", android.os.Build.SUPPORTED_ABIS.take(2).joinToString(" / "))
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

        val daemonArgs = listOf(
            "--defaults-file=${cnfFile.absolutePath}",
            "--basedir=${installed.absolutePath}",
            "--datadir=${dataDir.absolutePath}",
            "--socket=${socketFile.absolutePath}",
            "--pid-file=${pidFile.absolutePath}",
            "--tmpdir=${tmpDir.absolutePath}",
            "--lc-messages-dir=${shareDir.absolutePath}",
            "--bind-address=127.0.0.1",
            "--port=3306",
            "--user=${android.os.Process.myUid()}"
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
                _dbLogs.emit(t("log.mdb.runtime.invalid").replace("{name}", mariadbdBinary.name))
            }
            return false
        }

        scope.launch {
            _dbLogs.emit(
                t("log.mdb.launching")
                    .replace("{name}", mariadbdBinary.name)
                    .replace("{kind}", ThirdLauncher.kindOf(mariadbdBinary).name)
                    .replace("{mode}", "Android linker")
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
