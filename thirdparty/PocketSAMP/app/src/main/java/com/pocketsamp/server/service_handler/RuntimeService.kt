package com.pocketsamp.server.service_handler

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Binder
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import com.pocketsamp.server.Locales
import com.pocketsamp.server.service_handler.database.initializeOptionalDatabase
import com.pocketsamp.server.service_handler.database.launchOptionalDatabaseInitialization
import com.pocketsamp.server.service_handler.database.OptionalDatabaseStartupResult
import com.pocketsamp.server.MainActivity
import com.pocketsamp.server.R
import com.pocketsamp.server.configuration.Reader
import com.pocketsamp.server.configuration._DirectoryManager
import com.pocketsamp.server.crash_handler.Handler
import com.pocketsamp.server.crash_handler.Manager
import com.pocketsamp.server.crash_handler.Report
import com.pocketsamp.server.engine_handler.Server
import com.pocketsamp.server.engine_handler.ThirdExtractor
import com.pocketsamp.server.engine_handler.mariadb.ThirdMariaDb
import com.pocketsamp.server.engine_handler.ThirdRuntime
import com.pocketsamp.server.database_handler.DatabaseBackupStore
import com.pocketsamp.server.database_handler.DatabaseManager
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.net.Inet4Address
import java.net.NetworkInterface
import java.text.SimpleDateFormat
import java.util.*

enum class Status {
    STOPPED,
    INITIALIZING,
    STARTING,
    RUNNING,
    STOPPING
}

class RuntimeService : Service() {

