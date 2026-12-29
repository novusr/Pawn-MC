package com.rvdjv.pawnmc.user_interface.main

import android.Manifest
import android.content.Intent
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import com.rvdjv.pawnmc.apps_data.data_compiler.Explanations
import com.rvdjv.pawnmc.apps_data.data_compiler.Compiler
import com.rvdjv.pawnmc.apps_data.data_config.ContentConfig
import com.rvdjv.pawnmc.apps_data.data_config.AppLocalization
import com.rvdjv.pawnmc.apps_data.data_config.AppStorage
import com.rvdjv.pawnmc.apps_data.data_library.LibraryStore
import com.rvdjv.pawnmc.apps_data.data_runtime.PocketSampGateway
import com.rvdjv.pawnmc.apps_data.data_syntax.InternDat
import com.rvdjv.pawnmc.apps_data.data_update.UpdateManager
import com.rvdjv.pawnmc.user_interface.editor.workspace.buildFolderPickerIntent
import com.rvdjv.pawnmc.user_interface.editor.workspace.buildFilePickerIntent
import com.rvdjv.pawnmc.user_interface.editor.workspace.resolveDocumentToFile
import com.rvdjv.pawnmc.user_interface.editor.workspace.resolveTreeToFile
import com.rvdjv.pawnmc.user_interface.editor.workspace.WorkspaceSession
import com.rvdjv.pawnmc.user_interface.editor.xedapi.EditorScreen
import com.rvdjv.pawnmc.user_interface.editor.xedapi.EditorViewModel
import com.rvdjv.pawnmc.user_interface.editor.xedapi.EditorViewModelFactoryForActivity
import com.rvdjv.pawnmc.user_interface.settings.SettingsActivity
import com.rvdjv.pawnmc.user_interface.common.Button.ButtonInfoHost
import com.rvdjv.pawnmc.user_interface.theme.PawnMCTheme
import com.rvdjv.pawnmc.user_interface.theme.MainDarkTheme
import com.rvdjv.pawnmc.user_interface.theme.resolveDarkTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

class MainActivity : ComponentActivity() {

    private var initialUri by mutableStateOf<Uri?>(null)
    private var pendingXedRequest by mutableStateOf<XedRequest?>(null)

    /** True when PocketSAMP opened this activity directly into Xed. */
    private var launchedForXed = false

    /**
     * Bumped every time a document arrives from an external application.
     *
     * Opening a document from another app must not inherit whatever interface
     * state the activity was carrying before (restored workspace tabs, the
     * floating workspace panel, dragged floating controls, a stale selection or
     * a previous compile). The bump is passed to [EditorScreen] as its
     * `sessionKey`, which re-initialises the editor's layout state for the new
     * session so none of the previous panels can survive the external open.
     */
    private var externalOpenKey by mutableIntStateOf(0)

    private fun beginExternalFileSession() {
        externalOpenKey++
    }

