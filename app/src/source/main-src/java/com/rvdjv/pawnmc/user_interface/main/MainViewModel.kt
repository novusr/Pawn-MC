package com.rvdjv.pawnmc.user_interface.main
import com.rvdjv.pawnmc.apps_data.data_logging.PawnMcFault
import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import java.io.FileOutputStream
import java.io.IOException
import com.rvdjv.pawnmc.apps_data.data_compiler.CaseConversion
import com.rvdjv.pawnmc.apps_data.data_compiler.Compiler
import com.rvdjv.pawnmc.apps_data.data_compiler.AmxToArchive
import com.rvdjv.pawnmc.apps_data.data_compiler.CompileBanter
import com.rvdjv.pawnmc.apps_data.data_compiler.Runner
import com.rvdjv.pawnmc.apps_data.data_config.ContentConfig
import com.rvdjv.pawnmc.apps_data.data_config.AppStorage
import com.rvdjv.pawnmc.apps_data.data_logging.ConsoleLogFormatter
import com.rvdjv.pawnmc.apps_data.data_logging._log_export
import com.rvdjv.pawnmc.user_interface.editor.workspace.SourceStaging
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Builds the raw (unformatted) device/compiler info lines shown as the initial
 * console output, mirroring the device info block that `_log_export` writes into
 * `.log` exports. Closed by the caller with `=== End startup ===` when the
 * startup report is appended.
 */
fun initialOutputDeviceInfoLines(context: Context?, config: ContentConfig, timestamp: Long = System.currentTimeMillis()): List<String> = buildList {
    val stamp = java.text.SimpleDateFormat("yyyy/MM/dd HH:mm", java.util.Locale.getDefault()).format(java.util.Date(timestamp))
    add("[$stamp]")
    add("Compiler Version: ${config.n_compiler_version.label}")
    val appVersion = context?.let { appContext ->
        runCatching { appContext.packageManager.getPackageInfo(appContext.packageName, 0).versionName }
            .getOrNull()
    }
    add("App Version: ${appVersion ?: "unknown"}")
    add("Compiler Mode: ${if (config.n_forced_compiler_mode) "Forced" else "Auto"}")
    add("Device Info:")
    add("    Device: ${Build.MANUFACTURER} ${Build.MODEL}")
    add("    Brand: ${Build.BRAND} | Product: ${Build.PRODUCT} | Device: ${Build.DEVICE}")
    add("    Board: ${Build.BOARD} | Hardware: ${Build.HARDWARE}")
    add("    Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) | Build: ${Build.ID}")
    add("    ABIs: ${Build.SUPPORTED_ABIS.joinToString(", ")}")
    add("    CPU Cores: ${Runtime.getRuntime().availableProcessors()} | Max Heap: ${Runtime.getRuntime().maxMemory() / (1024 * 1024)} MB")
    runCatching {
        val display = context?.resources?.displayMetrics
        if (display != null) {
            val widthDp = (display.widthPixels / display.density).toInt()
            val heightDp = (display.heightPixels / display.density).toInt()
            add("    Screen: ${display.widthPixels}x${display.heightPixels} px (~${widthDp}x${heightDp} dp) | Density: ${display.density}")
        }
    }
    runCatching {
        add("    Locale: ${java.util.Locale.getDefault().toLanguageTag()}")
    }
}

/**
 * Builds the device/compiler info block shown as the initial output text,
 * formatted with the `o`-prefixed indented tree used by the main console log.
 */
fun initialOutputDeviceInfo(context: Context?, config: ContentConfig, timestamp: Long = System.currentTimeMillis()): String =
    ConsoleLogFormatter.format(initialOutputDeviceInfoLines(context, config, timestamp))
        .joinToString("\n")