    companion object {
        const val CHANNEL_ID = "pocketsamp_active_service_v2"
        const val NOTIFICATION_ID = 7777

        const val ACTION_START = "com.pocketsamp.server.ACTION_START"
        const val ACTION_STOP = "com.pocketsamp.server.ACTION_STOP"
        @Volatile private var consoleLogSink: ((String) -> Unit)? = null
        /** Sets the PocketSAMP console persistence callback provided by the host app. */
        fun setConsoleLogSink(sink: (String) -> Unit) {
            consoleLogSink = sink
        }

        /** Called once whenever a running server actually stops (clean stop or crash). */
        @Volatile private var serverStoppedSink: (() -> Unit)? = null
        fun setServerStoppedSink(sink: (() -> Unit)?) {
            serverStoppedSink = sink
        }

        /** Fires the stop callback for a server that was running; safe to call often. */
        private fun announceServerStopped() {
            runCatching { serverStoppedSink?.invoke() }
        }

        /**
         * Captures the app context before the service starts.
         *
         * Preparation logs (`[Prepare] ...`) are appended from the hosting
         * activity while the runtime archives are still downloading — at that
         * point `onCreate` has never run and `appContext` is still null. Calling
         * this from `ServerApp.install` makes those early lines hit the journal
         * instead of silently disappearing.
         */
        fun attachEarlyContext(context: android.content.Context) {
            if (appContext == null) {
                appContext = context.applicationContext
            }
        }

        /** True while the service (and therefore the engine) is alive. */
        @Volatile
        var isServiceRunning: Boolean = false
            private set

        /** App context captured at [onCreate]; the JSONL console journal lives in its files dir. */
        @Volatile
        private var appContext: android.content.Context? = null

        /** Own journal of console lines; trimmed at startup, written per line. */
        @Volatile
        private var journalFile: java.io.File? = null

        /**
         * Journal location resolvable before the service exists.
         *
         * `MainActivity` logs `[Prepare]` lines while the runtime is still being
         * downloaded — before `RuntimeService.onCreate` has ever run — so the
         * journal path is computed straight from a context instead of relying on
         * the service having started. Without this the same preparation either
         * showed up in the console or vanished depending on whether the service
         * happened to be alive at that moment.
         */
        fun journalFileFor(context: android.content.Context): java.io.File {
            val dir = java.io.File(context.filesDir, "console_logs").apply { mkdirs() }
            return java.io.File(dir, "console.jsonl")
        }
        private val _serverStatus = MutableStateFlow(Status.STOPPED)
        val serverStatus: StateFlow<Status> = _serverStatus.asStateFlow()

        private val _isDbRunning = MutableStateFlow(false)
        val isDbRunning: StateFlow<Boolean> = _isDbRunning.asStateFlow()

        private val _logFeed = MutableStateFlow<List<String>>(emptyList())
        val logFeed: StateFlow<List<String>> = _logFeed.asStateFlow()

        private const val FALLBACK_LAN_IP = "192.168.1.186"

        /** Consecutive auto-recoveries after an OS kill; reset once the server stays up. */
        private val crashRestartAttempts = java.util.concurrent.atomic.AtomicInteger(0)
        /*
         * Single-shot recovery: after a crash the process gets exactly one retry,
         * then it is left down. Previous behaviour allowed three retries and the
         * rapid-fire restart loop kept flooding the console with copies of the
         * same failure until the user noticed.
         */
        private const val MAX_CRASH_RESTARTS = 1
        private const val RESTART_BACKOFF_MS = 2000L

        /*
         * Uptime a restored server must reach before the attempt counter may be
         * reset again. Without this a server that dies seconds after the recovery
         * restart counted as a brand-new crash: start() succeeded, the counter
         * went back to 0, the next exit took its one fresh retry — an unbounded
         * restart cycle through a "max 1 retry" rule. A crash-then-crash within
         * this window now rides the same bounded counter instead.
         */
        private const val STABLE_UPTIME_RESET_MS = 60_000L

        /** When the current (or last) engine run actually started; wall clock. */
        @Volatile
        private var lastRunStartedAtMs: Long = 0L

        /** True only when the previous run stayed up for [STABLE_UPTIME_RESET_MS]. */
        private fun previousRunWasStable(): Boolean {
            val startedAt = lastRunStartedAtMs
            return startedAt > 0 &&
                System.currentTimeMillis() - startedAt >= STABLE_UPTIME_RESET_MS
        }

        /** Marks a fresh engine launch so stability windows are measured from it. */
        fun markRunStarted() {
            lastRunStartedAtMs = System.currentTimeMillis()
        }

        /**
         * Resets the crash counter, but only when the run that just ended had
         * proven itself stable. A rapid crash right after a recovery keeps the
         * count climbing, so the bounded single-shot rule eventually wins.
         */
        private fun maybeResetCrashCounter() {
            if (previousRunWasStable()) {
                crashRestartAttempts.set(0)
            }
        }

        /** Wall-clock start of the most recent run, for the stability window. */
        val lastRunStartMs: Long get() = lastRunStartedAtMs

        private val _lanIp = MutableStateFlow(FALLBACK_LAN_IP)
        val lanIp: StateFlow<String> = _lanIp.asStateFlow()

        private val logLock = Any()

        /** Pending lines waiting for their paced screen tick. */
        private val streamingBacklog = ArrayDeque<String>()

        /**
         * Lines that belong to the samp03svr lifecycle get the
         * `[hh:mm:ss] $System [tag]` header so the console can tell them apart
         * from raw engine output. Localized strings already carrying a `$System`
         * tag just fall through to [appendLog], which grafts the timestamp on.
         */
        fun appendSystemLog(tag: String, line: String) {
            if (line.contains("\$System")) {
                appendLog(line)
                return
            }
            appendLog("[${SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())}] \$System [$tag] $line")
        }

        fun appendLog(rawLine: String) {
            // Every $System line carries an [hh:mm:ss] stamp up front; localized
            // strings arrive without one, so graft it here before anything reads it.
            ensureLogStreamer()
            val line = if (rawLine.contains("\$System") && !rawLine.startsWith("[")) {
                val marker = rawLine.indexOf("\$System")
                "[${SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())}] " + rawLine.substring(marker)
            } else rawLine
            runCatching { consoleLogSink?.invoke(line) }
            synchronized(logLock) {
                // The host (PawnMC) mirrors every line into its SQLite log via the
                // consoleLogSink installed at launch, so this module only keeps its
                // own lightweight JSONL journal — the module does not link PawnMC
                // code and cannot call the host store directly. When the service
                // has not started yet (preparation from the dashboard), resolve the
                // journal from the captured app context so early lines persist too.
                val journal = journalFile ?: appContext?.let { context ->
                    runCatching { journalFileFor(context) }.getOrNull()
                }
                journal?.let { file ->
                    runCatching { file.appendText(line.replace('\n', ' ') + "\n") }
                }
                val current = _logFeed.value.toMutableList()
                if (current.size > 500) {
                    current.removeAt(0)
                }
                current.add(line)
                _logFeed.value = current
                // Pace the on-screen stream: batch arrivals go through a backlog
                // released a few lines per tick, so a burst (bootstrap SQL output,
                // a gamemode printing at startup) scrolls readably instead of
                // flashing by in one frame.
                streamingBacklog.addLast(line)
                if (streamingBacklog.size > 200) streamingBacklog.removeFirst()
            }
        }

        /**
         * Drains [streamingBacklog] into the UI feed at a readable cadence.
         *
         * Previously this drainer was launched only from `onCreate` of the
         * foreground service. Preparation (`[Prepare]`) lines arrive from the
         * hosting Activity, usually before the service has been started even
         * once — their backlog sat there forever and the console stayed empty
         * "sometimes", depending on whether a server run had brought the service
         * up first. The drainer is now owned by the companion, started lazily on
         * the first appended line, so pacing works from the app's very first log.
         */
        private var logStreamerStarted = false
        private val streamerScope = kotlinx.coroutines.CoroutineScope(
            kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Default
        )

        fun startLogStreamer(scope: kotlinx.coroutines.CoroutineScope) {
            // Kept for compatibility with prior call sites; the internal drainer
            // is single-shot and idempotent now.
            ensureLogStreamer()
        }

        private fun ensureLogStreamer() {
            synchronized(logLock) {
                if (logStreamerStarted) return
                logStreamerStarted = true
            }
            streamerScope.launch {
                while (kotlinx.coroutines.currentCoroutineContext().isActive) {
                    kotlinx.coroutines.delay(150)
                    var released: List<String> = emptyList()
                    synchronized(logLock) {
                        if (streamingBacklog.isNotEmpty()) {
                            val count = minOf(3, streamingBacklog.size)
                            released = List(count) { streamingBacklog.removeFirst() }
                        }
                    }
                    if (released.isNotEmpty()) {
                        _streamedFeed.value = _streamedFeed.value + released
                        if (_streamedFeed.value.size > 500) {
                            _streamedFeed.value = _streamedFeed.value.takeLast(500)
                        }
                    }
                }
            }
        }

        /** Pace-limited feed the console screen subscribes to. */
        private val _streamedFeed = kotlinx.coroutines.flow.MutableStateFlow<List<String>>(emptyList())
        val streamedFeed: kotlinx.coroutines.flow.StateFlow<List<String>> = _streamedFeed.asStateFlow()

        fun clearLogs() {
            synchronized(logLock) {
                _logFeed.value = emptyList()
                _streamedFeed.value = emptyList()
                streamingBacklog.clear()
            }
        }
    }

    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private var multicastLock: WifiManager.MulticastLock? = null

