package com.rvdjv.pawnmc.apps_data.data_compiler

import android.util.Log
import com.rvdjv.pawnmc.apps_data.data_compiler.Names.AUTO_ALTERNATIVE_ERROR_THRESHOLD
import com.rvdjv.pawnmc.apps_data.data_compiler.Names.SSCANF_NO_NICE_FEATURES_FLAG
import com.rvdjv.pawnmc.apps_data.data_compiler.Names.STR_PAWNCC_BINARY_NAME
import com.rvdjv.pawnmc.apps_data.data_config.AppStorage
import com.rvdjv.pawnmc.apps_data.data_config.ContentConfig
import com.rvdjv.pawnmc.apps_data.data_config.SystemNotification
import com.rvdjv.pawnmc.apps_data.data_library.LibraryStore
import com.rvdjv.pawnmc.apps_data.data_logging._compiler_store
import java.io.File
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Execution layer: loads the native library, builds the argument list, runs the
 * compiler and keeps the one-shot alternative to the other compiler version.
 *
 * The libraries themselves live in `Documents/PawnMC/library/<abi>/` (see
 * [com.rvdjv.pawnmc.apps_data.data_library.LibraryStore]); this object only resolves which
 * ABI folder the compile has to read from and routes the request through
 * [NativeBridge], which keeps one JNI surface and swaps the version underneath.
 */
@android.annotation.SuppressLint("StaticFieldLeak") // HOST holds applicationContext
object Runner {

    @Volatile
    private var INITIALIZED_VER: ContentConfig.CompilerVersion? = null

    @Volatile
    private var IS_INITIALIZED = false

    @Volatile
    private var ALT_MUTATION = false

    /**
     * Serialises native engine selection and every compile run.
     *
     * The console compile (MainViewModel) and the Developer Portal compile both run on
     * `Dispatchers.IO`; without a lock one could call `setLibraryDirectory`/`selectVersion`
     * while the other is mid-compile, swapping the loaded engine under a running job.
     * The mutex covers the whole multi-step sequence
     * (initialise -> build args -> compile -> record output), never just one field write,
     * so a thread waiting on it always observes a consistent engine.
     */
    private val compileMutex = Mutex()

    /** Host context used to find `Documents/PawnMC/library/<abi>`; null disables it. */
    @Volatile
    private var HOST: android.content.Context? = null

    /** Host context for layers that need the app storage root (JSON writer). */
    internal fun hostContext(): android.content.Context? = HOST

    /**
     * Hands the compiler layer its storage root. Called from the app entry point once
     * `Documents/PawnMC` exists, and safe to call again after a folder change.
     */
    fun attachHost(context: android.content.Context?) {
        HOST = context?.applicationContext
    }

    /** `library/<abi>` the compile is reading from, for the UI and the log. */
    fun libraryDirectory(): File? = HOST?.let { NativeBridge.libraryDirectory(it) }

    /**
     * Re-unpacks `library/<abi>/<abi>.zip` when a library is missing or has the wrong ABI.
     *
     * `LibraryStore` skips the archive when every file has the expected size and ABI,
     * so a stale compiler from another architecture is repaired without reinstalling.
     */
    private fun extractLibraries(): Boolean {
        val n_host = HOST ?: return false
        return LibraryStore.ensureExtracted(n_host, LibraryStore.deviceAbi())
    }

    /** Consecutive failed compiles of this session; a success resets it. */
    @Volatile
    private var CONSECUTIVE_FAILURES = 0

    /** Minimum failures in a row before "Explain output" is enabled automatically. */
    private const val AUTO_EXPLAIN_FAILURE_THRESHOLD = 3