    /**
     * Runs the editor's deferred remembered-workspace restore on resume.
     *
     * Registered once in [onCreate]. The first resume happens after the storage gate has
     * been reviewed, so the JSON store is read where it really lives; while the grant is
     * still missing the session keeps the restore pending and this observer simply asks
     * again on the next resume.
     */
    private val workspaceRestoreObserver = androidx.lifecycle.LifecycleEventObserver { _, event ->
        if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
            if (editorViewModel.workspace.prepareRestore()) {
                viewModel.refreshWorkspaceAvailable(editorViewModel.workspace.isWorkspaceOpen)
                editorViewModel.invalidateWorkspaceObservation()
            }
        }
        // The app going idle (background / leaving) flushes the Star minigame total
        // to `totalstar/` instead of writing on every tap.
        if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) {
            starHostViewModel.flush()
        }
    }

    private data class XedRequest(
        val path: String,
        val workspace: Boolean,
        val displayName: String?,
        val requestId: Long
    )

    /**
     * True when [intent] is a document opened by another application (viewer,
     * file manager, PocketSAMP's File Manager), as opposed to the internal
     * `OPEN_XED_PATH` hand-off. Keeping the two apart lets the external flow
     * start from a clean editor instead of inheriting the previous UI state.
     */
    private fun isExternalDocumentIntent(intent: Intent): Boolean =
        intent.data != null && xedRequest(intent) == null

    private fun xedRequest(intent: Intent): XedRequest? {
        if (intent.action != ACTION_OPEN_XED_PATH) return null
        val path = intent.getStringExtra(EXTRA_XED_PATH)?.takeIf(String::isNotBlank) ?: return null
        return XedRequest(
            path = path,
            workspace = intent.getBooleanExtra(EXTRA_XED_WORKSPACE, false),
            // The sender's own file name, used instead of the tail of [path] (a staged
            // copy or a numbered hand-off name is not what the user opened).
            displayName = intent.getStringExtra(EXTRA_XED_NAME)?.takeIf { it.isNotBlank() },
            requestId = System.nanoTime()
        )
    }

    /**
     * Re-targets the editor at a document opened by another application.
     *
     * Attaches the buffer and registers it in the workspace documents so it gets
     * a tab like any other file. The clean editor layout (no auto-opened panel)
     * comes from the fresh `sessionKey` passed to [EditorScreen], not from
     * tearing down the user's existing workspaces.
     */
    private fun openExternalDocumentInEditor(path: String, displayName: String?, reopen: Boolean) {
        val target = File(path)
        if (!target.isFile || !target.canRead()) return
        editorViewModel.attachFile(path, displayName, reopen = reopen)
        editorViewModel.workspace.openExternalFile(target, displayName)
        editorViewModel.invalidateWorkspaceObservation()
    }

    companion object {
        private const val ACTION_OPEN_XED_PATH = "com.rvdjv.pawnmc.action.OPEN_XED_PATH"
        private const val EXTRA_XED_PATH = "com.rvdjv.pawnmc.extra.XED_PATH"
        private const val EXTRA_XED_NAME = "com.rvdjv.pawnmc.extra.XED_NAME"
        private const val EXTRA_XED_WORKSPACE = "com.rvdjv.pawnmc.extra.XED_WORKSPACE"
        private const val EXTRA_RETURN_TO_POCKETSAMP = "com.pocketsamp.server.extra.RETURN_TO_FILES"
        private const val EXTRA_XED_OPEN_FAILED = "com.pocketsamp.server.extra.XED_OPEN_FAILED"
    }

    private fun navigateBackToPocketSamp(openFailed: Boolean = false) {
        startActivity(
            Intent().apply {
                setClassName(packageName, "com.pocketsamp.server.MainActivity")
                putExtra(EXTRA_RETURN_TO_POCKETSAMP, true)
                putExtra(EXTRA_XED_OPEN_FAILED, openFailed)
                addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            }
        )
    }

    override fun attachBaseContext(newBase: Context) {
        // On a fresh install the device locale decides the starting language, so
        // even the very first frame is already localised. A set marker (or any
        // later launch) leaves the Settings language untouched.
        val config = ContentConfig.getInstance(newBase)
        config.assignDeviceLocaleOnFirstLaunch(newBase)
        val language = config.n_app_language
        super.attachBaseContext(AppLocalization.localizedContext(newBase, language))
    }

    private val viewModel: MainViewModel by viewModels {
        MainViewModelFactory(applicationContext)
    }

    /** Star minigame session host; scoped to the activity so a run survives screen switches. */
    private val starHostViewModel: com.rvdjv.pawnmc.user_interface.minigame.StarHostViewModel by viewModels {
        com.rvdjv.pawnmc.user_interface.minigame.StarHostViewModel.Factory(applicationContext)
    }

    /**
     * Editor view model scoped to the activity, not to the editor screen.
     *
     * Keeping one instance alive means the opened workspaces and their recent
     * files survive leaving the editor, for example after compiling from it.
     */
    private val editorViewModel: EditorViewModel by viewModels {
        EditorViewModelFactoryForActivity(applicationContext)
    }

    /**
     * Scope for the work needed to bring the app's data tables up.
     *
     * It outlives [onCreate] on purpose: the tables are no longer read on the launch
     * path (that is what made the first frame wait seconds on a low-RAM device), so the
     * load has to keep running after the method that started it returns.
     */
    private val startupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        initialUri = intent.data
        pendingXedRequest = xedRequest(intent)
        launchedForXed = pendingXedRequest != null
        // A cold start that delivers a document from another app must present a
        // clean editor, not one built on top of the last session's UI state.
        if (isExternalDocumentIntent(intent)) beginExternalFileSession()

    // The compiler libraries now ship as one archive per ABI inside the APK and live
    // in Documents/PawnMC/library/<abi>/ afterwards. Point the compiler at that folder
    // first, so nothing below has to know about the layout. Host context only:
    // listing a directory here would be IO on the first frame.
    Compiler.attachHost(applicationContext)
    // Read the syntax-highlighter marker once at process start; the editor also
    // re-reads it every time it opens, so a marker change never goes unnoticed.
    com.rvdjv.pawnmc.user_interface.editor.syntax.SyntaxHighlightState.refresh(applicationContext)
    // The data layer posts its own notifications (e.g. the compiler auto-switch
    // restart heads-up); it needs a context that outlives any single activity.
    com.rvdjv.pawnmc.apps_data.data_config.SystemNotification.attachHost(applicationContext)

        // The first frame only needs the theme, which comes from SharedPreferences. Every
        // other startup task reads and parses a multi-hundred-kilobyte asset or walks the
        // file system, so it is handed to the IO dispatcher and the UI is drawn immediately
        // instead of after all of it. The UI is expected to appear first; nothing below is
        // required for it to render, and the loaders fall back to loading on demand if a
        // screen asks for a table before this finishes.
        startupScope.launch {
            val config = ContentConfig.getInstance(applicationContext)
            // Include paths can point at folders the user deleted or an unmounted SD card.
            // Drop them once on startup so the list never shows dead entries and the
            // compiler is not handed stale -i values.
            config.pruneMissingIncludePaths()
            Compiler.resetSessionState()
            // The local compiler message explanations live in `data/_explainer.toml`; load
            // the table once so `explainCompilerOutput` never has to touch the disk per line.
            Explanations.load(applicationContext)
            // The localisation table and the Pawn symbol table are the two largest assets;
            // warming them here is what keeps the first screen from paying for them.
            AppLocalization.load(applicationContext)
            InternDat.load(applicationContext)
            // Everything user-owned now lives in Documents/PawnMC; copy the old
            // Android/data tree over once so an upgrade never strands the user's
            // scripts, logs or settings in the location an uninstall wipes.
            AppStorage.migrateLegacyDataRoot(applicationContext)
            // Unpack `lib/<abi>/<abi>.zip` into `library/<abi>/`. Idempotent: a folder
            // that already holds every library is left untouched, so this only costs a
            // directory listing after the first launch.
            LibraryStore.ensureExtracted(applicationContext)
            // `default.inc` sits beside the starter templates (`normal.pwn`, `error.pwn`,
            // `warning.pwn`) so they can call `print()` / `printf()` without an include.
            AppStorage.ensureDefaultInclude()
            UpdateManager(applicationContext).ensureVersionFileWritten()
        }

        val config = ContentConfig.getInstance(applicationContext)
        // The editor's remembered workspaces are restored only when shared storage is
        // readable. The session constructor runs during onCreate, before the "All files
        // access" check, and `AppStorage.dataRoot()` answers with a private backup in
        // that window - the JSON was then read from (and rewritten to) the wrong folder,
        // which is why a reinstall either showed no workspace or opened
        // Documents/PawnMC/workspace itself.
        lifecycle.addObserver(workspaceRestoreObserver)
        enableEdgeToEdge()
        // PocketSAMP is embedded in this process on the modern flavor; its global crash
        // handler is installed before the runtime UI can be opened, and its console is
        // mirrored into this app's own log store. Idempotent, so calling it on every
        // launch is safe. The gateway resolves the flavor implementation, so this source
        // set never references the runtime module directly (and no-ops on the Nougat
        // flavor, which has no runtime).
        PocketSampGateway.prepare(applicationContext) { line ->
            com.rvdjv.pawnmc.apps_data.data_logging._pocket_store.record(applicationContext, line)
        }
        // The ongoing session notification is a nicety, not a requirement, so the prompt
        // is fired once and a refusal only means the shade stays empty.
        requestNotificationPermissionIfNeeded()
        setContent {
            PawnMCTheme(darkTheme = resolveDarkTheme(viewModel.n_app_theme)) {
                ButtonInfoHost(this@MainActivity, config.n_app_language) {
                // Covers SettingsActivity, which is a separate entry point.
                SideEffect {
                    config.pruneMissingIncludePaths()
                }

                // The editor is opened straight away for an external document, the
                // same way the PocketSAMP shortcut skips the main screen; the main
                // screen is only drawn once the external open is known to have failed.
                var isEditorOpen by remember { mutableStateOf(launchedForXed) }
                // 1-based line the editor should jump to when opened by the bracket scan.
                var autoJumpLine by remember { mutableStateOf<Int?>(null) }
                // Null until the PocketSAMP shortcut finishes; null means "not a shortcut".
                // While it is false nothing is composed, which is what removes the main screen
                // flash between the tap and the editor. An external document resolves the same
                // way: while the picked document is being read the main screen must not flash
                // behind it, and the editor comes up once the file is actually attached.
                var xedShortcutOpened by remember { mutableStateOf(if (launchedForXed) null else false) }
                var returnToPocketSamp by remember { mutableStateOf(false) }
                val currentFilePath = viewModel.selectedFilePath
                // Which file the editor was last told to show, and the last outside-document
                // announcement that was acted on. Declared before the shortcut effect
                // because that effect consumes both (see below).
                var announcedPath by remember { mutableStateOf<String?>(null) }
                var announcedExternal by remember { mutableIntStateOf(0) }

                // The main screen's startup decision (restore the last single file or
                // leave the workspace alone) reads this live mirror; the compose-time
                // parameter can be stale when a remembered workspace is restored late.
                val workspaceIsOpen = editorViewModel.workspace.isWorkspaceOpen
                LaunchedEffect(workspaceIsOpen) {
                    viewModel.refreshWorkspaceAvailable(workspaceIsOpen)
                }

                LaunchedEffect(pendingXedRequest?.requestId) {
                    val request = pendingXedRequest ?: return@LaunchedEffect
                    val target = File(request.path)
                    val opened = if (request.workspace) {
                        if (!target.isDirectory || !target.canRead()) {
                            false
                        } else {
                            editorViewModel.workspace.openWorkspace(target)
                            editorViewModel.workspace.activeWorkspace?.root?.absolutePath == target.absolutePath
                        }
                    } else {
                        val opened = target.isFile && target.canRead() &&
                            editorViewModel.workspace.openExternalFile(target, request.displayName)
                        // A file behind an `ACTION_OPEN_XED_PATH` shortcut may live outside
                        // any workspace (PawnMC's own data folder, a cache copy); the
                        // editor still has to show it, so the buffer is attached either way.
                        if (target.isFile && target.canRead()) {
                            editorViewModel.attachFile(target.path, request.displayName, reopen = true)
                            viewModel.openStagedFile(target.path, request.displayName)
                            // The announcement effect re-opens the tab even when this path
                            // was announced before (a document the user had closed), so it
                            // has to mark the path as already announced - otherwise that
                            // effect runs again right after this one.
                            announcedPath = target.path
                            announcedExternal = viewModel.externalAnnouncementId
                        }
                        opened
                    }
                    // Opening the file is what makes the editor renderable, so the outcome is
                    // published before the editor flag: no frame draws the main screen between
                    // the shortcut and the editor, and a failure never leaves a blank surface.
                    xedShortcutOpened = opened
                    if (opened) isEditorOpen = true
                    returnToPocketSamp = opened
                    if (!opened) navigateBackToPocketSamp(openFailed = true)
                    pendingXedRequest = null
                }

                // A document opened from another app is announced through the same
                // path as a file picked on the main screen; the startup decision must
                // not fight it with the last selected file. This effect consumes the
                // "waiting" state an external cold start enters so the editor opens
                // as soon as the document has been resolved and attached.
                // The demo templates (error.pwn / warning.pwn) that belong beside the
                // starter: opened as workspace tabs once per starter rewrite, so the
                // compile-error and compile-warning flows sit one tab away just like
                // normal.pwn itself.
                LaunchedEffect(viewModel.demoAnnouncementIds, hasStoragePermission(this@MainActivity)) {
                    if (viewModel.demoAnnouncementIds == 0) return@LaunchedEffect
                    // The starter flow owns the editor now: open error.pwn / warning.pwn
                    // beside normal.pwn and close the leftover tabs first, so a previously
                    // opened file cannot stay editable behind the starter tabs.
                    val starter = viewModel.demoTemplatePaths().map(::File)
                    val normal = File(
                        com.rvdjv.pawnmc.apps_data.data_config.AppStorage.blankPawnTemplateFile().absolutePath
                    )
                    editorViewModel.workspace.openStarterTemplates(listOf(normal) + starter)
                }

                // The editor follows the file chosen on the main screen, without
                // recreating its view model so the workspaces stay intact.
                //
                // Keyed on the path only: the effect used to re-run for
                // `lastOpenedNonCompileFile` too, so every toggle back from the editor
                // re-attached and re-opened the very same file. That is what kept
                // duplicating tabs (`pawnmc-open-<nano>`) and re-opening workspaces.
                // `externalOpenKey` re-runs this block when a document arrives from
                // another app: a fresh external open must open the editor even when
                // the path is unchanged (re-opening the same file from outside).
                LaunchedEffect(currentFilePath, viewModel.externalAnnouncementId, externalOpenKey) {
                    // Only a *new* announcement re-opens a tab. The editor's back handler
                    // calls `syncEditorSelection`, which reports the very path it just
                    // showed so the main screen follows; re-opening it there put the file
                    // straight back into the editor and the user was thrown into Xed on
                    // every back press (the "cannot leave the editor" report).
                    //
                    // `attachExternalFile` (a document from outside the app) bumps the
                    // announcement counter, so a file the user closed in the editor can be
                    // reopened by opening it once more from outside. Compared against the
                    // last seen value, so it is a one-shot edge and never a "always open".
                    val announce = viewModel.externalAnnouncementId != announcedExternal
                    if (announce) announcedExternal = viewModel.externalAnnouncementId
                    if (!currentFilePath.isNullOrBlank() &&
                        (announce || announcedPath != currentFilePath)
                    ) {
                        announcedPath = currentFilePath
                        openExternalDocumentInEditor(currentFilePath, viewModel.selectedFileDisplayName, announce)
                    }
                }

                // Log-style files (.txt, .log, .cfg, .html, .sql, .json) are not meant to be
                // compiled: open Xed Editor directly instead of idling on the main
                // screen. Kept separate from the announce above so the editor opens even
                // when the file was already attached earlier.
                LaunchedEffect(viewModel.lastOpenedNonCompileFile) {
                    if (viewModel.lastOpenedNonCompileFile) {
                        isEditorOpen = true
                        viewModel.lastOpenedNonCompileFile = false
                    }
                }

                LaunchedEffect(viewModel.compileRequestId) {
                    if (!hasStoragePermission(this@MainActivity)) return@LaunchedEffect
                    val pendingPath = viewModel.consumePendingCompile() ?: return@LaunchedEffect
                    var waited = 0
                    while (viewModel.isPreparingFilesystem && waited < 100) {
                        delay(200)
                        waited++
                    }
                    viewModel.compileFile(
                        path = pendingPath,
                        isStoragePermissionGranted = true,
                        onPermissionRequired = {}
                    )
                }

                // Post-compile bracket scan found an unclosed-bracket run: open the file
                // in the editor, jump to the run line, and tell the user with two toasts.
                LaunchedEffect(viewModel.pendingAutoOpenLine) {
                    val request = viewModel.pendingAutoOpenLine ?: return@LaunchedEffect
                    viewModel.consumePendingAutoOpen() ?: return@LaunchedEffect
                    val file = File(request.path)
                    if (!file.isFile) return@LaunchedEffect
                    openExternalDocumentInEditor(request.path, file.name, true)
                    viewModel.syncEditorSelection(request.path)
                    autoJumpLine = request.line
                    isEditorOpen = true
                    val localizer = AppLocalization.shared(this@MainActivity)
                    val language = config.n_app_language
                    android.widget.Toast.makeText(
                        this@MainActivity,
                        "Opened: ${file.name}",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                    android.widget.Toast.makeText(
                        this@MainActivity,
                        localizer.get(
                            "explainer.bracket.run.opened",
                            language,
                            "Possible unclosed bracket found; the hint was added to the opened file."
                        ),
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    // Every compile the app starts - the main screen button, a pending
                    // request, or the editor hand-off - flips viewModel.isCompiling; the
                    // Star panel is driven off that edge only. It is checked again on
                    // each compile, so a NoStar change applies to the next run at once.
                    LaunchedEffect(viewModel.isCompiling) {
                        if (viewModel.isCompiling) starHostViewModel.onCompileRequested()
                    }
                    // A shortcut straight into Xed skips the main screen entirely: it is
                    // neither composed behind the editor nor shown for a frame before the
                    // editor appears, so the shortcut behaves like a direct transition
                    // instead of replaying a manual tap. While the pending request resolves,
                    // [xedShortcutOpened] is null and nothing is drawn at all.
                    val xedReady = editorViewModel.workspace.isWorkspaceOpen || !currentFilePath.isNullOrBlank()
                    val editorVisible = isEditorOpen && xedReady
                    // While a shortcut is still resolving, draw nothing rather than the main
                    // screen; once it fails, the main screen comes back with the error.
                    if (!editorVisible && xedShortcutOpened != null) {
                        // The main screen always wears the dark palette, on every theme:
                        // light and dark render it identically - black surfaces, dark
                        // container boxes on every button (cancel compilation, amx to
                        // archive, the scroll arrows), the dark-theme typography and text
                        // colors on the compiler output - so it keeps its own signature
                        // look with no white anywhere. The editor and PocketSAMP, drawn
                        // right below, stay on the regular theme-driven scheme.
                        MainDarkTheme {
                            MainScreen(
                            viewModel = viewModel,
                            editorOpen = isEditorOpen,
                            onEditorClick = {
                                isEditorOpen = true
                            },

                            onSettingsClick = {
                                startActivity(Intent(this@MainActivity, SettingsActivity::class.java))
                            },
                            onOpenSettingsTarget = { target ->
                                startActivity(
                                    Intent(this@MainActivity, SettingsActivity::class.java).apply {
                                        putExtra(SettingsActivity.EXTRA_FOCUS_TARGET, target.name)
                                    }
                                )
                            },
                            initialUri = initialUri,
                            workspaceAvailable = editorViewModel.workspace.isWorkspaceOpen,
                        )
                        }
                    }
                    if (editorVisible) {
                        EditorScreen(
                            viewModel = editorViewModel,
                            onNavigateBack = {
                                isEditorOpen = false
                                autoJumpLine = null
                                if (returnToPocketSamp) {
                                    returnToPocketSamp = false
                                    navigateBackToPocketSamp()
                                } else {
                                    if (!editorViewModel.workspace.isWorkspaceOpen &&
                                        editorViewModel.filePath.isNotBlank()
                                    ) {
                                        viewModel.syncEditorSelection(editorViewModel.filePath)
                                    } else {
                                        viewModel.loadLastSelectedFile()
                                    }
                                }
                            },
                            editorBackgroundColor = viewModel.n_editor_background_color,
                            compileOutput = when {
                                viewModel.isCompiling && viewModel.outputText.isBlank() -> "Compiling...\n"
                                viewModel.hasCompilerOutput -> viewModel.outputText
                                else -> ""
                            },
                            isCompiling = viewModel.isCompiling,
                            hasCompiled = viewModel.lastExitCode != null,
                            amxAvailable = !viewModel.isCompiling &&
                                viewModel.archiveableAmxOutput != null &&
                                viewModel.lastExitCode == 0,
                            // The compile just wrote injector_data.json; Xed re-applies the
                            // hints the moment this changes, so the comment shows up on the
                            // broken line while the user is still in the editor.
                            diagnosticsRevision = viewModel.diagnosticsRevision,
                            sessionKey = externalOpenKey,
                            onCompileRequest = { path ->
                                viewModel.requestCompileFromEditor(path)
                            },
                            onCancelCompile = {
                                viewModel.cancelCompile()
                            },
                            onAmxCompilationStarted = { fromPortal ->
                                viewModel.clearCompiledAmxOutput()
                                // A Developer Portal `pawncc` run must never show the Star
                                // minigame (not even when the `._nostar` marker is absent).
                                // Other compile paths (main button, editor) still trigger it.
                                if (!fromPortal) starHostViewModel.onCompileRequested()
                            },
                            onAmxCompilationFinished = { source, options, exitCode ->
                                viewModel.recordAmxCompilation(source, options, exitCode)
                            },
                            onDiagnosticsChanged = { viewModel.notifyDiagnosticsChanged() },
                            onReturnToBlankPawn = { viewModel.ensureAndOpenBlankPawn() },
                            autoJumpLine = autoJumpLine
                        )
                    }
                    // Star minigame floats above whichever screen started the compile;
                    // it never blocks, cancels, or resets the compilation itself.
                    com.rvdjv.pawnmc.user_interface.minigame.StarGameHost(
                        host = starHostViewModel,
                        appLanguage = config.n_app_language,
                        localizer = AppLocalization.shared(this@MainActivity)
                    )
                }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        initialUri = intent.data
        pendingXedRequest = xedRequest(intent)
        if (pendingXedRequest != null) launchedForXed = true
        // A document opened from another app into an already-running activity must
        // start a fresh editor session: bump the session key so the previous
        // interface state (workspace panel, floating controls, tabs, dialogs)
        // cannot survive into the newly opened file.
        if (isExternalDocumentIntent(intent)) beginExternalFileSession()
        if (intent.data != null) {
            viewModel.handleInitialUri(intent.data)
        }
    }

    override fun onResume() {
        super.onResume()
        ContentConfig.reloadFromFile(applicationContext)
        viewModel.refreshTheme()
        viewModel.refreshLanguage()
        viewModel.refreshEditorBackgroundColor()
        viewModel.refreshCompilerVersion()
    }

    /**
     * Asks for `POST_NOTIFICATIONS` once on API 33+.
     *
     * The result is deliberately not observed: [MainNotification] re-checks the grant on
     * every update, so a later grant (from system settings) starts working without this
     * activity having to remember anything, and a refusal costs nothing but the shade.
     */
    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) return
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
            .launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}