    private lateinit var assetExtractor: ThirdExtractor
    private lateinit var serverEngine: Server
    private lateinit var mariaDbEngine: ThirdMariaDb
    private val databaseManager by lazy { DatabaseManager() }
    private var databaseInitializationJob: Job? = null
    private val databaseInitializationGeneration = java.util.concurrent.atomic.AtomicInteger(0)

    inner class LocalBinder : Binder() {
        fun getService(): Service = this@RuntimeService
    }

    private val binder = LocalBinder()

    /** Whether [startForeground] already ran; guards the one-shot call Android requires. */
    @Volatile
    private var isForeground = false

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onCreate() {
        super.onCreate()
        appContext = applicationContext
        _isDbRunning.value = false
        journalFile = runCatching {
            journalFileFor(applicationContext).also { file ->
                // Keep the journal bounded: older lines are the host's SQLite store's
                // job, this file only has to survive a session.
                if (file.isFile && file.length() > 512 * 1024) file.delete()
            }
        }.getOrNull()
        isServiceRunning = true
        createNotificationChannel()
        startLogStreamer(serviceScope)

        // Best-effort shield against the Android 12+ phantom process killer before
        // any child is ever spawned; silently a no-op where the shell refuses us.
        serviceScope.launch(Dispatchers.IO) {
            com.pocketsamp.server.engine_handler.safety.PhantomGuard.harden(applicationContext) { note ->
                appendSystemLog("Runtime", note)
            }
        }

        assetExtractor = ThirdExtractor(this)
        serverEngine = Server(this)
        mariaDbEngine = ThirdMariaDb(this)
        mariaDbEngine.onUnavailable = { _isDbRunning.value = false }

        /*
         * Handle process termination (e.g. Android Phantom Process Killer / OOM)
         */
        serverEngine.onExit = { exitCode ->
            val prefs = getSharedPreferences("pocketsamp_prefs", Context.MODE_PRIVATE)
            val shouldBeRunning = prefs.getBoolean("server_running_state", false)
            fun t(key: String): String = Locales.text(Locales.current, key)

            // 137 = SIGKILL (Phantom Process Killer / OOM); 139 = SIGSEGV, which
            // on emulated QEMU-i386 runs is nearly always the same OS-side kill
            // surfacing as a faulted exit — both carry the recovery advice.
            if (exitCode == 137 || exitCode == 139) {
                appendLog("\$System [Warning] Android's Phantom Process Killer / OOM has terminated the server process (exit 137).")
                appendLog("** What can I do?")
                appendLog(" * Lock PocketSAMP in Recents so it does not get frozen.")
                appendLog(" * Turn on \"Disable child process restrictions\" in Developer options.")
                appendLog(" * In the SA-MP launcher, connect to 127.0.0.1:7777 (localhost).")
                if (exitCode == 139) {
                    appendLog(" * Code 139 (segfault) under QEMU usually traces to the same: the system killed it, not your gamemode.")
                }
                updateNotification(t("notify.exit137"))
            } else {
                appendLog("\$System [Exit] SA-MP server left, code $exitCode")
                // Surface the tail of server_log.txt right after the exit line:
                // an SA-MP exit code 1 always has a reason in the log (a missing
                // gamemode, a plugin that failed to load) and showing only the
                // code left the user guessing why the server bailed out.
                val logTail = runCatching {
                    val logFile = File(_DirectoryManager.getServerDirectory(applicationContext), "server_log.txt")
                    if (logFile.isFile) {
                        logFile.readLines().takeLast(12).joinToString("\n")
                    } else {
                        ""
                    }
                }.getOrDefault("")
                if (logTail.isNotBlank()) {
                    appendLog("\$System [Exit] Tail of server_log.txt (most likely culprit):")
                    logTail.lines().forEach { appendLog(it) }
                }
                updateNotification(t("notify.stopped").replace("{code}", exitCode.toString()))
            }

            // Only the OS killing the process (SIGKILL -> 137, or SIGSEGV -> 139
            // which on the QEMU run usually traces back to the same OS-side kill)
            // is auto-recovered. A server that exits cleanly on its own
            // (code 1 and friends) must stay down: blindly restarting turned every
            // crash into an endless restart loop.
            val osKilled = exitCode == 137 || exitCode == 139
            if (shouldBeRunning && osKilled) {
                // Before the automatic restart runs, inspect `server_log.txt` for the
                // SA-MP default-password warning and, when it is present, replace the
                // stock `rcon_password changeme` with a generated CRC32 value.
                // Otherwise the restart would relaunch the engine only for it to quit
                // again on the very same check.
                runCatching {
                    val guarded = com.pocketsamp.server.engine_handler.safety.RconPasswordGuard
                        .guardOnUnexpectedShutdown(
                            _DirectoryManager.getServerDirectory(applicationContext)
                        )
                    if (guarded) {
                        appendLog(
                            "\$System [Config] Default rcon_password detected in server_log.txt; " +
                                "replaced it with a generated CRC32 password before restarting."
                        )
                    }
                }.onFailure {
                    appendLog("\$System [Config] RCON password guard failed: ${it.message.orEmpty()}")
                }
                // Bound the recovery: each consecutive kill backs off longer and
                // after several in a row the server is left stopped instead of
                // relaunching forever. The counter is NOT reset blindly: a server
                // that dies again within the stability window is still part of
                // the same failure streak, which is what stops the old pattern of
                // one retry surviving forever because every quick re-start reset it.
                maybeResetCrashCounter()
                val attempts = crashRestartAttempts.incrementAndGet()
                if (attempts > MAX_CRASH_RESTARTS) {
                    appendLog("\$System [Restore] The system keeps killing it. Auto-recovery stopped — start manually from Home.")
                    prefs.edit().putBoolean("server_running_state", false).apply()
                    _serverStatus.value = Status.STOPPED
                    serviceScope.launch { stopDatabase() }
                } else {
                    appendLog("\$System [Restore] Bringing it back in 2 seconds...")
                    serviceScope.launch {
                        delay(RESTART_BACKOFF_MS * attempts)
                        if (prefs.getBoolean("server_running_state", false) && !serverEngine.isRunning) {
                            try {
                                if (serverEngine.start(serviceScope)) {
                                    // No counter reset here: the restored run only
                                    // earns a reset once it proves stable (see
                                    // maybeResetCrashCounter, checked on the NEXT exit).
                                    markRunStarted()
                                    updateNotification(t("notify.active").replace("{ip}", _lanIp.value))
                                    appendLog("\$System [Restore] Back up again. Smooth sailing.")
                                } else {
                                    prefs.edit().putBoolean("server_running_state", false).apply()
                                    _serverStatus.value = Status.STOPPED
                                    stopDatabase()
                                }
                            } catch (e: Exception) {
                                appendLog("\$System [Restore] Nope, could not: ${e.message.orEmpty()}")
                                _serverStatus.value = Status.STOPPED
                                stopDatabase()
                            }
                        }
                    }
                }
            } else {
                _serverStatus.value = Status.STOPPED
                serviceScope.launch { stopDatabase() }
            }
        }

        /*
         * Stream logs from engines asynchronously without blocking UI thread
         */
        serviceScope.launch(Dispatchers.Default) {
            serverEngine.serverLogs.collect { appendLog(it) }
        }
        serviceScope.launch(Dispatchers.Default) {
            mariaDbEngine.dbLogs.collect { appendLog(it) }
        }

        updateLanIp()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val prefs = getSharedPreferences("pocketsamp_prefs", Context.MODE_PRIVATE)
        if (intent == null) {
            /*
             * Recreated by Android OS after extreme memory pressure
             */
            val shouldBeRunning = prefs.getBoolean("server_running_state", false)
            if (shouldBeRunning && _serverStatus.value != Status.RUNNING) {
                Log.i("Service", "Restoring server execution following OS process recreation.")
                startServers()
            }
            return START_STICKY
        }

        when (intent.action) {
            ACTION_START -> {
                prefs.edit().putBoolean("server_running_state", true).apply()
                // A deliberate user start is a clean slate: the bounded recovery
                // budget belongs to the crash streak, not to this fresh launch.
                markRunStarted()
                crashRestartAttempts.set(0)
                startServers()
            }
            ACTION_STOP -> {
                prefs.edit().putBoolean("server_running_state", false).apply()
                stopServers()
            }
        }
        return START_STICKY
    }