    /** Matches `cannot read from file "path/with/separators.inc"` with / or \ paths. */
    private val CANNOT_READ_FROM_FILE_REGEX =
        Regex("""(?i)cannot\s+read\s+from\s+file\s+"[^"]*[/\\\\][^"]*"""")

    private val EXIT_CODE_REGEX = """^Exit code: (-?\d+)""".toRegex()
    private val ERROR_COUNT_REGEX = """(?i)(\d+)\s+errors?\.?""".toRegex()

    /** True when auto-detection and alternative switching are disabled by the user. */
    fun isForcedModeEnabled(): Boolean {
        return ContentConfig.getInstanceOrNull()?.n_forced_compiler_mode == true
    }

    /**
     * Settles the compiler version for a run.
     *
     * Forced mode always keeps the stored selection. Auto mode prefers a detected
     * nearby compiler, but a missing detection never drags the selection back to the
     * default: the stored version is kept. That silent `?: V3107` used to pin every
     * Auto run to 3.10.7 even when Settings showed 3.10.11.
     */
    internal fun compilerVersionForMode(
        forcedMode: Boolean,
        selectedVersion: ContentConfig.CompilerVersion,
        detectedVersion: ContentConfig.CompilerVersion?
    ): ContentConfig.CompilerVersion =
        if (forcedMode) selectedVersion else detectedVersion ?: selectedVersion

    /** Resets session alternative state for a new app process/session. */
    @Synchronized
    fun resetSessionState() {
        ALT_MUTATION = false
        CONSECUTIVE_FAILURES = 0
    }

    /** Runs [block] while holding the compile mutex, blocking the caller until it is free. */
    private fun <T> withCompileLock(block: () -> T): T = runBlocking {
        compileMutex.withLock { block() }
    }

    /**
     * `__addressof` handler decision, without touching storage.
     *
     * The handler treats a compile `error 17: undefined symbol "__addressof"`
     * as the signal to move from 3.10.7 to 3.10.11. It applies only when every
     * condition below holds:
     *
     *  1. the compiler mode is **Auto** (`forced == false`). The handler is the
     *     Auto-mode machine; a Forced selection is the user's own pin and is
     *     never rewritten;
     *  2. [runningVersion] is 3.10.7;
     *  3. [storedVersion] is still 3.10.7 - once the stored compiler already is
     *     3.10.11 there is nothing left to change;
     *  4. the output really carries an `undefined symbol` diagnostic for
     *     `__addressof` (`error 17`), read through [Explainer.canBindAddressOf]
     *     (the explainer's quoted/bare `undefined symbol` patterns).
     *
     * @return true when the stored compiler must move to 3.10.11.
     */
    internal fun decidesAddressOfSwitch(
        output: String,
        runningVersion: ContentConfig.CompilerVersion,
        storedVersion: ContentConfig.CompilerVersion,
        forced: Boolean
    ): Boolean {
        if (forced) return false
        if (runningVersion != ContentConfig.CompilerVersion.V3107) return false
        if (storedVersion != ContentConfig.CompilerVersion.V3107) return false
        return Explainer.canBindAddressOf(output)
    }

    /**
     * `__addressof` auto-switch (see [decidesAddressOfSwitch]).
     *
     * When the switch happens the stored version is moved to 3.10.11 and the
     * user gets the usual "restart needed" notice because the compiler changed.
     * A compiler that already is 3.10.11 is left alone.
     */
    @Synchronized
    fun bindAddressOfPolicy(output: String, runningVersion: ContentConfig.CompilerVersion) {
        if (output.isBlank()) return

        val n_config = ContentConfig.getInstanceOrNull() ?: return
        if (!decidesAddressOfSwitch(
                output,
                runningVersion,
                n_config.n_compiler_version,
                n_config.n_forced_compiler_mode
            )
        ) return

        // The setter writes both SharedPreferences and the JSON mirror in
        // Documents/PawnMC/config/, so the switch survives a restart.
        n_config.n_compiler_version = ContentConfig.CompilerVersion.V31011
        Log.i(
            "Compiler",
            "__addressof undefined symbol handled in Auto mode; " +
            "stored compiler version moved to 3.10.11"
        )
        SystemNotification.restartNeeded(
            SystemNotification.contextOrNull(),
            ContentConfig.CompilerVersion.V3107.label,
            ContentConfig.CompilerVersion.V31011.label
        )
    }

    /**
     * Stores [version] and turns Forced mode on.
     *
     * Used by the Developer Portal `switch` command and by anything else that
     * wants a version pinned: the forced flag makes Auto detection, the
     * alternative compiler and the `__addressof` policy leave the stored selection alone.
     */
    @Synchronized
    fun bindForcedContentVersion(version: ContentConfig.CompilerVersion) {
        val n_config = ContentConfig.getInstanceOrNull() ?: return
        n_config.n_compiler_version = version
        n_config.n_forced_compiler_mode = true
    }

    /** Enables the one-shot assist toggles after a failed compile. */
    private fun bindAutomaticFailureToggles(exitCode: Int, output: String) {
        val n_config = ContentConfig.getInstanceOrNull() ?: return

        if (exitCode == 0) {
            CONSECUTIVE_FAILURES = 0
            return
        }
        CONSECUTIVE_FAILURES++

        if (CONSECUTIVE_FAILURES >= AUTO_EXPLAIN_FAILURE_THRESHOLD && !n_config.n_explain_output) {
            Log.i("Compiler", "Auto-assist: enabling Explain output after $CONSECUTIVE_FAILURES consecutive failures")
            n_config.n_explain_output = true
            n_config.n_explain_auto = true
        }

        // 'Ignore case' is strictly manual: it rewrites whole folders on disk,
        // so it is never switched on automatically, not even as a one-shot
        // assist after a 'cannot read from file' failure.
    }

    /** Fast-path check without taking the lock; safe to call from any thread. */
    private fun isInitializedFor(version: ContentConfig.CompilerVersion): Boolean {
        val n_host = HOST ?: return false
        return IS_INITIALIZED && INITIALIZED_VER == version && NativeBridge.isActive(n_host, version.libraryName)
    }

    /**
     * Makes [version] the active compiler, assuming [compileMutex] is already held.
     *
     * The bridge loads once; switching versions only re-points it at another
     * `lib<version>.so` from `library/<abi>/`, so a swap no longer needs a restart.
     * When the extracted folder does not provide the version (the user deleted it, or
     * the archive was never unpacked) the call reports failure and the compile
     * returns an explicit error instead of an `UnsatisfiedLinkError`.
     *
     * Re-checks the state after the lock is acquired because another thread may have
     * prepared the same version while this caller was waiting.
     */
    private fun ensureInitializedLocked(version: ContentConfig.CompilerVersion): Boolean {
        val n_host = HOST
        if (n_host == null) {
            Log.e("Compiler", "No host context; cannot locate ${version.libraryName}")
            return false
        }
        if (isInitializedFor(version)) return true

        val n_ready = NativeBridge.prepare(n_host, version.libraryName)
        if (!n_ready) {
            Log.e(
                "Compiler",
                "${version.libraryName} is not loadable. " +
                    NativeBridge.readinessError(n_host, version.libraryName)
            )
            return false
        }

        INITIALIZED_VER = version
        IS_INITIALIZED = true
        Log.i("Compiler", "Loaded: ${version.libraryName} from ${libraryDirectory()?.absolutePath}")
        return true
    }

    /** Loaded native compiler version, or null before the first compile. */
    fun getLoadedVersion(): ContentConfig.CompilerVersion? = INITIALIZED_VER
    
    /** Snapshot of the initialised state, for callers that must not race on the flags. */
    private fun isInitialized(): Boolean = IS_INITIALIZED

    /**
     * True when switching to [requestedVersion] cannot be honoured in this process.
     *
     * A swap no longer needs a restart: every version is its own `lib<version>.so` in
     * `library/<abi>/` and the bridge only re-points at it. This stays only for the case
     * where there is no host context at all and therefore no folder to load from.
     */
    fun isRestartRequired(requestedVersion: ContentConfig.CompilerVersion): Boolean =
        HOST == null && isInitialized() && INITIALIZED_VER != requestedVersion

    /** True when the error count in [output] reaches the alternative [threshold]. */
    internal fun shouldRetryWithAlternative(output: String, threshold: Int = AUTO_ALTERNATIVE_ERROR_THRESHOLD): Boolean {
        return extractErrorCount(output) >= threshold
    }

    /** Highest error total found in compiler output. */
    internal fun extractErrorCount(output: String): Int {
        return ERROR_COUNT_REGEX.findAll(output)
            .map { it.groupValues[1].toIntOrNull() ?: 0 }
            .maxOrNull() ?: 0
    }

    /** Starts the native Pawn compiler job for the selected source file. */
    fun compile(
        sourceFile: String,
        options: List<String> = emptyList(),
        version: ContentConfig.CompilerVersion =
            ContentConfig.getInstanceOrNull()?.n_compiler_version ?: ContentConfig.CompilerVersion.V3107
    ): Pair<Int, String> = withCompileLock {
        val n_config = ContentConfig.getInstanceOrNull()
        val n_isForced = n_config?.n_forced_compiler_mode == true
        // Forced mode pins the stored selection even if a caller still passes an
        // older snapshot: the compile must run with what Settings and `switch` say.
        val n_version = n_config
            ?.takeIf { it.n_forced_compiler_mode }
            ?.n_compiler_version
            ?: version

        val n_result = compileWithVersion(sourceFile, options, n_version)
        // Pure auto-switch: forced mode never rewrites the stored version and no
        // automatic recompile happens on its own. Run on the parsed text; the
        // parse no longer drops the first line, so an `undefined "__addressof"`
        // on line one reaches the recovery here.
        bindAddressOfPolicy(n_result.second, n_version)

        if (!n_isForced && !ALT_MUTATION && shouldRetryWithAlternative(n_result.second)) {
            val n_alternativeVersion = n_version.other()
            ALT_MUTATION = true

            if (n_config != null) {
                Log.w(
                    "Compiler",
                    "fail! found: ${extractErrorCount(n_result.second)}" +
                    " errors in ${n_version.label}. " +
                    "trying ${n_alternativeVersion.label} for the next retry."
                )
                n_config.n_compiler_version = n_alternativeVersion
            }

            val n_retryResult = compileWithVersion(sourceFile, options, n_alternativeVersion)
            if (n_retryResult.first >= 0 ||
            n_retryResult.second.isNotBlank())
            {
                return@withCompileLock n_retryResult
            }
        }

        n_result
    }

    /** Runs the manual command; the same __addressof auto-switch applies. */
    fun compileManual(
        sourceFile: String,
        options: List<String>,
        version: ContentConfig.CompilerVersion
    ): Pair<Int, String> = withCompileLock {
        val n_config = ContentConfig.getInstanceOrNull()
        val n_version = if (n_config?.n_forced_compiler_mode == true) {
            n_config.n_compiler_version
        } else {
            version
        }
        val first = compileWithVersion(sourceFile, options, n_version, manualArguments = true)
        bindAddressOfPolicy(first.second, n_version)
        first
    }

    internal fun compilerArgumentsForManual(sourceFile: String, options: List<String>): List<String> =
        buildList {
            add(STR_PAWNCC_BINARY_NAME)
            add(sourceFile)
            addAll(options)
            addAll(templateDefaultIncludeArguments(sourceFile))
        }

    /**
     * Adds the template directory's `default.inc` to the include search list for the
     * starter templates only.
     *
     * `pawncc` parses `default.inc` before the script, but it looks it up in the include
     * folders (`-i`). The starters live in `Download/.Pawn-MC/template/` and their
     * `default.inc` declares `print()` / `printf()` there, so every compile of
     * `normal.pwn`, `error.pwn` or `warning.pwn` gets that folder as an include root and
     * the templates work without an `#include <console>` of their own.
     */
    internal fun templateDefaultIncludeArguments(sourceFile: String): List<String> {
        val n_source = runCatching { File(sourceFile).canonicalFile }.getOrNull() ?: return emptyList()
        val n_template = runCatching { AppStorage.pawnTemplateFile().canonicalFile }.getOrNull()
            ?: return emptyList()
        val n_templateDir = n_template.parentFile ?: return emptyList()
        if (n_source.parentFile != n_templateDir) return emptyList()
        val n_defaultInc = File(n_templateDir, AppStorage.DEFAULT_INCLUDE_FILE_NAME)
        if (!n_defaultInc.isFile) return emptyList()
        val n_flag = "-i=${ContentConfig.normalPath(n_templateDir.absolutePath)}"
        return listOf(n_flag)
    }

    internal fun compilerOptionsForVersion(
        options: List<String>,
        version: ContentConfig.CompilerVersion
    ): List<String> {
        val normalized = mutableListOf<String>()
        var hasSscanfFlag = false
        val versionSafeOptions = if (
            version == ContentConfig.CompilerVersion.V3107 &&
            options.any { ContentConfig.isO2OptimizationFlag(it) }
        ) {
            options.filterNot { ContentConfig.isOptimizationFlag(it) } + "-O=1"
        } else {
            options
        }
        versionSafeOptions.forEach { option ->
            val canonicalOption = if (option == "-D$SSCANF_NO_NICE_FEATURES_FLAG") {
                SSCANF_NO_NICE_FEATURES_FLAG
            } else option
            if (canonicalOption == SSCANF_NO_NICE_FEATURES_FLAG) {
                if (!hasSscanfFlag) normalized += canonicalOption
                hasSscanfFlag = true
            } else {
                normalized += canonicalOption
            }
        }
        // Quiet run: unless the arguments already name a verbosity level, the native
        // run is silenced behind the scenes with `-v0` (the mirror of the default in
        // `buildOptionsFor` for console-style invocations that skip the GUI options).
        if (normalized.none { ContentConfig.isVerbosityFlag(it) }) {
            normalized += "-v0"
        }
        if (version != ContentConfig.CompilerVersion.V3107) return normalized
        return normalized.filterNot { it == SSCANF_NO_NICE_FEATURES_FLAG } + SSCANF_NO_NICE_FEATURES_FLAG
    }

    internal fun compilerArgumentsForVersion(
        sourceFile: String,
        options: List<String>,
        version: ContentConfig.CompilerVersion
    ): List<String> = buildList {
        add(STR_PAWNCC_BINARY_NAME)
        add(sourceFile)
        addAll(compilerOptionsForVersion(options + templateDefaultIncludeArguments(sourceFile), version))
    }

    /** Runs the selected compiler version with the provided arguments. */
    private fun compileWithVersion(
        sourceFile: String,
        options: List<String>,
        version: ContentConfig.CompilerVersion,
        manualArguments: Boolean = false
    ): Pair<Int, String> {
        // The archive is unpacked at startup; a missing or wrong-ABI file gets one
        // repair attempt before the compile reports failure.
        // `LibraryStore` re-unpacks when a compiler library is missing or has the wrong ABI.
        var n_initialized = ensureInitializedLocked(version)
        if (!n_initialized && extractLibraries()) {
            n_initialized = ensureInitializedLocked(version)
        }
        if (!n_initialized) {
            val n_host = HOST
            val n_detail = n_host?.let {
                NativeBridge.readinessError(it, version.libraryName)
            } ?: "PawnMC has no storage context for Documents/PawnMC/library."
            return -1 to "Failed to load compiler library ${version.libraryName}. $n_detail"
        }

        Log.d("Compiler", "Compiling with: ${INITIALIZED_VER?.label}")

        // Automatic assists last exactly one compile.
        val n_config = ContentConfig.getInstanceOrNull()
        if (n_config?.n_explain_auto == true) {
            Log.i("Compiler", "Auto-assist: dropping the temporary Explain output instruction")
            n_config.n_explain_output = false
            n_config.n_explain_auto = false
        }

        // ('Ignore case' has no automatic assist anymore — see
        // bindAutomaticFailureToggles — so nothing to drop here.)

        val n_args = if (manualArguments) {
            compilerArgumentsForManual(sourceFile, options)
        } else {
            compilerArgumentsForVersion(sourceFile, options, version)
        }
        val n_startTime = System.currentTimeMillis()
        val n_output = compile(n_args.toTypedArray())
        val n_duration = System.currentTimeMillis() - n_startTime
        val n_parsedResult = parseCompilerOutput(n_output)

        // A failed compile must not leave a usable-looking .amx: the compiler can still
        // write a 0-byte (or tiny) output before reporting errors. Force it away when
        // it is smaller than the remnant threshold.
        if (n_parsedResult.first != 0) {
            runCatching { AmxToArchive.discardFailedOutput(sourceFile, options) }
                .onFailure { Log.e("Compiler", "Failed to discard failed .amx output", it) }
        }

        runCatching {
            val n_source = File(sourceFile)
            _compiler_store.record(
                ContentConfig.getInstance().applicationContextHolder(),
                _compiler_store.Entry(
                    timestamp = n_startTime,
                    sourcePath = sourceFile,
                    sourceName = n_source.name,
                    exitCode = n_parsedResult.first,
                    durationMs = n_duration,
                    compilerVersion = version.label,
                    output = n_parsedResult.second
                )
            )
        }.onFailure { Log.e("Compiler", "Failed to record compile log", it) }

        bindAutomaticFailureToggles(n_parsedResult.first, n_parsedResult.second)

        return n_parsedResult
    }

    /** Parses the compiler exit code and the text output produced by the native runner. */
    private fun parseCompilerOutput(output: String): Pair<Int, String> {
        val n_match = EXIT_CODE_REGEX.find(output)
        if (n_match == null) {
            // No exit-code banner: the raw text *is* the output. Trimming a line
            // here used to swallow the first error (an `undefined "__addressof"`
            // on line one was cut off and the recovery never saw it).
            return -1 to output
        }
        val n_exitCode = n_match.groupValues[1].toIntOrNull() ?: -1
        val n_actualOutput = output.substringAfter('\n', "")
        return n_exitCode to n_actualOutput
    }

    /** Last captured compiler output, or empty when not initialized. */
    fun getCapturedOutput(): String = if (isInitialized()) getOutput() else ""

    /** Last captured compiler errors, or empty when not initialized. */
    fun getCapturedErrors(): String = if (isInitialized()) getErrors() else ""

    private fun compile(args: Array<String>): String = NativeBridge.compile(args)
    private fun getOutput(): String = NativeBridge.getOutput()
    private fun getErrors(): String = NativeBridge.getErrors()
}