@android.annotation.SuppressLint("StaticFieldLeak") // always the application context
class MainViewModel(
    private val config: ContentConfig,
    private val appDirectory: File = File("."),
    private val context: Context? = null
) : ViewModel() {

    companion object {
        /** Name of the starter template written for a fresh editor session. */
        const val TEMPORARY_FILE_NAME = "normal.pwn"
        /** Former name of the starter template; kept so existing installs migrate. */
        const val LEGACY_TEMPORARY_FILE_NAME = "blank.pwn"
        /** Prefix of the cache copy made for a `content://` document opened from outside. */
        const val EXTERNAL_STAGING_PREFIX = "pawnmc-open-"
        /** English default text; the localized wording comes from `notice.temporary`. */
        const val TEMPORARY_FILE_NOTICE_KEY = "notice.temporary"
        const val TEMPORARY_FILE_NOTICE =
            "normal.pwn is a built-in template in PawnMC storage. You can edit it and try compiling it."
        /** Demo source that deliberately fails to compile, for trying the error flow. */
        const val ERROR_DEMO_FILE_NAME = "error.pwn"
        val ERROR_DEMO_FILE_CONTENT = """
            new DuplicateVar = 10;
            new DuplicateVar = 20;

            public OnGameModeInit()
            {
                new missingSemicolon = 5
                new arrayVar[3];

                undefinedVariable = 10;

                arrayVar = 50;

                if (missingSemicolon == 5
                {
                    print("Missing closing parenthesis");
                }

                new result = 10 + ;

                return 1;
            }
        """.trimIndent()
        /** Demo source that compiles with warnings, for trying the warning flow. */
        const val WARNING_DEMO_FILE_NAME = "warning.pwn"
        val WARNING_DEMO_FILE_CONTENT = """
            new UnusedGlobalVar = 10;

            stock UnusedFunction()
            {
                return 1;
            }

            public OnGameModeInit()
            {
                new value = 5;
                new unusedLocal = 20;

                if (value = 10)
                {
                    print("Value is 10");
                }

                if (1)
                {
                    print("Condition is always true");
                }

                    print("Loose indentation");

                return 1;

                print("This line is unreachable");
            }
        """.trimIndent()
        private const val LEGACY_BLANK_TEMPLATE_SHA256 =
            "1a98722d2f1a42ed4220556e0943a979e2f562cc41d1b8ea28f0fc1cbda512ff"
        /** Settling beat after writing a starter template, before anything reads it back. */
        private const val TEMPLATE_SETTLE_MS = 120L
        const val IGNORE_CASE_BUSY_NOTICE =
            "Ignore case is enabled. Backing up this folder and converting every file name and #include reference to lowercase..."
        const val IGNORE_CASE_DONE_NOTICE =
            "Ignore case applied: a backup copy of the folder was created as \"%s\" and every other file name plus its #include references were lowercased."
        const val IGNORE_CASE_SKIPPED_NOTICE =
            "Ignore case already applied: the backup folder \"%s\" exists, so the conversion was skipped."
        const val IGNORE_CASE_FAILED_NOTICE =
            "Ignore case could not finish for this folder. The original files were left untouched."
        val TEMPORARY_FILE_CONTENT = """
            main() {
                print("Hello, PawnMC!");
                printf("Compiled with PawnMC: %d", 1);
                return;
            }
        """.trimIndent()
        /** Name of the implicit prefix file `pawncc` parses before the source. */
        const val DEFAULT_INCLUDE_FILE_NAME = AppStorage.DEFAULT_INCLUDE_FILE_NAME

        /** Creates the starter script in the user-visible app workspace. */
        fun createTemporaryPawnFile(baseDir: File, backupDir: File? = null): File {
            val directory = if (baseDir.name == WORKSPACE_DIR_NAME) baseDir else File(baseDir, WORKSPACE_DIR_NAME)
            return try {
                createTemporaryPawnFileIn(directory)
            } catch (e: IOException) {
                val backup = backupDir ?: throw e
                createTemporaryPawnFileIn(
                    if (backup.name == WORKSPACE_DIR_NAME) backup else File(backup, WORKSPACE_DIR_NAME)
                )
            } catch (e: SecurityException) {
                val backup = backupDir ?: throw e
                createTemporaryPawnFileIn(
                    if (backup.name == WORKSPACE_DIR_NAME) backup else File(backup, WORKSPACE_DIR_NAME)
                )
            }
        }

        private fun createTemporaryPawnFileIn(directory: File): File {
            if (!directory.isDirectory && !directory.mkdirs() && !directory.isDirectory) {
                throw IOException("Could not create workspace directory: ${directory.absolutePath}")
            }
            if (!directory.canWrite()) {
                throw IOException("Workspace directory is not writable: ${directory.absolutePath}")
            }
            val tempFile = File(directory, TEMPORARY_FILE_NAME)
            if (tempFile.exists()) {
                if (!tempFile.isFile || !tempFile.canRead() || !tempFile.canWrite()) {
                    throw IOException("Temporary source file is not accessible: ${tempFile.absolutePath}")
                }
                return tempFile
            }

            val stagedFile = File(directory, ".$TEMPORARY_FILE_NAME.tmp")
            try {
                FileOutputStream(stagedFile).bufferedWriter().use { it.write(TEMPORARY_FILE_CONTENT) }
                if (!stagedFile.renameTo(tempFile) && !tempFile.isFile) {
                    throw IOException("Could not create temporary source file: ${tempFile.absolutePath}")
                }
            } finally {
                if (stagedFile.exists()) stagedFile.delete()
            }
            return tempFile
        }

        /** Folder the starter script is written to, under the app data root. */
        const val WORKSPACE_DIR_NAME = "workspace"

        /** Where the starter script used to live, `files/TMP`. */
        const val LEGACY_TEMP_DIR_NAME = "TMP"

        /**
         * Extension for the cache copy of an outside document.
         *
         * A provider that reports no DISPLAY_NAME leaves only the raw document id
         * (`content://provider/document/1234`); `lastPathSegment` is then `1234`, with no
         * dot at all. Using it as the extension produced an extension-less copy that the
         * editor then showed as a bare number (`249`). Anything that is not a plausible
         * extension falls back to `pwn`.
         */
        internal fun stagedCopyExtension(nameOrSegment: String?): String {
            // Only a real file name has an extension. A document id (`249`, `1234`) or a
            // path segment with no dot is *not* one - filtering its characters would turn
            // `249` into the extension `249`, which is the bug this avoids.
            val raw = nameOrSegment?.trim().orEmpty()
            val dot = raw.lastIndexOf('.')
            if (dot < 0 || dot == raw.length - 1) return "pwn"
            val candidate = raw.substring(dot + 1)
                .lowercase()
                .filter { it.isLetterOrDigit() }
            // A suffix that lost every character to the filter (`mode.$$$`) is not an
            // extension either; neither is a number-only one (`249`, `2024`).
            if (candidate.isBlank() || candidate.length > 8) return "pwn"
            if (candidate.all { it.isDigit() }) return "pwn"
            return candidate
        }

        /**
         * Display name from the provider's DISPLAY_NAME value and the URI's last segment.
         *
         * The provider string is authoritative - cut to a single path component so it can
         * be used as a file name - and only when it is missing does the last segment stand
         * in, and only when that segment still looks like a file name: a raw document id
         * (`1234`) is a number, not the name of the document the user opened.
         */
        internal fun documentDisplayName(
            providerName: String?,
            lastPathSegment: String?
        ): String? = providerName
            ?.let { name ->
                // A provider may report a whole path as the display name. Only its last
                // component is a file name; keeping the path would create nested folders
                // in the staging cache (`cache/open/gamemodes/main.pwn`).
                val trimmed = name.trim().trimEnd('/', '\\')
                val slash = trimmed.lastIndexOf('/')
                val backslash = trimmed.lastIndexOf('\\')
                val cut = maxOf(slash, backslash)
                if (cut >= 0) trimmed.substring(cut + 1) else trimmed
            }
            ?.takeIf { it.isNotBlank() }
            ?: lastPathSegment
                ?.substringAfterLast('/')
                ?.takeIf { segment -> segment.contains('.') && segment.length > 2 }
    }

    var n_app_theme by mutableStateOf(config.n_app_theme)
        private set

    var n_app_language by mutableStateOf(config.n_app_language)
        private set

    var n_editor_background_color by mutableStateOf(config.n_editor_background_color)
        private set

    var n_ignore_case by mutableStateOf(config.n_ignore_case)
        private set

    /**
     * Live mirror of "a Xed workspace is currently open".
     *
     * The compose parameter is captured once per composition and can be stale
     * during the startup effect; the startup decision (restore the last single
     * file or leave the workspace alone) has to read the live state, otherwise a
     * workspace restored in the background got overwritten with normal.pwn.
     */
    var workspaceAvailable by mutableStateOf(false)
        private set

    /** Called by the activity whenever the editor's workspace state changes. */
    fun refreshWorkspaceAvailable(open: Boolean) {
        workspaceAvailable = open
    }

    var selectedFilePath by mutableStateOf<String?>(null)
        private set

    /**
     * True when the most recently opened file (via "Open With" / intent) is a
     * non-compilable log-style file (`.txt`, `.log`, `.cfg`, `.html`, `.sql`). The main
     * activity uses this to open Xed Editor directly instead of leaving the user
     * idling on the main screen.
     */
    var lastOpenedNonCompileFile by mutableStateOf(false)
        internal set

    /**
     * Name of the file the user actually picked, when [selectedFilePath] points at a
     * cache copy. A `content://` open is staged as `pawnmc-open-<nano>.<ext>` so the
     * editor has a real path to edit; without this the tab and the title bar showed
     * that staging name instead of the document the user tapped.
     */
    var selectedFileDisplayName by mutableStateOf<String?>(null)
        private set

    /**
     * Original document behind [selectedFilePath] when it is a cache copy. Kept so the
     * Xed editor can show/register the tab under the real name and mirror saves back.
     */
    var selectedSourceFilePath by mutableStateOf<String?>(null)
        private set

    /** `content://` string of the last document opened from outside. */
    private var lastOpenedContentUri: String? = null

    var selectionError by mutableStateOf<String?>(null)
        private set

    /** Sets [selectionError] from outside the view model (picker callbacks). */
    fun reportSelectionError(message: String) {
        selectionError = message
    }

    /** Compile request queued by the editor and handled by the mounted main screen. */
    var pendingCompilePath by mutableStateOf<String?>(null)
        private set

    var compileRequestId by mutableIntStateOf(0)
        private set

    var temporaryFileNotice by mutableStateOf<String?>(null)
        private set

    /** Notice shown while the ignore-case conversion rewrites the folder. */
    var filesystemNotice by mutableStateOf<String?>(null)
        private set

    /** Compile stays disabled until the conversion has finished. */
    var isPreparingFilesystem by mutableStateOf(false)
        private set

    var isCompiling by mutableStateOf(false)
        private set

    /** Seconds a compile must run before the slow-compile banter fires. */
    private val slowCompileThresholdMs = 20_000L

    /** Set once per compile, right after the threshold is crossed, by the watchdog. */
    private var slowBanterJob: Job? = null

    /** The coroutine job of an in-flight compilation, so it can be cancelled. */
    private var compileJob: Job? = null
        private set
    private var activeCompileStartedAt: Long? = null
    private var activeCompileSourcePath: String? = null
    private var activeCompileVersion: ContentConfig.CompilerVersion? = null

    var compiledAmxOutput by mutableStateOf<File?>(null)
        private set
    private var amxOutputGeneration = 0
    private var cachedAmxOutputValidity = false
    private var amxAvailabilityRevision by mutableIntStateOf(0)

    val archiveableAmxOutput: File?
        get() {
            amxAvailabilityRevision
            return compiledAmxOutput?.takeIf(AmxToArchive::isValidOutput)
        }

    /**
     * Bumped after every compile that wrote located errors/warnings to the diagnostics
     * JSON. Xed observes it and re-applies the hints on the open file immediately, so the
     * `[cause]` comment appears while the user is still looking at the broken line.
     */
    var diagnosticsRevision by mutableIntStateOf(0)
        private set

    /** File auto-opened in the editor after the post-compile bracket scan, with the run line. */
    data class AutoOpenRequest(val path: String, val line: Int)
    var pendingAutoOpenLine by mutableStateOf<AutoOpenRequest?>(null)
        private set

    /** Consumes the pending auto-open request (called by the host activity once handled). */
    fun consumePendingAutoOpen(): AutoOpenRequest? {
        val request = pendingAutoOpenLine
        pendingAutoOpenLine = null
        return request
    }
        
    var outputText by mutableStateOf(initialOutputDeviceInfo(context, config))
        private set

    /**
     * Formatted startup console lines, revealed one line per second while the main
     * screen is visible. `null` means the live [outputText] is shown as-is.
     */
    private var streamRevealText by mutableStateOf<String?>(null)
    private var startupConsoleLines: List<String> = emptyList()
    private var startupStreamIndex = 0
    private var consoleStreamJob: Job? = null

    /** Bumped each time a fresh startup log starts streaming, so the visible screen can start it. */
    var consoleStreamRevision by mutableIntStateOf(0)
        private set

    /** True while the console still shows the untouched startup banner. */
    var isShowingStartupBanner by mutableStateOf(true)
        private set

    /** What the main console shows: the partially revealed startup log, or the live output. */
    val consoleVisibleText: String
        get() = streamRevealText ?: outputText

    /** Startup report (archive hashes, library completeness, Documents/PawnMC breakdown). */
    private var startupReportLines: List<String> = emptyList()

    var hasCompilerOutput by mutableStateOf(false)
        private set

    var lastExitCode by mutableStateOf<Int?>(null)
        private set

    private var detectedCompilerVersionCache: ContentConfig.CompilerVersion? = null
    private var detectedCompilerSourcePath: String? = null
    /**
     * The compiler version currently bound by the settings.
     *
     * Mirrored as Compose state so the header, the initial console banner and any
     * log export stay on the same version as Settings even after a portal `switch`
     * changes the stored selection while this view model is still alive.
     */
    var n_compiler_version by mutableStateOf(config.n_compiler_version)
        private set

    private val configPreferenceListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        when (key) {
            ContentConfig.KEY_IGNORE_CASE -> n_ignore_case = config.n_ignore_case
            ContentConfig.KEY_COMPILER_VERSION, ContentConfig.KEY_FORCED_MODE -> refreshCompilerVersion()
        }
    }

    init {
        config.registerExternalConfigListener(configPreferenceListener)
        // Console log from the very first open: the device block is followed by the
        // startup report (compiler archive size/hash, unpacked libraries, what lives in
        // Documents/PawnMC right now). The work runs off the main thread; the console is
        // refreshed once the report is ready.
        viewModelScope.launch {
            val n_report = withContext(Dispatchers.IO) {
                com.rvdjv.pawnmc.apps_data.data_library.StartupReport.log(context)
            }
            startupReportLines = n_report
            if (isShowingStartupBanner) {
                publishStartupConsole()
            }
        }
    }

    /**
     * Builds the formatted startup console lines (`o`-prefixed tree) and resets the
     * one-line-per-second reveal to the first line.
     */
    private fun publishStartupConsole() {
        stopConsoleStreaming()
        val raw = initialOutputDeviceInfoLines(context, config) +
            (if (startupReportLines.isEmpty()) emptyList() else startupReportLines)
        startupConsoleLines = ConsoleLogFormatter.format(raw)
        startupStreamIndex = 0
        outputText = startupConsoleLines.joinToString("\n")
        streamRevealText = ""
        consoleStreamRevision++
    }

    /**
     * Reveals the startup console log one line per second. Called while the main
     * screen is visible; a second call while a reveal is already running is a no-op.
     */
    fun startConsoleStreaming() {
        if (streamRevealText == null) return
        if (consoleStreamJob?.isActive == true) return
        consoleStreamJob = viewModelScope.launch {
            while (startupStreamIndex < startupConsoleLines.size) {
                kotlinx.coroutines.delay(1_000)
                startupStreamIndex++
                streamRevealText = startupConsoleLines.take(startupStreamIndex).joinToString("\n")
            }
            streamRevealText = null
            consoleStreamJob = null
        }
    }

    /**
     * Stops the reveal when the user leaves the main screen: the already printed
     * lines stay on screen, nothing further is printed.
     */
    fun stopConsoleStreaming() {
        consoleStreamJob?.cancel()
        consoleStreamJob = null
    }

    /**
     * Re-reads the bound compiler version and refreshes the still-placeholder banner.
     *
     * The initial console text is a snapshot; without this refresh a Settings or
     * portal switch would leave the old version printed in the banner forever.
     */
    fun refreshCompilerVersion() {
        n_compiler_version = config.n_compiler_version
        if (isShowingStartupBanner) {
            // Matching the banner flag catches both the untouched banner and an old
            // banner whose snapshot no longer equals the freshly built placeholder text.
            publishStartupConsole()
        }
    }

    /**
     * Remove empty `include/` folders an earlier build created next to a source file.
     *
     * The old discovery returned `projectRoot/include` even when it did not exist, and
     * the caller created it. Nothing ever filled those folders - the project's headers
     * live in `pawno/include` - but as an existing folder they could be picked as the
     * include root later. Only empty, conventionally named folders next to a known
     * source file are touched; a folder with any content is left alone.
     */
    private fun removeEmptyDiscoveryFolders(sourcePath: String?, storedPaths: List<String>) {
        if (sourcePath.isNullOrBlank()) return
        val sourceDir = File(sourcePath).absoluteFile.parentFile ?: return
        val projectRoot = if (sourceDir.name.equals("gamemodes", ignoreCase = true)) {
            sourceDir.parentFile ?: sourceDir
        } else {
            sourceDir
        }
        for (root in listOf(projectRoot, sourceDir).distinct()) {
            val include = File(root, "include")
            val siblings = runCatching { include.list()?.toList() }.getOrNull()
            val includeCanonical = include.canonicalPathOrNull()
            if (includeCanonical != null && siblings != null && siblings.isEmpty() &&
                storedPaths.none { File(it).canonicalPathOrNull() == includeCanonical }
            ) {
                runCatching { include.delete() }
            }
        }
    }

    private fun File.canonicalPathOrNull(): String? =
        runCatching { canonicalPath }.getOrNull()

    fun refreshTheme() {
        n_app_theme = config.n_app_theme
    }

    fun refreshLanguage() {
        n_app_language = config.n_app_language
    }

    /** Re-reads the editor background preference. */
    fun refreshEditorBackgroundColor() {
        n_editor_background_color = config.n_editor_background_color
    }

    fun refreshAmxToArchiveAvailability() {
        val n_isValid = compiledAmxOutput?.let(AmxToArchive::isValidOutput) == true
        if (cachedAmxOutputValidity != n_isValid) {
            cachedAmxOutputValidity = n_isValid
            amxAvailabilityRevision++
        }
    }

    fun clearCompiledAmxOutput() {
        amxOutputGeneration++
        compiledAmxOutput = null
        cachedAmxOutputValidity = false
        amxAvailabilityRevision++
    }

    fun recordAmxCompilation(sourcePath: String, options: List<String>, exitCode: Int) {
        val n_generation = ++amxOutputGeneration
        compiledAmxOutput = null
        cachedAmxOutputValidity = false
        amxAvailabilityRevision++
        if (exitCode != 0) return

        viewModelScope.launch {
            val n_output = withContext(Dispatchers.IO) {
                AmxToArchive.outputFileFor(sourcePath, options)
                    .takeIf(AmxToArchive::isValidOutput)
            }
            if (n_generation == amxOutputGeneration) {
                compiledAmxOutput = n_output
                cachedAmxOutputValidity = n_output != null
                amxAvailabilityRevision++
            }
        }
    }

    fun loadLastSelectedFile() {
        // A Xed workspace being open owns the editor: writing a single-file path
        // (often the normal.pwn starter) here would fight the workspace restore.
        if (workspaceAvailable) return
        val lastPath = config.n_last_selected_file_path
        if (lastPath != null && File(lastPath).exists()) {
            selectFile(lastPath, isStartupLoad = true)
        } else {
            selectedFilePath = null
            config.n_last_selected_file_path = null
            config.n_last_selected_file_uri = null
            temporaryFileNotice = null
            warmUpCompilerDetection(null)
        }
    }

    /**
     * Ensures `Download/.Pawn-MC/template/normal.pwn` exists, creating it from the
     * starter source when missing, and opens it after the last workspace is closed.
     * The two demo sources, `error.pwn` and `warning.pwn`, are written beside it
     * the first time so the compile-error and compile-warning flows can be tried
     * without any project of the user's own.
     */
    fun ensureAndOpenBlankPawn(): Boolean {
        val blank = AppStorage.blankPawnTemplateFile()
        val templateDirectory = blank.parentFile
        if (templateDirectory == null) {
            selectionError = "Could not determine the blank Pawn template directory."
            return false
        }
        val stagedFile = File(templateDirectory, ".${TEMPORARY_FILE_NAME}.tmp")
        try {
            if (!templateDirectory.isDirectory && !templateDirectory.mkdirs() && !templateDirectory.isDirectory) {
                throw IOException(
                    "Could not create the blank Pawn template directory: ${templateDirectory.absolutePath}"
                )
            }
            writeDemoTemplateOnce(File(templateDirectory, ERROR_DEMO_FILE_NAME), ERROR_DEMO_FILE_CONTENT)
            writeDemoTemplateOnce(File(templateDirectory, WARNING_DEMO_FILE_NAME), WARNING_DEMO_FILE_CONTENT)
            writeDemoTemplateOnce(
                File(templateDirectory, DEFAULT_INCLUDE_FILE_NAME),
                AppStorage.DEFAULT_INCLUDE_CONTENT
            )
            // The blank starter is staged then renamed; give the rename the same
            // settling beat the demo templates get, so the selectFile read below
            // never races a name that the directory entry has not published yet.
            Thread.sleep(TEMPLATE_SETTLE_MS)
            val isLegacyDefault = blank.isFile && run {
                val digest = java.security.MessageDigest.getInstance("SHA-256")
                    .digest(blank.readBytes())
                digest.joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) } ==
                    LEGACY_BLANK_TEMPLATE_SHA256
            }
            if (!blank.exists() || isLegacyDefault) {
                FileOutputStream(stagedFile).bufferedWriter().use {
                    it.write(TEMPORARY_FILE_CONTENT.trimIndent())
                }
                if (isLegacyDefault) {
                    stagedFile.copyTo(blank, overwrite = true)
                } else if (!stagedFile.renameTo(blank) && !blank.isFile) {
                    throw IOException("Could not create blank Pawn template: ${blank.absolutePath}")
                }
            }
        } catch (error: IOException) {
            selectionError = error.message ?: "Could not create the blank Pawn template."
            return false
        } catch (error: SecurityException) {
            selectionError = error.message ?: "Could not access the blank Pawn template directory."
            return false
        } finally {
            if (stagedFile.exists()) stagedFile.delete()
        }
        selectFile(blank.absolutePath, openedFromIntent = false)
        workspaceAvailable = false
        temporaryFileNotice = TEMPORARY_FILE_NOTICE
        // Open the two demo sources beside the starter, so the compile-error and
        // compile-warning flows are one tab away the same way normal.pwn is.
        demoAnnouncementIds++
        return selectedFilePath == blank.absolutePath
    }

    /**
     * Bumped every time the starter templates were (re)written; the editor reads
     * it and opens `error.pwn` / `warning.pwn` beside the starter as extra tabs.
     */
    var demoAnnouncementIds by mutableIntStateOf(0)
        private set

    /** Paths of the demo templates that belong beside the starter. */
    fun demoTemplatePaths(): List<String> {
        val dir = AppStorage.blankPawnTemplateFile().parentFile ?: return emptyList()
        return listOf(ERROR_DEMO_FILE_NAME, WARNING_DEMO_FILE_NAME)
            .map { File(dir, it).absolutePath }
            .filter { File(it).isFile }
    }

    /**
     * Writes a demo template once; an existing file is never overwritten.
     *
     * Two safeguards against the "error.pwn can't be opened, retry succeeds"
     * report: the stream is flushed and its FD is synced (`getFD().sync()`) so the
     * bytes are on storage before the write call returns, and a short settling
     * delay follows the sync - shared storage (FUSE) can report a fresh file
     * readable while its metadata is still propagating, which is exactly the
     * window where the editor's first read failed and the manual retry worked.
     */
    private fun writeDemoTemplateOnce(target: File, content: String) {
        if (target.isFile) return
        runCatching {
            FileOutputStream(target).use { stream ->
                stream.bufferedWriter().use { it.write(content) }
                stream.fd.sync()
            }
            // Give FUSE a beat to settle the new inode before anything reads it.
            Thread.sleep(TEMPLATE_SETTLE_MS)
        }
    }

    internal fun isInternalTemporaryStarter(path: String): Boolean {
        val configuredWorkspace = if (appDirectory.name == WORKSPACE_DIR_NAME) {
            appDirectory
        } else {
            File(appDirectory, WORKSPACE_DIR_NAME)
        }
        val configuredPath = File(configuredWorkspace, TEMPORARY_FILE_NAME)
        if (runCatching { File(path).canonicalFile == configuredPath.canonicalFile }.getOrDefault(false)) {
            return true
        }
        return context?.let { AppStorage.isInternalTemporaryPawnFile(it, path) } == true
    }

    /**
     * Remembers [path] as the host's current file and tells the editor about it.
     *
     * The display name is kept for any document that reaches the editor - an outside
     * "Open with" document is usually a staged cache copy, but a PocketSAMP hand-off is a
     * real shared-storage path - because both are shown under the name the user opened.
     */
    fun attachExternalFile(path: String, displayName: String?, overrideUri: Boolean) {
        if (overrideUri) config.n_last_selected_file_uri = null
        selectedFilePath = path
        config.n_last_selected_file_path = path
        selectedFileDisplayName = displayName?.takeIf { it.isNotBlank() }
        config.n_last_selected_file_display_name = selectedFileDisplayName
        lastOpenedNonCompileFile = true
        // Same bookkeeping `selectFile` does, minus its extension re-check: this path has
        // already been validated by the caller.
        selectionError = null
        filesystemNotice = null
        temporaryFileNotice =
            if (AppStorage.isBlankPawnTemplateFile(path)) TEMPORARY_FILE_NOTICE else null
        lastExitCode = null
        bindCompilerAutoDetection(path)
        // Ask the editor to open this path even when it is already the announced one: a
        // document the user closed must come back when they open it again from outside.
        externalAnnouncementId++
    }

    /**
     * Bumped every time an outside document is opened; the host re-announces the current
     * file on a change.
     *
     * A counter instead of a one-shot flag on purpose: re-opening the very same document
     * must announce it again, and a flag that stayed set until the next path change made
     * the editor open a file the user had already closed (the "back always returns to
     * Xed" report).
     */
    var externalAnnouncementId by mutableIntStateOf(0)
        private set

    /** Last `ACTION_VIEW`/`ACTION_SEND` URI already applied, so it is not re-applied. */
    private var lastHandledIntentUri: String? = null

    fun handleInitialUri(uri: Uri?) {
        uri?.let { u ->
            val appContext = context ?: return@let
            // The same intent is delivered again by `onNewIntent`, after a recreate
            // (theme/language swaps), and - most importantly - every time the main screen is
            // composed again after the editor closes. Re-applying it re-announced the
            // document, which opened the editor straight back: the "back keeps throwing me
            // into Xed" report. One URI is handled once per process.
            if (lastHandledIntentUri == u.toString()) return@let
            lastHandledIntentUri = u.toString()
            // The provider knows the document's real name; a copy cannot. The document is
            // never turned into `cache/open/pawnmc-open-<nano>` on its own anymore: its
            // project folder is copied instead, so `pawno/include` and the sibling `.pwn`
            // files travel with it (see [SourceStaging]). A pick that maps to a real path
            // is opened in place, with nothing copied at all.
            val displayName = displayNameOf(u)
            // The name the staged copy was given, when the provider reported none; a copy
            // in `cache/open` is named after the document, not after a `pawnmc-open-<nano>`
            // placeholder anymore.
            var displayNameOverride: String? = null
            val path = when (u.scheme) {
                "content" -> {
                    val staged = runCatching {
                        SourceStaging.stageDocumentForUri(appContext, u)
                    }.getOrNull()
                    if (staged == null) {
                        selectionError = "That document could not be read"
                        return@let
                    }
                    staged.second?.let { name -> displayNameOverride = name }
                    staged.first.absolutePath
                }
                else -> u.path
            }
            if (u.scheme == "content") lastOpenedContentUri = u.toString()

            if (path != null) {
                val validExtensions = setOf("pawn", "pwn", "p", "inc", "txt", "log", "cfg", "html", "json")
                // A staged copy carries the real extension; a provider without a
                // DISPLAY_NAME used to yield a bare number here and the open was refused.
                val stagedCopy = isStagedCopy(File(path))
                if (File(path).extension.lowercase() !in validExtensions && !stagedCopy) {
                    selectionError = "Invalid file type! (only: .pawn .pwn .p .inc .txt .log .cfg .html .sql .json)"
                    return@let
                }
                // The document's own name, not the copy's name: without it the tab, the
                // title bar and the workspace list showed the staging name.
                val name = displayName
                    ?.substringAfterLast('/')
                    ?.substringAfterLast('\\')
                    ?.takeIf { it.isNotBlank() }
                    ?: displayNameOverride
                    ?: File(path).name.takeUnless { stagedCopy }
                attachExternalFile(path, name, overrideUri = true)
            }
        }
    }

    /**
     * Name the SAF provider reports for [uri], or the last path segment as a default.
     * Returns `null` instead of a made-up name when neither is available.
     */
    fun displayNameOf(uri: Uri): String? = runCatching {
        val resolver = context?.contentResolver ?: return@runCatching null
        val providerName = resolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
            }
        documentDisplayName(providerName, uri.lastPathSegment)
    }.getOrNull()

    /**
     * True when [file] is a copy made for a document that has no local path.
     *
     * Both shapes count: a project copy (`cache/open/<project>-<nano>/...`, marked by
     * [SourceStaging.STAGED_MARKER]) and the older single-file copy
     * (`cache/open/pawnmc-open-<nano>.<ext>`).
     */
    private fun isStagedCopy(file: File): Boolean =
        file.name.startsWith(EXTERNAL_STAGING_PREFIX) ||
            SourceStaging.isStagedProject(file.parentFile)

    fun selectFile(
        path: String,
        isStartupLoad: Boolean = false,
        openedFromIntent: Boolean = false
    ) {
        val validExtensions = setOf("pawn", "pwn", "p", "inc", "txt", "log", "cfg", "html", "json")
        val n_source = File(path)
        if (n_source.extension.lowercase() !in validExtensions) {
            selectionError = "Invalid file type! (only: .pawn .pwn .p .inc .txt .log .cfg .html .sql .json)"
            return
        }
        if (config.n_last_selected_file_path != path) {
            config.n_last_selected_file_uri = null
        }
        // Only a staged content copy carries a display name; any other pick clears it so
        // a later selection never inherits the previous document's name.
        if (!isStagedCopy(n_source)) {
            selectedFileDisplayName = null
            selectedSourceFilePath = null
            config.n_last_selected_file_display_name = null
        }

        if (!config.n_ignore_case) {
            selectionError = null
            temporaryFileNotice =
                if (AppStorage.isBlankPawnTemplateFile(path)) TEMPORARY_FILE_NOTICE else null
            filesystemNotice = null
            lastExitCode = null
            selectedFilePath = path
            config.n_last_selected_file_path = path
            outputText = "Opened file: ${path}\n"
            bindCompilerAutoDetection(path)
            return
        }

        // "Ignore case" backs the folder up and lowercases it in the background,
        // so the compile action stays disabled until the folder is consistent.
        selectionError = null
        temporaryFileNotice =
            if (AppStorage.isBlankPawnTemplateFile(path)) TEMPORARY_FILE_NOTICE else null
        lastExitCode = null
        selectedFilePath = path
        config.n_last_selected_file_path = path
        if (!isStartupLoad) {
            outputText = "Selected file: ${path}\n"
        }
        isPreparingFilesystem = true
        filesystemNotice = IGNORE_CASE_BUSY_NOTICE

        viewModelScope.launch {
            val n_result = withContext(Dispatchers.IO) {
                Compiler.convertFolderToLowerCase(
                    selectedFilePath = path,
                    rememberedBackupDir = config.n_case_insensitive_backup_dir
                )
            }

            when (n_result.status) {
                CaseConversion.ConversionStatus.CONVERTED -> {
                    config.n_case_insensitive_backup_dir = n_result.backupDir.absolutePath
                    filesystemNotice = IGNORE_CASE_DONE_NOTICE.format(n_result.backupDir.name)
                    outputText +=
                        "Ignore case: renamed ${n_result.renamedEntries} entries, " +
                            "rewrote includes in ${n_result.rewrittenIncludes} file(s), " +
                            "backup at ${n_result.backupDir.absolutePath}\n"
                }
                CaseConversion.ConversionStatus.ALREADY_CONVERTED -> {
                    config.n_case_insensitive_backup_dir = n_result.backupDir.absolutePath
                    filesystemNotice = IGNORE_CASE_SKIPPED_NOTICE.format(n_result.backupDir.name)
                    outputText += "Ignore case: skipped, ${n_result.backupDir.name} already exists\n"
                }
                CaseConversion.ConversionStatus.NOT_NEEDED -> {
                    filesystemNotice = null
                    outputText += "Ignore case: nothing to convert in ${n_result.workingDir.name}\n"
                }
                CaseConversion.ConversionStatus.FAILED -> {
                    config.clearCaseInsensitiveBackupDir()
                    filesystemNotice = IGNORE_CASE_FAILED_NOTICE
                    outputText += "Ignore case: conversion failed for ${n_result.workingDir.absolutePath}\n"
                }
            }

            selectedFilePath = n_result.sourceFile
            config.n_last_selected_file_path = n_result.sourceFile
            isPreparingFilesystem = false
            bindCompilerAutoDetection(n_result.sourceFile)
        }
    }

    /**
     * Selects a file picked through a system picker and asks the editor to show it.
     *
     * [stagedName] is the document's own name when the path is a cache copy of a
     * `content://` document (`pawnmc-open-<nano>.<ext>`). `selectFile` clears any previous
     * display name, so this wrapper is what keeps the name attached to the selection.
     * The editor is opened for the pick straight away: the user came from a file, not
     * from the main screen's compile flow.
     */
    fun openStagedFile(path: String, stagedName: String?) {
        val pickedName = stagedName?.takeIf { it.isNotBlank() }
        selectFile(path)
        if (selectedFilePath != path) return
        // `selectFile` clears the name for a non-staged pick, so it is re-applied here:
        // a file that lives on shared storage (PocketSAMP's hand-off) is still shown under
        // the name the user opened, exactly like a staged cache copy.
        attachExternalFile(path, pickedName, overrideUri = false)
    }

    fun syncEditorSelection(path: String) {
        val source = File(path)
        // Any text-like extension the editor can open is accepted, matching the "Open a
        // file" picker: rejecting .txt/.log/.json here made the editor's back button fail
        // to remember the open file, so the next launch fell back to the starter templates.
        val validExtensions = setOf(
            "pawn", "pwn", "p", "inc", "txt", "log", "cfg", "conf", "ini",
            "html", "htm", "json", "md", "xml", "yml", "yaml", "sql"
        )
        if (source.extension.lowercase() !in validExtensions) {
            selectionError = "Invalid file type! (only: .pawn .pwn .p .inc and other text files)"
            return
        }
        if (!source.isFile) {
            selectionError = "File not found: $path"
            return
        }
        selectedFilePath = path
        if (config.n_last_selected_file_path != path) {
            config.n_last_selected_file_uri = null
        }
        config.n_last_selected_file_path = path
        selectionError = null
        filesystemNotice = null
        temporaryFileNotice =
            if (AppStorage.isBlankPawnTemplateFile(path)) TEMPORARY_FILE_NOTICE else null
        lastExitCode = null
        bindCompilerAutoDetection(path)
    }

    /**
     * Reconciles the include paths and the compiler version with [sourcePath].
     *
     * Both discovery and detection read the file system (and [Compiler.detectCompilerVersionForFile]
     * additionally hashes the compiler binary), so they run on the IO dispatcher and
     * only the results are published back to the main thread. The launch is deliberately
     * not joined: the caller is usually a UI event that must return immediately.
     *
     * The include list is edited, not just appended to: paths an earlier discovery added
     * for a *different* source file are dropped first. Moving from
     * `Download/user_project/gamemodes/main.pwn` to another project used to keep the old
     * `pawno/include`, and the previous project's include tree then stayed in front of
     * the compiler's search order even though the new file has no such folder.
     */
    private fun bindCompilerAutoDetection(sourcePath: String?) {
        viewModelScope.launch {
            val n_detection = withContext(Dispatchers.IO) {
                val n_currentPaths = includePathsAfterLocationChange(sourcePath)
                val n_autoIncludePaths = if (config.n_forced_include_path_auto) {
                    emptyList()
                } else {
                    // Discovery only reports folders that really exist next to the file,
                    // and skips every folder the config already holds.
                    Compiler.discoverRelevantIncludePaths(sourcePath ?: "", n_currentPaths)
                }

                // Auto-detect only when automatic compiler selection is enabled, and only
                // when the metadata on disk has not already produced exactly this result;
                // detection hashes the whole compiler binary, so repeating it on every
                // launch is pure duplicated IO.
                val n_detected: ContentConfig.CompilerVersion?
                if (config.n_forced_compiler_mode) {
                    n_detected = null
                } else {
                    val n_cached = cachedDetection(config, sourcePath)
                    n_detected = n_cached ?: Compiler.detectCompilerVersionForFile(sourcePath ?: "")
                }

                DetectionResult(n_currentPaths, n_autoIncludePaths, n_detected)
            }

            val n_currentPaths = n_detection.currentPaths
            val n_autoIncludePaths = n_detection.autoIncludePaths
            val n_detected = n_detection.detectedVersion
            // Discovery only reports existing folders, so nothing is created here. A folder
            // the old build created empty is removed instead (see
            // [removeEmptyDiscoveryFolders]); if it was stored manually it stays.
            removeEmptyDiscoveryFolders(sourcePath, n_currentPaths)
            if (n_currentPaths != config.n_include_paths || n_autoIncludePaths.isNotEmpty()) {
                config.n_include_paths = n_currentPaths + n_autoIncludePaths
            }
            // Remembered so the next file opens with its own discovery result instead of
            // this project's folders (see [includePathsAfterLocationChange]).
            autoIncludePaths = n_autoIncludePaths
            lastIncludeDiscoveryPath = sourcePath

            if (config.n_forced_compiler_mode) return@launch

            if (n_detected != null) {
                config.n_compiler_version = n_detected
                detectedCompilerVersionCache = n_detected
                detectedCompilerSourcePath = sourcePath
                return@launch
            }
            if (sourcePath.isNullOrBlank()) return@launch

            // No nearby compiler and no metadata match: leave the stored version
            // alone. Forcing it back to 3.10.7 here used to undo the automatic
            // `__addressof` recovery the moment the UI re-detected after a compile,
            // which is why the switch looked like it never happened.
        }
    }

    /** Outcome of the IO-side half of [bindCompilerAutoDetection]. */
    private data class DetectionResult(
        val currentPaths: List<String>,
        val autoIncludePaths: List<String>,
        val detectedVersion: ContentConfig.CompilerVersion?
    )

    /** Location the automatic include discovery was last run for. */
    private var lastIncludeDiscoveryPath: String? = null

    /** Include paths discovery itself added for [lastIncludeDiscoveryPath]; only these are pruned. */
    private var autoIncludePaths: List<String> = emptyList()

    /**
     * The stored include list, minus the entries discovery added for a different file.
     *
     * Manual entries are never touched - they belong to the user, whatever file is
     * open. The automatic ones are re-discovered for the new location; if no folder
     * exists next to it, they are simply gone. They used to stay forever, so the
     * `pawno/include` of one project kept overriding the next project's search order.
     *
     * Also drops paths that point into the staging area of a copy that no longer exists:
     * those folders are recreated empty under `cache/open`, and a dead copy must not
     * survive as an include root.
     */
    private fun includePathsAfterLocationChange(sourcePath: String?): List<String> {
        val stored = config.n_include_paths
        val staleAuto = if (lastIncludeDiscoveryPath == sourcePath) {
            emptyList()
        } else {
            autoIncludePaths
        }
        val context = this.context
        val cleaned = stored.filterNot { path ->
            path in staleAuto || isOrphanedStagingPath(path, context)
        }
        if (lastIncludeDiscoveryPath != sourcePath) {
            autoIncludePaths = emptyList()
            lastIncludeDiscoveryPath = sourcePath
        }
        return cleaned
    }

    /**
     * True for an include path inside a project copy that was wiped or never created.
     *
     * A copy folder is named `<project>-<nano>` under `cache/open`. When the copy is gone
     * (`cache/open/include` left behind by the old default, or a project copy removed on
     * cache clear) the path is dead even though `File.exists()` may recreate nothing.
     */
    private fun isOrphanedStagingPath(path: String, context: Context?): Boolean {
        if (context == null) return false
        val staging = runCatching { SourceStaging.stagingRoot(context).canonicalPath }.getOrNull() ?: return false
        val target = runCatching { File(path).canonicalPath }.getOrNull() ?: return false
        if (target != staging && !target.startsWith(staging + File.separator)) return false
        return runCatching { !File(target).isDirectory }.getOrDefault(false)
    }

    /**
     * The version the on-disk metadata produced for [sourcePath], or `null` when it has
     * to be read again.
     *
     * The detection result is a pure function of the compiler metadata, and that metadata
     * is stored in [config] by the detection itself, so a second run for the same source
     * file in the same process cannot produce a different answer.
     */
    private fun cachedDetection(
        config: ContentConfig,
        sourcePath: String?
    ): ContentConfig.CompilerVersion? =
        detectedCompilerVersionCache.takeIf { it != null && detectedCompilerSourcePath == sourcePath }

    /**
     * Settles the compiler mode for a launch that has no source file yet.
     *
     * Kept separate from [bindCompilerAutoDetection] so the include-path discovery,
     * which needs a real source path, is skipped instead of being called with a blank one.
     */
    private fun warmUpCompilerDetection(sourcePath: String?) = bindCompilerAutoDetection(sourcePath)

    fun compileFile(path: String, isStoragePermissionGranted: Boolean, onPermissionRequired: () -> Unit) {
        // Re-entrancy guard: a second call while a compile is already running (a
        // re-triggered editor effect, a double tap) must not overwrite `compileJob` and
        // leave two native compiles racing; the first one to finish would also clear
        // `isCompiling` while the other is still running.
        if (isCompiling) return
        // A path typed with a script extension (`.pawn`, `.pwn`, `.p`, `.inc`) is cleaned
        // up first. This never cancels the compilation: an existing source file keeps its
        // extension, only a path that does not exist gets the extension removed.
        val sourcePath = ContentConfig.resolveCompilePath(path)
        if (isPreparingFilesystem) {
            outputText = "Wait for the ignore-case conversion to finish before compiling.\n"
            return
        }
        if (!isStoragePermissionGranted) {
            onPermissionRequired()
            return
        }

        val forcedCompilerMode = config.n_forced_compiler_mode
        // Detection is only consulted when forced mode is off, and it hashes the binary,
        // so it runs once here and the result is handed to the config rather than being
        // recomputed on the side.
        val n_detectedVersion = if (forcedCompilerMode) null else Compiler.detectCompilerVersionForFile(sourcePath)
        val n_version = config.repinCompilerModeFor(sourcePath, n_detectedVersion)
        if (!forcedCompilerMode) config.n_compiler_version = n_version

        // The conversion already happened when the file was browsed, so compiling
        // only has to make sure the folder is still consistent.
        if (config.n_ignore_case) {
            val n_needsConversion = Compiler.needsConversion(
                workingDir = File(sourcePath).parentFile ?: File("."),
                rememberedBackupDir = config.n_case_insensitive_backup_dir
            )
            if (n_needsConversion) {
                selectFile(sourcePath)
                return
            }
        }

        isCompiling = true
        compileJob?.cancel()
        compileJob = null
        isShowingStartupBanner = false
        streamRevealText = null
        stopConsoleStreaming()
        outputText = ""
        clearCompiledAmxOutput()
        activeCompileStartedAt = System.currentTimeMillis()
        activeCompileSourcePath = sourcePath
        activeCompileVersion = config.n_compiler_version
        startSlowCompileWatchdog()
        compileJob = viewModelScope.launch {
            // Forced mode pins the stored selection; Auto mode only adopts a nearby
            // compiler when one was detected, and otherwise keeps the stored version.
            val n_selectedVersion = config.repinCompilerModeFor(sourcePath, n_detectedVersion)
            val n_options = config.buildOptions(n_selectedVersion)

            val n_backupRefreshed = withContext(Dispatchers.IO) {
                !config.n_ignore_case || Compiler.refreshBackupForCompile(
                    File(sourcePath).parentFile ?: File(".")
                )
            }
            if (!n_backupRefreshed) {
                outputText = "Failed to refresh the .backup folder; compilation was not started.\n"
                lastExitCode = -1
                isCompiling = false
                compileJob = null
                stopSlowCompileWatchdog()
                clearActiveCompileInfo()
                return@launch
            }

            val n_startTime = System.currentTimeMillis()
            var n_result = withContext(Dispatchers.IO) {
                Compiler.compile(sourcePath, n_options, n_selectedVersion)
            }
            val n_duration = System.currentTimeMillis() - n_startTime
            // The diagnostics JSON is refreshed on every run, independent of the
            // "Explain output" toggle: the hints it holds drive the `[cause]` comments
            // in Xed, and the toggle only decides whether the explanation lines are
            // also printed here in the console.
            val compilerOutput = if (config.n_explain_output || config.n_explain_auto) {
                Compiler.explainCompilerOutput(
                    rawText = n_result.second,
                    cacheDir = appDirectory,
                    language = config.n_app_language,
                    sourcePath = sourcePath
                )
            } else {
                // Keeps the record up to date (and retires pending hints on a clean
                // run) without touching the text the console shows.
                Compiler.explainCompilerOutput(
                    rawText = "",
                    cacheDir = appDirectory,
                    language = config.n_app_language,
                    sourcePath = sourcePath
                )
                n_result.second
            }

            outputText += compilerOutput
            // Signals Xed that this run produced (or cleared) hints; the editor pulls the
            // JSON right away instead of waiting for its periodic cycle.
            if (Compiler.hasLocatedDiagnostics(n_result.second)) diagnosticsRevision++
            val n_elapsedLabel = if (n_duration >= 1000) {
                String.format(java.util.Locale.US, "%.2f seconds", n_duration / 1000.0)
            } else {
                "$n_duration ms"
            }
            outputText += "\nCompilation time: ${n_elapsedLabel}\n"

            // Post-compile bracket scan: when Explain Output is on, workspace sources
            // not checked yet are scanned for an unclosed-bracket colour run and get
            // a `cause2` hint + auto-open in the editor.
            runCatching {
                val scanContext = context
                val files = workspaceSourceFiles()
                if (scanContext != null && files.isNotEmpty()) {
                    val hit = withContext(Dispatchers.IO) {
                        com.rvdjv.pawnmc.apps_data.data_compiler.PostCompileBracketScan.run(
                            scanContext, files, config.n_app_language
                        )
                    }
                    if (hit != null) {
                        pendingAutoOpenLine = AutoOpenRequest(hit.path, hit.openLine)
                        diagnosticsRevision++
                    }
                }
            }

            lastExitCode = n_result.first
            isCompiling = false
            compileJob = null
            stopSlowCompileWatchdog()
            clearActiveCompileInfo()
            recordAmxCompilation(sourcePath, n_options, n_result.first)
            // A finished compile is a finished task: chime + a notification in the shade
            // so the user knows the build ended even when the app is in the background.
            runCatching {
                val n_success = n_result.first == 0
                com.rvdjv.pawnmc.apps_data.data_config.TaskDoneSound.play(n_success)
                com.rvdjv.pawnmc.apps_data.data_config.SystemNotification.compileDone(
                    context ?: com.rvdjv.pawnmc.apps_data.data_config.SystemNotification.contextOrNull(),
                    File(sourcePath).name,
                    n_result.first,
                    n_elapsedLabel
                )
            }
        }
    }

    /** Cancels an in-flight compilation and records the cancellation in the log.
     *
     * Returns `true` when a cancellation was actually performed, `false` when there
     * was no running compilation to cancel. */
    fun cancelCompile(): Boolean {
        if (!isCompiling) return false
        val now = System.currentTimeMillis()
        val startedAt = activeCompileStartedAt
        val elapsedMs = startedAt?.let { (now - it).coerceAtLeast(0L) }
        compileJob?.cancel()
        compileJob = null
        isCompiling = false
        stopSlowCompileWatchdog()
        clearActiveCompileInfo()
        val durationLabel = elapsedMs?.let {
            if (it >= 1000) String.format(java.util.Locale.getDefault(), "%.2f seconds", it / 1000.0)
            else "$it ms"
        }
        // Keep the cancel note compact: the full `_log_export` header (Compiler Version,
        // App Version, Device Info…) is already in the startup console block, so
        // repeating it here would duplicate those lines.
        outputText += "\nCancelled by user" + (durationLabel?.let { " ($it)" } ?: "") + "\n"
        return true
    }

    /** Source files inside the workspace panel folders (.pwn, .pawn, .p). */
    private fun workspaceSourceFiles(): List<File> {
        val extensions = setOf("pwn", "pawn", "p")
        return config.n_workspace_folders
            .map { File(it) }
            .filter { it.isDirectory }
            .flatMap { folder ->
                folder.walkTopDown().maxDepth(4)
                    .filter { it.isFile && it.extension.lowercase() in extensions }
                    .toList()
            }
            .distinctBy { it.absolutePath }
    }

    private fun clearActiveCompileInfo() {
        activeCompileStartedAt = null
        activeCompileSourcePath = null
        activeCompileVersion = null
    }

    /**
     * Starts the slow-compile watchdog: a timer that fires once, [slowCompileThresholdMs]
     * into the current run, and dumps one block of unlocalized en-US banter into the
     * console. Cancelling the run cancels the timer with it.
     */
    private fun startSlowCompileWatchdog() {
        slowBanterJob?.cancel()
        slowBanterJob = viewModelScope.launch {
            kotlinx.coroutines.delay(slowCompileThresholdMs)
            if (isCompiling) {
                // The Star minigame total tunes how often the banter appears: higher
                // counts hide it more (and the top tier disables it entirely). The
                // total is read off the IO dispatcher so the watchdog never blocks.
                val n_starTotal = withContext(Dispatchers.IO) {
                    context?.let { appContext ->
                        com.rvdjv.pawnmc.apps_data.data_config.StarStorage.readTotal(appContext)
                    } ?: 0L
                }
                if (!CompileBanter.shouldShowBanter(n_starTotal)) return@launch
                outputText += "\n" + CompileBanter.nextBlock()
                // The console may be scrolled away or the user may be in the editor,
                // so the banter also raises a toast announcing fresh output.
                context?.let { appContext ->
                    android.widget.Toast.makeText(
                        appContext,
                        appContext.getString(
                            com.rvdjv.pawnmc.R.string.compile_banter_new_output
                        ),
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    private fun stopSlowCompileWatchdog() {
        slowBanterJob?.cancel()
        slowBanterJob = null
    }

    fun getContentConfig(): ContentConfig = config

    /**
     * Registers [path] as the file to compile and queues the compilation.
     *
     * The file is validated and registered with the compiler system exactly like a
     * file chosen through Browse File, so auto-detection and the ignore-case
     * handling stay identical, and the queued request is consumed by the main
     * activity-level coordinator while Xed is open, or by the main screen if permission
     * must first be granted.
     */
    fun requestCompileFromEditor(path: String) {
        hasCompilerOutput = true
        val n_validExtensions = setOf("pawn", "pwn", "p", "inc")
        val n_sourceFile = File(path)
        if (n_sourceFile.extension.lowercase() !in n_validExtensions) {
            outputText = "Cannot compile '${n_sourceFile.name}': unsupported file type.\n"
            return
        }
        selectedFilePath = path
        if (config.n_last_selected_file_path != path) {
            config.n_last_selected_file_uri = null
        }
        config.n_last_selected_file_path = path
        bindCompilerAutoDetection(path)
        pendingCompilePath = path
        compileRequestId++
    }

    /** Pulls the diagnostics JSON into the open editor on demand (Discard, reopen). */
    fun notifyDiagnosticsChanged() {
        diagnosticsRevision++
    }

    /** Returns the queued editor compile request once, or `null` when there is none. */
    fun consumePendingCompile(): String? {
        val n_path = pendingCompilePath
        pendingCompilePath = null
        return n_path
    }
}

class MainViewModelFactory(private val context: Context) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(MainViewModel::class.java)) {
            val config = ContentConfig.getInstanceOrNull() ?: ContentConfig.getInstance(context)
            // `Class.cast` is the checked form of `as T`: it throws here instead of
            // leaving an unchecked warning and a potential caller-side ClassCastException.
            // The starter workspace is rooted on the app's shared data directory so the
            // example script stays editable outside PawnMC; when shared storage is not
            // mounted AppStorage falls back to the private root on its own.
            val workspaceRoot = com.rvdjv.pawnmc.apps_data.data_config.AppStorage.workspaceRoot(context)
            return modelClass.cast(MainViewModel(config, workspaceRoot, context))
                ?: throw PawnMcFault("Unknown ViewModel class")
        }
        throw PawnMcFault("Unknown ViewModel class")
    }
}