    /**
     * Initializes MariaDB and waits for it to become ready before the SA-MP
     * server launches, so a gamemode that needs a database connection on start
     * does not find the database still warming up.
     *
     * MariaDB stays optional: a failed or unavailable database only closes SQL
     * access, it never blocks the game server from starting.
     */
    private suspend fun startDatabaseInitialization() {
        val generation = databaseInitializationGeneration.incrementAndGet()
        _isDbRunning.value = false
        appendLog("\$System [SQL] Warming MariaDB (MySQL)...")
        // Track the warm-up so stopDatabase/onDestroy can still cancel it, then
        // await its result so the server only starts once MariaDB is ready.
        databaseInitializationJob?.cancel()
        val job = serviceScope.launch {
            val result = initializeOptionalDatabase(
                initialize = {
                    mariaDbEngine.stop()
                    mariaDbEngine.initializeIfNeeded(serviceScope)
                },
                start = { mariaDbEngine.start(serviceScope) },
                awaitReady = { awaitDatabaseReady() },
                stop = { withContext(Dispatchers.IO) { mariaDbEngine.stop() } }
            )
            if (databaseInitializationGeneration.get() != generation) return@launch
            _isDbRunning.value = result.available
            if (result.available) {
                // Create the built-in database only once the daemon accepts connections,
                // so it exists before the user ever runs their own `create` command.
                mariaDbEngine.ensureDefaultDatabase()
                // A rolling backup left in Documents/PawnMC/storage/database/ from the
                // last imported database is re-applied on every startup, so the data
                // survives an app restart without the user typing `import` again.
                val documentsDir = _DirectoryManager.getDocumentsPawnMcDir()
                val restored = DatabaseBackupStore.restoreOnStartup(documentsDir, databaseManager)
                if (restored != null) {
                    if (restored.first) {
                        appendLog("\$System [SQL] Backup restored from Documents/PawnMC/storage/database/: ${restored.second}")
                    } else {
                        appendLog("\$System [SQL] Could not restore the database backup: ${restored.second}")
                    }
                }
                // Say so explicitly: the console previously stopped at "Firing up
                // mariadbd", which made it impossible to tell a ready database
                // from one that failed. The port is the one the daemon listens on.
                appendLog("\$System [SQL] MariaDB is ready on 127.0.0.1:3306.")
            } else {
                val reason = result.failureReason
                appendLog(
                    if (reason.isNullOrBlank()) {
                        "\$System [SQL] Local database is down; SQL access closed."
                    } else {
                        "\$System [SQL] Local database is down; SQL access closed: $reason"
                    }
                )
            }
        }
        databaseInitializationJob = job
        // Wait for the database attempt before starting the server; join() is
        // cancellable, so a stop/onDestroy still aborts the wait immediately.
        job.join()
    }

    private suspend fun awaitDatabaseReady(): Boolean {
        var lastFailureReason: String? = null
        var daemonExited = false
        val ready = withTimeoutOrNull(15_000L) {
            while (mariaDbEngine.isRunning) {
                val connection = databaseManager.checkServerConnection()
                if (connection.available) return@withTimeoutOrNull true
                lastFailureReason = connection.failureReason
                delay(300)
            }
            // The loop only ends without a timeout when the daemon process is gone:
            // it died right after "Firing up mariadbd". Remember that so the message
            // below is not a silent return.
            daemonExited = true
            false
        }
        if (ready != true) {
            if (!lastFailureReason.isNullOrBlank()) {
                appendLog(
                    "\$System [SQL] Could not connect to MariaDB: ${lastFailureReason.orEmpty()}"
                )
            }
            if (daemonExited) {
                appendLog("\$System [SQL] mariadbd exited before it became ready.")
            }
            // The daemon writes its stderr to `startup.log` (--log-error), so a real
            // startup failure never reached the console; show its tail when the
            // probe timed out or the daemon died instead of leaving only the
            // generic message.
            val startupTail = runCatching {
                val logFile = File(applicationContext.filesDir, "mariadb/startup.log")
                if (logFile.isFile) logFile.readLines().takeLast(8).joinToString("\n").trim() else ""
            }.getOrDefault("")
            if (startupTail.isNotBlank()) {
                appendLog("\$System [SQL] mariadbd startup log:\n$startupTail")
            }
        }
        return ready == true
    }

    private suspend fun stopDatabase() {
        databaseInitializationGeneration.incrementAndGet()
        val initialization = databaseInitializationJob
        databaseInitializationJob = null
        initialization?.cancel()
        var cleanupFailure: String? = null
        try {
            withContext(Dispatchers.IO) { mariaDbEngine.stop() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            cleanupFailure = error.message ?: error.javaClass.simpleName
        }
        if (initialization != null) {
            val joined = withTimeoutOrNull(3_000L) {
                initialization.join()
                true
            } == true
            if (!joined) cleanupFailure = "Database initialization did not stop in time"
        }
        _isDbRunning.value = false
        if (!cleanupFailure.isNullOrBlank()) {
            appendLog("\$System [SQL] Local database is down; SQL access closed: $cleanupFailure")
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        Log.i("Service", "App task closed; keeping PocketSAMP server active in foreground.")
    }

    private fun startServers() {
        if (_serverStatus.value != Status.STOPPED) {
            appendSystemLog("Runtime", "Start request ignored; service status is ${_serverStatus.value}.")
            return
        }

        fun t(key: String): String = Locales.text(Locales.current, key)
        val serverDirectory = _DirectoryManager.getServerDirectory(applicationContext)
        // No server.cfg yet: the runner writes the shipped defaults once, so the first
        // start of a fresh folder is not refused.
        if (!File(serverDirectory, "server.cfg").isFile) {
            runCatching { Reader.ensureDefaultConfig(serverDirectory) }
                .onSuccess { appendLog("\$System [Config] server cfg was missing, wrote it with the PocketSAMP/PawnMC Runner defaults.") }
                .onFailure {
                    appendLog("\$System [Runtime] server cfg is not here: ${serverDirectory.absolutePath}")
                    appendLog("\$System [Runtime] Make sure the folder has a valid SA-MP gamemode, or set it in the Config tab.")
                    getSharedPreferences("pocketsamp_prefs", Context.MODE_PRIVATE)
                        .edit().putBoolean("server_running_state", false).apply()
                    _serverStatus.value = Status.STOPPED
                    stopSelf()
                    return
                }
        }
        // Fresh console for a deliberate user start: drop the previous run's
        // replayed lines. Preparation lines arriving earlier this session are
        // preserved here (clearLogs is only called from the explicit clear), so
        // the `[Prepare]` narration is not erased the moment the engine begins.
        serverEngine.resetLogHistory()
        _serverStatus.value = Status.STARTING
        acquireLocks()

        val notif = buildNotification(t("notify.starting"))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            var serviceType = ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                serviceType = serviceType or ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            }
            startForeground(NOTIFICATION_ID, notif, serviceType)
        } else {
            startForeground(NOTIFICATION_ID, notif)
        }
        isForeground = true

        serviceScope.launch {
            try {
                // Download the runtime archives, then unpack each one.
                if (!assetExtractor.isExtracted()) {
                    _serverStatus.value = Status.INITIALIZING
                    appendLog("\$System [Prepare] Prepping the runtime archives...")

                    val runtime = ThirdRuntime(applicationContext)
                    if (!ThirdRuntime.isComplete(applicationContext)) {
                        if (!_DirectoryManager.hasStoragePermission(applicationContext)) {
                            appendLog("\$System [Prepare] Storage permission needed to grab the runtime files.")
                            _serverStatus.value = Status.STOPPED
                            return@launch
                        }
                        runtime.sync { line -> appendSystemLog("Prepare", line) }
                    }

                    if (!ThirdRuntime.isComplete(applicationContext)) {
                        appendLog("\$System [Prepare] Runtime archives did not download — check the connection and retry.")
                        _serverStatus.value = Status.STOPPED
                        return@launch
                    }
                }

                /*
                 * Do not launch the engine on a half-prepared runtime. The hosting
                 * activity prepares the archives in parallel and logs its own
                 * "Persiapan beres!" — the service appending another one right after
                 * looked like a restart, and every request that arrived before
                 * extraction finished started the engine against files that were
                 * still being unpacked (or not staged yet), which is where the
                 * repeated "cannot run program ... Permission denied" burst came
                 * from. One extra prepare line at most, from this side only.
                 */
                if (!assetExtractor.isExtracted()) {
                    appendLog("\$System [Prepare] Runtime is incomplete; missing archives retry on next start.")
                    // Name the essential file(s) that disappeared so the user knows
                    // exactly what to restore manually instead of only "incomplete".
                    assetExtractor.reportMissingCriticalFiles { line -> appendLog(line) }
                    getSharedPreferences("pocketsamp_prefs", Context.MODE_PRIVATE)
                        .edit().putBoolean("server_running_state", false).apply()
                    _serverStatus.value = Status.STOPPED
                    releaseLocks()
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    return@launch
                }

                startDatabaseInitialization()

                updateNotification(t("log.launching"))
                if (!serverEngine.start(serviceScope)) {
                    val reason = serverEngine.lastStartFailure
                    val detail = if (reason.isNullOrBlank()) "" else " ($reason)"
                    appendLog("\$System [Runtime] The server refused to start. Check its files and runtime in the folder." + detail)
                    /*
                     * The refusal above only says "it did not start"; the engine
                     * streams the precise cause (translator missing vs. not
                     * executable) on its own flow, which is collected on another
                     * coroutine. Give those lines a beat to land before the
                     * service stops, so they are not cut off mid-queue.
                     */
                    delay(400)
                    stopDatabase()
                    getSharedPreferences("pocketsamp_prefs", Context.MODE_PRIVATE)
                        .edit().putBoolean("server_running_state", false).apply()
                    _serverStatus.value = Status.STOPPED
                    releaseLocks()
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    return@launch
                }
                delay(1000)

                if (!serverEngine.isRunning) {
                    getSharedPreferences("pocketsamp_prefs", Context.MODE_PRIVATE)
                        .edit().putBoolean("server_running_state", false).apply()
                    stopDatabase()
                    _serverStatus.value = Status.STOPPED
                    releaseLocks()
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    return@launch
                }
                _serverStatus.value = Status.RUNNING
                // Stability window starts here: a run that lives this long earns a
                // fresh recovery budget the next time something kills it.
                markRunStarted()
                updateLanIp()
                updateNotification(t("notify.active").replace("{ip}", _lanIp.value))
                appendLog("\$System [Server] Everything is up. Hop in at ${_lanIp.value}:7777")

            } catch (e: Exception) {
                val errorDetails = e.message ?: e.javaClass.simpleName
                appendLog("\$System [Server] Did not fire up: $errorDetails")
                Log.e("Service", "Startup error", e)
                stopDatabase()

                try {
                    val timestamp = System.currentTimeMillis()
                    val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
                    val sw = StringWriter()
                    e.printStackTrace(PrintWriter(sw))
                    Manager.saveCrash(
                        this@RuntimeService,
                        Report(
                            id = UUID.randomUUID().toString().substring(0, 8),
                            timestamp = timestamp,
                            formattedDate = dateFormat.format(Date(timestamp)),
                            exceptionClass = e.javaClass.name,
                            message = e.message,
                            threadName = Thread.currentThread().name,
                            deviceInfo = Handler.getDeviceInfo(this@RuntimeService),
                            stackTrace = sw.toString()
                        )
                    )
                } catch (ignored: Exception) {
                }

                _serverStatus.value = Status.STOPPED
                announceServerStopped()
                stopForeground(STOP_FOREGROUND_REMOVE)
            }
        }
    }

    private fun stopServers() {
        val prefs = getSharedPreferences("pocketsamp_prefs", Context.MODE_PRIVATE)
        prefs.edit().putBoolean("server_running_state", false).apply()
        _serverStatus.value = Status.STOPPING
        serviceScope.launch {
            appendLog("\$System [Server] Powering down the SA-MP server...")
            serverEngine.stop()
            appendLog("\$System [SQL] Powering down MariaDB...")
            stopDatabase()
            _serverStatus.value = Status.STOPPED
            releaseLocks()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            appendLog("\$System [Server] Done, the server shut down clean.")
            announceServerStopped()
        }
    }

    private fun updateLanIp() {
        var detected: String? = null
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces()
            while (interfaces.hasMoreElements()) {
                val networkInterface = interfaces.nextElement()
                if (networkInterface.isLoopback || !networkInterface.isUp) continue

                val addresses = networkInterface.inetAddresses
                while (addresses.hasMoreElements()) {
                    val address = addresses.nextElement()
                    if (address is Inet4Address && !address.isLoopbackAddress) {
                        detected = address.hostAddress
                        break
                    }
                }
                if (!detected.isNullOrBlank()) break
            }
        } catch (e: Exception) {
            detected = null
        }
        _lanIp.value = sanitizeLanIp(detected)
    }

    /**
     * Keeps the LAN card distinct from the local card on the dashboard: a loopback, localhost,
     * wildcard or empty detection is never shown as the LAN address.
     */
    private fun sanitizeLanIp(candidate: String?): String {
        val value = candidate?.trim().orEmpty()
        val isLocalOnly = value.isEmpty() ||
            value.equals("localhost", ignoreCase = true) ||
            value == "127.0.0.1" ||
            value == "0.0.0.0" ||
            value == "::1" ||
            value == "::" ||
            value.startsWith("127.", ignoreCase = true)
        return if (isLocalOnly) FALLBACK_LAN_IP else value
    }

    private fun acquireLocks() {
        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "PocketSAMP::CpuWakeLock").apply {
            setReferenceCounted(false)
            acquire(12 * 60 * 60 * 1000L) /* 12 hours max safety timeout */
        }

        val wifiManager = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager

        /*
         * 1. Wi-Fi Lock with High Performance (keeps Wi-Fi active in background; LOW_LATENCY is deactivated by Android when app leaves foreground)
         */
        @Suppress("DEPRECATION")
        wifiLock = wifiManager.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "PocketSAMP::WifiLock").apply {
            setReferenceCounted(false)
            acquire()
        }

        /*
         * 2. Multicast Lock - Prevents Android Wi-Fi chipset from dropping incoming UDP query packets
         */
        try {
            multicastLock = wifiManager.createMulticastLock("PocketSAMP::MulticastLock").apply {
                setReferenceCounted(false)
                acquire()
            }
        } catch (e: Exception) {
            Log.w("Service", "MulticastLock warning: ${e.message}")
        }
    }

    private fun releaseLocks() {
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null

        wifiLock?.let { if (it.isHeld) it.release() }
        wifiLock = null

        multicastLock?.let { if (it.isHeld) it.release() }
        multicastLock = null
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = Locales.text(Locales.current, "notify.channel.desc")
            setShowBadge(true)
            setSound(null, null)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(contentText: String): Notification {
        val pendingIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stopIntent = PendingIntent.getService(
            this, 1,
            Intent(this, RuntimeService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(Locales.text(Locales.current, "notify.title"))
            .setContentText(contentText)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                Locales.text(Locales.current, "notify.stop"),
                stopIntent
            )
            .build()
    }

    private fun updateNotification(text: String) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification(text))
    }

    override fun onDestroy() {
        isServiceRunning = false
        isForeground = false
        databaseInitializationGeneration.incrementAndGet()
        databaseInitializationJob?.cancel()
        if (::mariaDbEngine.isInitialized) mariaDbEngine.stop(gracePeriodMillis = 300L)
        serviceScope.cancel()
        releaseLocks()
        super.onDestroy()
    }
}