package com.rvdjv.pawnmc.user_interface.editor.xedapi
import com.rvdjv.pawnmc.apps_data.data_logging.fault
import com.rvdjv.pawnmc.apps_data.data_logging.PawnMcFault

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FindReplace
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.TimerOff
import androidx.compose.material.icons.filled.PrecisionManufacturing
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.automirrored.filled.WrapText
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Code
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import android.app.Activity
import android.content.pm.ActivityInfo
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.rvdjv.pawnmc.apps_data.data_compiler.Compiler
import com.rvdjv.pawnmc.apps_data.data_compiler.DiagnosticsStore
import com.rvdjv.pawnmc.user_interface._Icons
import com.rvdjv.pawnmc.user_interface.common.Button.buttonInfoAction
import com.rvdjv.pawnmc.user_interface.editor.xedapi.ExplainInjector
import com.rvdjv.pawnmc.apps_data.data_config.AppLocalization
import com.rvdjv.pawnmc.apps_data.data_config.ContentConfig
import com.rvdjv.pawnmc.user_interface.editor.workspace.MAX_OPEN_WORKSPACES
import com.rvdjv.pawnmc.user_interface.editor.workspace.OpenDocument
import com.rvdjv.pawnmc.user_interface.editor.workspace.Workspace
import com.rvdjv.pawnmc.user_interface.editor.workspace.WorkspaceSession
import com.rvdjv.pawnmc.user_interface.editor.workspace.WorkspaceSearchHit
import com.rvdjv.pawnmc.user_interface.editor.workspace.buildFolderPickerIntent
import com.rvdjv.pawnmc.user_interface.editor.workspace.buildFilePickerIntent
import com.rvdjv.pawnmc.user_interface.editor.workspace.SourceStaging
import com.rvdjv.pawnmc.user_interface.editor.workspace.isEditorOpenableExtension
import com.rvdjv.pawnmc.user_interface.editor.workspace.resolveTreeToFile
import com.rvdjv.pawnmc.user_interface.editor.workspace.BuiltInFolderBrowser
import com.rvdjv.pawnmc.user_interface.editor.workspace.FolderPickerSourceDialog
import com.rvdjv.pawnmc.user_interface.editor.syntax.CodeLanguages
import com.rvdjv.pawnmc.user_interface.editor.syntax.SyntaxHighlightState
import com.rvdjv.pawnmc.user_interface.editor.workspace.WorkspacePanel
import com.rvdjv.pawnmc.user_interface.editor.portal.DeveloperPortal
import io.github.rosemoe.sora.event.ContentChangeEvent
import io.github.rosemoe.sora.event.SelectionChangeEvent
import io.github.rosemoe.sora.widget.CodeEditor
import io.github.rosemoe.sora.widget.component.EditorAutoCompletion
import io.github.rosemoe.sora.widget.schemes.EditorColorScheme
import io.github.rosemoe.sora.widget.schemes.SchemeDarcula
import io.github.rosemoe.sora.widget.schemes.SchemeEclipse
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.delay
import java.io.File
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    viewModel: EditorViewModel,
    onNavigateBack: () -> Unit,
    editorBackgroundColor: String? = null,
    compileOutput: String = "",
    isCompiling: Boolean = false,
    /** True once a compile has finished; tints the workspace jump button green. */
    hasCompiled: Boolean = false,
    /** True while a compiled .amx exists, so the workspace download can offer it. */
    amxAvailable: Boolean = false,
    /** Bumped by the host after a run that wrote diagnostics; pulls the hints at once. */
    diagnosticsRevision: Int = 0,
    onCompileRequest: (String) -> Unit = {},
    onCancelCompile: () -> Unit = {},
    /** Called when a compile starts; [fromPortal] is true for a Developer Portal `pawncc` run. */
    onAmxCompilationStarted: (fromPortal: Boolean) -> Unit = {},
    onAmxCompilationFinished: (String, List<String>, Int) -> Unit = { _, _, _ -> },
    /** Lets Discard tell the host the JSON changed, so other screens re-read it. */
    onDiagnosticsChanged: () -> Unit = {},
    /** Called when the last workspace closes and the editor should return to normal.pwn. */
    onReturnToStarterTemplate: () -> Unit = {},
    /**
     * Identifies the editor session the host wants rendered.
     *
     * The host bumps this every time a document arrives from another app. The
     * editor keys its layout state on it, so a fresh session starts with the
     * same clean surface as opening a file normally: no restored workspace panel,
     * no temporary overlay, no stale floating-control positions and no open
     * dialogs inherited from the previous interface.
     */
    sessionKey: Int = 0
) {
    val context = LocalContext.current
    // Clean layout state for the session: every piece of UI that should not leak
    // across an external open is keyed on `sessionKey`, so a new session starts
    // fresh instead of carrying residuals from the previous interface. The
    // floating controls (compile button, rectangle toolbar, round actions) key
    // their own drag offsets on the same session below.
    val sessionEpoch = sessionKey
    // Folder picker that saves the compiled .amx archive when the workspace panel's
    // download dialog picks "Compiled .amx". Mirrors the main screen's archive flow.
    val archiveScope = rememberCoroutineScope()
    var pendingAmxToArchive by remember { mutableStateOf<java.io.File?>(null) }
    // The compiled .amx of the most recent successful run, located by the editor
    // itself; null while nothing compilable is on disk (failed compile or none yet).
    var compiledAmxFile by remember { mutableStateOf<java.io.File?>(null) }
    val canOfferAmxArchive = compiledAmxFile != null && !isCompiling && hasCompiled
    // Save-choice dialog: when a workspace folder is open the shared Save All /
    // Save As button asks which action is wanted before doing anything.
    var showSaveChoiceDialog by remember(sessionEpoch) { mutableStateOf(false) }
    // Set when Save is pressed on a document whose file no longer exists at its path
    // (renamed/removed outside the editor): the save is forced through Save As.
    var pendingSaveAsForMissingFile by remember(sessionEpoch) { mutableStateOf(false) }
    // Set when the open document's file changed on disk behind the editor's back; the
    // user is asked to Save As or Reopen before the two texts overlap.
    var externalChangePath by remember(sessionEpoch) { mutableStateOf<String?>(null) }
    val archiveFolderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        val archive = pendingAmxToArchive
        pendingAmxToArchive = null
        if (archive == null || treeUri == null) return@rememberLauncherForActivityResult
        archiveScope.launch {
            val saved = runCatching {
                com.rvdjv.pawnmc.apps_data.data_compiler.AmxToArchive.saveToFolder(
                    context, archive, treeUri
                )
            }
            runCatching {
                com.rvdjv.pawnmc.apps_data.data_compiler.AmxToArchive.deleteTemporaryZip(archive)
            }
            Toast.makeText(
                context,
                if (saved.isSuccess) ".amx archive saved successfully"
                else "Failed to save .amx archive",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    /** Zips the located .amx output and opens the folder picker for it. */
    fun archiveCompiledAmx() {
        val amxFile = compiledAmxFile ?: return
        archiveScope.launch {
            runCatching {
                val archive = com.rvdjv.pawnmc.apps_data.data_compiler.AmxToArchive
                    .createZip(amxFile, context.cacheDir)
                pendingAmxToArchive = archive
                archiveFolderPicker.launch(null)
            }.onFailure {
                pendingAmxToArchive = null
                Toast.makeText(
                    context,
                    "Failed to create .amx archive: ${it.message ?: "unknown error"}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }
    // Shared across screens so the localisation asset is read and parsed only once
    // per process; the main screen also warms it up in the background.
    val localizer = remember(context) { AppLocalization.shared(context) }
    val appLanguage = remember(context) { ContentConfig.getInstance(context).n_app_language }
    val appColorScheme = MaterialTheme.colorScheme
    // Auto-close rule from settings, re-read when the screen re-enters so a
    // change in Settings is picked up without touching the widget internals.
    /** Live toggle for the auto-close behaviour (drives the editor directly). */
    var editorAutoCloseEnabled by remember {
        mutableStateOf(ContentConfig.getInstance(context).n_editor_auto_close != ContentConfig.EditorAutoClose.SMART)
    }
    // The quotes (" and ') follow the same rule as the brackets when this switch
    // is on; off they stay a plain character, so an apostrophe never doubles.
    var editorQuoteCloseEnabled by remember {
        mutableStateOf(ContentConfig.getInstance(context).n_editor_quote_close)
    }
    // The stored mode stays available for a user who picked "Smart pair" in
    // Settings; the toggle switches between that mode and fully-off.
    val storedAutoCloseMode by remember {
        mutableStateOf(ContentConfig.getInstance(context).n_editor_auto_close)
    }
    val editorScheme = remember(appColorScheme, editorBackgroundColor) {
        buildEditorScheme(appColorScheme, editorBackgroundColor)
    }
    // Tracks which scheme instance is currently applied to the native CodeEditor so
    // `update` only re-tints when the theme actually changed. Deliberately a plain
    // holder (not snapshot state) because it is written during composition.
    val appliedScheme = remember { EditorSchemeHolder }
    // Same idea for the language: switching files re-installs the highlighter only when
    // the extension actually changed, so typing never re-tokenises the document.
    val appliedLanguage = remember { LanguageHolder() }
    var editorRef by remember { mutableStateOf<CodeEditor?>(null) }

    var canUndo by remember { mutableStateOf(false) }
    var canRedo by remember { mutableStateOf(false) }
    // Both readouts are 0-based exactly as Sora reports them; the status bar adds
    // the one-based offset when it renders. Keeping the raw value here is what
    // stopped the "Line 4 -> 5" drift: the old code stored `leftLine + 1` and the
    // status bar's formatter added its own +1 on top of it.
    var cursorLine by remember { mutableIntStateOf(0) }
    var cursorCol by remember { mutableIntStateOf(0) }

    var showExitDialog by remember(sessionEpoch) { mutableStateOf(false) }
    /** Shown when the user asks to close a workspace while files are dirty. */
    var showCloseWorkspaceDialog by remember(sessionEpoch) { mutableStateOf(false) }
    /** Which workspaces the pending close-workspace dialog refers to. */
    var closeWorkspaceTargets by remember(sessionEpoch) { mutableStateOf<List<Workspace>>(emptyList()) }
    var showWorkspaceSelectorDialog by remember(sessionEpoch) { mutableStateOf(false) }
    var selectedWorkspacePath by remember(sessionEpoch) { mutableStateOf<String?>(null) }
    var showMenu by remember(sessionEpoch) { mutableStateOf(false) }
    var showNewFileDialog by remember(sessionEpoch) { mutableStateOf(false) }
    var newFileName by remember(sessionEpoch) { mutableStateOf("Server.pwn") }
    var newFileParent by remember(sessionEpoch) { mutableStateOf<File?>(null) }
    var showNewFolderDialog by remember(sessionEpoch) { mutableStateOf(false) }
    var newFolderName by remember(sessionEpoch) { mutableStateOf("gamemodes") }
    var showSearchBar by remember(sessionEpoch) { mutableStateOf(false) }
    var showJumpDialog by remember(sessionEpoch) { mutableStateOf(false) }

    fun openNewFileDialog(directory: File) {
        newFileParent = directory
        newFileName = "Server.pwn"
        showNewFileDialog = true
    }

    fun openNewFolderDialog(directory: File) {
        newFileParent = directory
        newFolderName = "gamemodes"
        showNewFolderDialog = true
    }

    fun dismissAutoCompletion() {
        hideAutoCompletion(editorRef)
    }

    var showAboutDialog by remember(sessionEpoch) { mutableStateOf(false) }
    var showHashDialog by remember(sessionEpoch) { mutableStateOf(false) }
    var showHashAlgorithmMenu by remember(sessionEpoch) { mutableStateOf(false) }
    var hashAlgorithm by remember { mutableStateOf("SHA-256") }
    var hashText by remember { mutableStateOf("") }
    var hashResult by remember { mutableStateOf<String?>(null) }
    var hashError by remember { mutableStateOf<String?>(null) }
    var hashTextMode by remember { mutableStateOf(false) }
    var hashFileUri by remember { mutableStateOf<Uri?>(null) }
    var hashFileName by remember { mutableStateOf<String?>(null) }
    var isHashing by remember { mutableStateOf(false) }
    var noticeMessage by remember { mutableStateOf<String?>(null) }
    var isQuickSymbolBarVisible by remember(sessionEpoch) { mutableStateOf(true) }

    // ------------------------------------------------------------------
    // Workspace: several files/folders open at once, Visual Studio style.
    // Declared before the explain-sync loop because the loop reads the
    // active document path from it.
    // ------------------------------------------------------------------
    val workspace = viewModel.workspace
    val scope = rememberCoroutineScope()

    // Debounced caret readout: the status bar and the quick-bar row only refresh
    // once the user stops moving (carrying a tap or drag over several lines must
    // not make the number flicker on every step). The pending job is cancelled and
    // re-armed on each movement, so only the resting caret position is published.
    var cursorReadoutJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val publishCursorReadout: (Int, Int) -> Unit = { line, column ->
        cursorReadoutJob?.cancel()
        cursorReadoutJob = scope.launch {
            delay(CURSOR_READOUT_IDLE_MS)
            cursorLine = line
            cursorCol = column
        }
    }

    /** How often the explainer JSON is re-read for hint injection. */
    val explainCycleMs = remember { ExplainInjector.CYCLE_INTERVAL_MS }

    /** Bumped whenever a new cycle should start right away (open, or compile done). */
    var explainCycleTick by remember { mutableIntStateOf(0) }

    // Tracks which buffer the native editor is showing, so switching workspace
    // files pushes new text only when the file really changed. Declared here because
    // the explainer pass below binds its target identity to it.
    val loadedBuffer = remember { LoadedBufferHolder() }

    /**
     * The one in-flight explainer job.
     *
     * The editor widget is shared and its buffer is swapped per tab, so two passes
     * must never run at once, and an old pass must not keep going after the user
     * moved to another file. Every new request cancels the previous job and the
     * result is guarded by the buffer identity snapshot below - the "c.pwn gets
     * b.pwn's hints" report.
     */
    var explainInjectJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    /** The buffer identity the next inject pass is bound to (path + widget buffer). */
    val currentExplainTarget: () -> String? = {
        if (workspace.isWorkspaceOpen) {
            workspace.activeDocument?.file?.absolutePath
        } else {
            viewModel.filePath.takeIf { it.isNotBlank() }
        }
    }

    /**
     * Applies the explain hints for the file now shown in the editor, without waiting
     * for the next periodic cycle.
     *
     * Lines that already carry a hint are skipped, not overwritten; a record the user
     * discarded was cleared from the store, so there is nothing left to print either.
     * The pass carries the file's identity from the moment it is requested and only
     * writes while that identity is still the one on screen.
     */
    fun refreshExplainHints() {
        val editor = editorRef ?: return
        val path = currentExplainTarget() ?: return
        // Snapshot the target's identity: the document object it points at and the
        // buffer the widget is showing for it. The pass may only write while the
        // widget still shows THIS path's buffer - a tab switch while the job was in
        // IO makes the check false and the result is dropped.
        val targetDocument = if (workspace.isWorkspaceOpen) workspace.activeDocument else null
        val isStillTarget: () -> Boolean = {
            val sameTarget = currentExplainTarget() == path
            val sameDocument = if (workspace.isWorkspaceOpen) {
                workspace.activeDocument === targetDocument
            } else {
                true
            }
            sameTarget && sameDocument && loadedBuffer.path == path
        }
        explainInjectJob?.cancel()
        explainInjectJob = scope.launch {
            // The tab switch is rendered by the AndroidView `update` block on a later
            // frame: wait briefly for the widget to actually hold this path's buffer,
            // otherwise the identity check below would see the previous file's text.
            var waited = 0
            while (loadedBuffer.path != path && waited < 30) {
                delay(16)
                waited++
            }
            ExplainInjector.inject(editor, path, context, isStillTarget)
        }
    }

    // A finished compile that produced errors/warnings wrote the JSON: pull it now.
    LaunchedEffect(diagnosticsRevision) {
        if (diagnosticsRevision > 0) refreshExplainHints()
    }
    // The end of a run is the second trigger: the compile may have finished while the
    // JSON was still being written, so the falling edge re-reads it once more.
    LaunchedEffect(isCompiling) {
        if (!isCompiling) refreshExplainHints()
    }

    // Compile result toast: show once when a compile that ran in this editor session finishes.
    var editorWasCompiling by remember { mutableStateOf(isCompiling) }
    var editorCompileResultShown by remember { mutableStateOf(false) }
    LaunchedEffect(isCompiling) {
        if (!isCompiling && editorWasCompiling && hasCompiled && !editorCompileResultShown) {
            editorCompileResultShown = true
            Toast.makeText(
                context,
                "Compilation finished | check output",
                Toast.LENGTH_SHORT
            ).show()
        }
        if (isCompiling) editorCompileResultShown = false
        editorWasCompiling = isCompiling
    }
    // Inject explainer hints whenever the active workspace document (or the standalone
    // file) changes, so include files that had errors get their explainer comments as soon
    // as they are opened - not just the main compiled file.
    LaunchedEffect(workspace.activeDocument?.file?.absolutePath, viewModel.filePath) {
        refreshExplainHints()
    }

    /**
     * Explainer sync loop: every six minutes - and once right after the screen opens -
     * the compiled diagnostics JSON is read and the pending explainer comments are applied.
     * The compile path does not wait for this timer: [diagnosticsRevision] and the falling
     * edge of [isCompiling] trigger a refresh immediately, so the comment is printed on the
     * broken line the moment the run ends.
     */
    LaunchedEffect(explainCycleTick) {
        if (explainCycleTick > 0) {
            refreshExplainHints()
        }
        while (true) {
            delay(explainCycleMs)
            // Same identity-bound path as every other trigger: the periodic pass
            // must not bypass the buffer check or leave a stale job running.
            refreshExplainHints()
        }
    }

    // Start the first cycle immediately when the editor appears.
    LaunchedEffect(Unit) { explainCycleTick++ }

    /**
     * Master toggle for the whole floating-button stack.
     *
     * Off hides every floating control | Developer Portal, orientation,
     * workspace panel, the rectangle toolbar, the compile button | leaving only
     * the code canvas. Toggled from the overflow menu ("Hide floating buttons"),
     * because a clean reading surface was the one thing the editor could not
     * offer while four buttons floated over it.
     */
    var floatingButtonsHidden by remember(sessionEpoch) { mutableStateOf(false) }

    /**
     * Syntax-highlighter switch, re-read from the `Documents/PawnMC/_noSyntaxH`
     * marker every time this editor session opens - never just a transient UI value.
     */
    var syntaxHighlightDisabled by remember(sessionEpoch) {
        mutableStateOf(SyntaxHighlightState.refresh(context))
    }

    var searchQuery by remember(sessionEpoch) { mutableStateOf("") }
    var searchActive by remember(sessionEpoch) { mutableStateOf(false) }
    var replaceQuery by remember(sessionEpoch) { mutableStateOf("") }
    var showReplaceRow by remember(sessionEpoch) { mutableStateOf(false) }

    var isWordWrap by remember(sessionEpoch) { mutableStateOf(false) }
    var isReadOnly by remember(sessionEpoch) { mutableStateOf(false) }
    var isLineNumbers by remember(sessionEpoch) { mutableStateOf(true) }

    /**
     * Whether the custom scrollbar gutter (the bar plus its two line
     * numbers) is shown at all. Toggleable from the overflow menu, like
     * the floating buttons, so the reader can decide how clean the
     * canvas is.
     */
    var gutterScrollbarVisible by remember(sessionEpoch) { mutableStateOf(true) }

    // ------------------------------------------------------------------
    // Workspace: declared above, before the explain-sync loop; the scope
    // is declared next to it because the instant hint refresh launches
    // through it.
    // ------------------------------------------------------------------
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner, workspace) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                workspace.openWorkspaces.forEach { openWorkspace ->
                    workspace.refreshTree(openWorkspace)
                }
                // A folder that was deleted or unmounted while the app was in the
                // background is dropped here, and the remembered list follows, so a
                // dead path is not offered again on the next launch.
                workspace.closeMissingWorkspaces()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // The panel opens in front when a workspace is open; a restored session therefore
    // shows its folders instead of an empty editor with a hidden panel. A fresh
    // external-file session starts with the panel closed so the editor opens
    // clean, like opening a file normally within PawnMC.
    var isExplorerVisible by remember(sessionEpoch) {
        mutableStateOf(if (sessionKey > 0) false else workspace.isWorkspaceOpen)
    }
    var explorerOffset by remember(sessionEpoch) { mutableStateOf(IntOffset.Zero) }
    var isPawnTerminalVisible by remember(sessionEpoch) { mutableStateOf(false) }
    // Landscape toggle: `true` forces landscape, `false` releases the lock back to
    // whatever orientation the activity reports by default (portrait).
    var isLandscapeForced by remember(sessionEpoch) { mutableStateOf(false) }
    // The portal mirrors the stored compiler selection; it never holds a private
    // 3.10.7 default that would disagree with Settings. `switch` stores the version
    // plus Forced mode through `Compiler.bindForcedContentVersion`, so the next
    // portal `pawncc` run and the Settings screen both read the switched version.
    val portalConfig = remember(context) { ContentConfig.getInstanceOrNull() ?: ContentConfig.getInstance(context) }
    val activeCompilerReady = remember(Compiler.libraryReadinessRevision, portalConfig.n_compiler_version) {
        Compiler.isLibraryReady(portalConfig.n_compiler_version)
    }
    var pawnConsoleVersion by remember { mutableStateOf(portalConfig.n_compiler_version) }
    var editorCompileRequestAtMs by remember { mutableStateOf<Long?>(null) }
    fun editorCompileCooldownActive(now: Long = System.currentTimeMillis()): Boolean =
        editorCompileRequestAtMs?.let { now - it < 2_000L } == true
    fun editorCompileRequestAccepted(): Boolean {
        val now = System.currentTimeMillis()
        if (editorCompileCooldownActive(now)) {
            Toast.makeText(context, "Compile cooldown: wait 2 seconds", Toast.LENGTH_SHORT).show()
            return false
        }
        editorCompileRequestAtMs = now
        return true
    }
    LaunchedEffect(isPawnTerminalVisible) {
        if (isPawnTerminalVisible) pawnConsoleVersion = portalConfig.n_compiler_version
    }
    var explorerWidth by remember(sessionEpoch) { mutableFloatStateOf(320f) }
    var toolPanelMode by remember(sessionEpoch) { mutableStateOf<ToolPanelMode?>(null) }
    // Focus modes: when either floating surface expands to the whole canvas, the
    // rest of the floating stack steps aside until it is collapsed again.
    var isPortalExpanded by remember(sessionEpoch) { mutableStateOf(false) }
    var isPanelExpanded by remember(sessionEpoch) { mutableStateOf(false) }
    // Ticked only by the compile button: the panel then scrolls straight to the
    // compiler output instead of leaving the log under the folder list. Opening
    // the panel normally never ticks it, so browsing is not yanked downwards.
    var compileFocusToken by remember { mutableIntStateOf(0) }
    var toolFind by remember { mutableStateOf("") }
    var toolReplace by remember { mutableStateOf("") }
    var isToolBusy by remember { mutableStateOf(false) }
    // Bumped when a tool rewrote the file behind the editor, so the widget is
    // reloaded even though the document instance itself did not change.
    var editorReloadToken by remember { mutableIntStateOf(0) }

    // The active file decides the language: Pawn scripts keep the Pawn highlighter,
    // while an SA-MP `server.cfg` switches to the config highlighter and completion.
    //
    // Priority: the workspace's active document always wins. A single-file buffer (the
    // file the main screen selected, or an outside document) is only rendered when the
    // workspace has no active document at all. The previous rule let a leftover
    // single-file path - typically the normal.pwn starter or the last file picked on the
    // main screen - shadow every workspace tab: tapping another file switched the tab
    // strip while the canvas kept rendering that stale standalone buffer, which is the
    // "opening a file does nothing" report.
    val workspaceDocument = workspace.activeDocument
    val standaloneFile = workspaceDocument == null && viewModel.showsStandaloneFile
    val activeDocument = workspaceDocument
    val activeFilePath = resolveEditorActiveFilePath(
        workspaceFilePath = activeDocument?.file?.absolutePath,
        standaloneFilePath = viewModel.filePath,
        standaloneFileVisible = standaloneFile,
        workspaceOpen = workspace.isWorkspaceOpen
    )
    // With no file open (no workspace document, no standalone buffer) the canvas must
    // not accept edits: an empty workspace used to stay editable on a stale buffer.
    val editorEditable = !isReadOnly && (activeDocument != null || standaloneFile)

    // The workspace lists are plain scans, so a document being registered or a folder
    // being opened never invalidated this screen by itself: the tab strip followed the
    // tap while the canvas kept the previous buffer (the "clicking another file does
    // nothing" report). The session therefore reports every such change here, and the
    // buffer shown by the widget is re-evaluated below.
    DisposableEffect(workspace) {
        val previous = workspace.onWorkspaceObservationInvalidated
        workspace.onWorkspaceObservationInvalidated = {
            previous()
            viewModel.invalidateWorkspaceObservation()
        }
        onDispose { workspace.onWorkspaceObservationInvalidated = previous }
    }
    val codeLanguage = remember(activeFilePath, appLanguage, syntaxHighlightDisabled) {
        // The analyzer itself skips colouring while the `_noSyntaxH` marker exists;
        // including the flag in the remember key makes toggling it re-install a fresh
        // language object so the currently open file is re-analysed right away.
        CodeLanguages.forFile(activeFilePath?.let(::File), appLanguage)
    }

    val hasUnsavedChanges =
        if (!standaloneFile && workspace.isWorkspaceOpen) {
            workspace.hasDirtyDocuments
        } else {
            !viewModel.isTemporaryFile && viewModel.hasUnsavedChanges
        }
    // A file is shown only when a workspace document is active or the standalone buffer
    // is really rendered. When the user closes every file, nothing must linger from the
    // previous document - no title, no path, and no editable buffer.
    val hasOpenFile = activeDocument != null || standaloneFile
    val displayFileName = when {
        activeDocument != null -> activeDocument.name
        standaloneFile -> viewModel.visibleFileName +
            if (viewModel.isTemporaryFile) " (internal temporary)" else ""
        else -> "No file open"
    }
    val displayFilePath = when {
        activeDocument != null -> activeDocument.file.path
        standaloneFile -> viewModel.filePath
        else -> ""
    }
    val workspaceHasNoActiveFile = workspace.isWorkspaceOpen && activeDocument == null

    // ------------------------------------------------------------------
    // The built-in browser is offered through a button instead of a source
    // chooser; the picker itself is a plain ACTION_OPEN_DOCUMENT_TREE wrapped in
    // Intent.createChooser, so installed managers (ZArchiver and friends) answer
    // the system chooser directly.
    // ------------------------------------------------------------------
    var showBuiltInWorkspaceBrowser by remember(sessionEpoch) { mutableStateOf(false) }
    /** Source chooser shown before a folder pick (system vs built-in). */
    var showFolderSourceDialog by remember(sessionEpoch) { mutableStateOf(false) }

    /** Folder waiting to be opened once the user decides about unsaved files. */
    var pendingWorkspaceFolder by remember(sessionEpoch) { mutableStateOf<File?>(null) }
    /** Shown when opening a workspace while dirty files exist. */
    var showSaveBeforeWorkspaceDialog by remember(sessionEpoch) { mutableStateOf(false) }

    /** Opens the picked folder as the active workspace. */
    fun openWorkspaceFolder(folder: File) {
        val dirty = workspace.allDirtyDocuments
        if (dirty.isNotEmpty()) {
            pendingWorkspaceFolder = folder
            showSaveBeforeWorkspaceDialog = true
            return
        }
        workspace.openWorkspace(folder)
        isExplorerVisible = true
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val pickedUri = result.data?.data ?: return@rememberLauncherForActivityResult
        scope.launch {
            val folder = resolveTreeToFile(context, pickedUri)
            if (folder != null) {
                // Opening a folder replaces whatever single file was open before.
                openWorkspaceFolder(folder)
            } else {
                Toast.makeText(
                    context,
                    "That folder is not on local storage, the editor cannot browse it",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    /** Entry point of every "open a workspace folder" affordance. */
    fun requestWorkspaceFolder() {
        // Folder picks get their own source dialog: file managers that only register
        // files (ZArchiver and friends) never show up for ACTION_OPEN_DOCUMENT_TREE, so
        // the chooser would look broken. Offering the built-in browser next to the
        // system picker keeps both routes reachable.
        showFolderSourceDialog = true
    }

    if (showFolderSourceDialog) {
        FolderPickerSourceDialog(
            localizer = localizer,
            language = appLanguage,
            title = "Open workspace folder with",
            onSystemPicker = {
                folderPickerLauncher.launch(Intent.createChooser(buildFolderPickerIntent(), null))
            },
            onBuiltInPicker = { showBuiltInWorkspaceBrowser = true },
            onDismiss = { showFolderSourceDialog = false }
        )
    }

    val pawnFilePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val pickedUri = result.data?.data ?: return@rememberLauncherForActivityResult
        scope.launch {
            // The document is opened in place on shared storage; a provider whose id
            // does not map to a real path (zip entry, cloud provider) is refused rather
            // than copied into the cache - a staged copy left the user's own file
            // untouched on save and compile. The editor accepts every text-like format
            // (Pawn sources, includes, cfg, txt, log, html, sql, json, ini, xml ...).
            val file = runCatching {
                withContext(Dispatchers.IO) { SourceStaging.resolveRealFile(context, pickedUri) }
            }.getOrNull()
            if (file == null) {
                Toast.makeText(
                    context, "That document could not be read", Toast.LENGTH_LONG
                ).show()
                return@launch
            }
            val displayName = runCatching { SourceStaging.documentDisplayName(context, pickedUri) }
                .getOrNull() ?: file.name
            when {
                !isEditorOpenableExtension(displayName) ->
                    Toast.makeText(
                        context,
                        "Only .pawn, .pwn, .p, .inc, .cfg, .txt, .log, .html, .sql, .json, .ini, .xml and similar text files are supported",
                        Toast.LENGTH_LONG
                    ).show()
                else -> {
                    workspace.openExternalFile(file, displayName)
                    if (workspace.activeDocument?.file == file) isExplorerVisible = true
                    else Toast.makeText(context, "Could not open file (workspace limit reached)", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    // Informational save results ("Nothing to save", "Saved N file(s) ...") are shown
    // as a compact toast widget right away instead of the large notice dialog - the
    // dialog used to appear late (after returning to the editor a second time) and
    // blocked the screen for a plain confirmation. Errors and real warnings keep the
    // dialog.
    val showEditorStatusMessage: (String) -> Unit = { message ->
        val trimmed = message.trim()
        val informational = trimmed.equals("Nothing to save", ignoreCase = true) ||
            trimmed.startsWith("Saved ", ignoreCase = true) ||
            trimmed.startsWith("Saved successfully", ignoreCase = true)
        if (informational) {
            android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_SHORT).show()
        } else {
            noticeMessage = message
        }
    }

    /** Shows the workspace's pending status message right now (toast/dialog) and clears it. */
    fun consumeWorkspaceStatusNow() {
        workspace.statusMessage?.let { message ->
            showEditorStatusMessage(message)
            workspace.clearStatusMessage()
        }
    }

    LaunchedEffect(workspace.statusMessage) {
        consumeWorkspaceStatusNow()
    }

    LaunchedEffect(compileOutput, isCompiling) {
        if (isCompiling || compileOutput.isNotBlank()) isExplorerVisible = true
    }

    LaunchedEffect(activeFilePath, standaloneFile, viewModel.isTemporaryFile) {
        if (standaloneFile && viewModel.isTemporaryFile) {
            onReturnToStarterTemplate()
        }
    }

    /**
     * Pushes the widget's live text into the active document before a save.
     *
     * The document's `content` only tracks changes through `ContentChangeEvent`; a save
     * that lands before that event ran (a fast edit-and-save) wrote the old buffer and
     * left the file empty or stale - the reported "buffer editing sama sekali tidak
     * tersimpan". Copying the live text here makes the save always write what is on
     * screen.
     */
    fun syncActiveBufferFromEditor() {
        val document = workspace.activeDocument ?: return
        val live = runCatching { editorRef?.text?.toString() }.getOrNull() ?: return
        if (document.content != live) workspace.updateContent(document.file, live)
    }

    /**
     * Saves only the file that is about to be compiled, leaving every other editor
     * buffer untouched.
     *
     * Compiling a single script must not flush unrelated modified tabs (the old
     * save-everything pass wrote every dirty file of every open workspace). The
     * active document is synced from the live buffer and saved when it is dirty; a
     * standalone buffer goes through the host's single-file save.
     */
    suspend fun saveOnlyCompiledFile(target: String): Boolean {
        syncActiveBufferFromEditor()
        val normalized = File(target).absolutePath
        val active = workspace.activeDocument
        if (active != null) {
            if (active.file.absolutePath != normalized) return true
            return if (active.isDirty) workspace.saveDocument(active) else true
        }
        // Standalone buffer: only save when the compiled path is the open file itself.
        if (viewModel.filePath.isNotBlank() && File(viewModel.filePath).absolutePath != normalized) {
            return true
        }
        return if (viewModel.hasUnsavedChanges) {
            viewModel.saveFileSync(editorRef?.text?.toString() ?: "")
        } else {
            true
        }
    }

    /** Saves the file shown in the editor, in whichever mode is active. */
    val saveActiveFile: () -> Unit = saveActive@{
        syncActiveBufferFromEditor()
        val document = workspace.activeDocument
        // When the file at the document's path no longer exists (renamed or removed
        // outside the editor), Save is forced into Save As instead of silently
        // recreating the old path.
        val documentFileMissing = document != null && !document.file.isFile
        val standaloneFileMissing = document == null && !viewModel.isTemporaryFile &&
            viewModel.filePath.isNotBlank() && !File(viewModel.filePath).isFile
        if (documentFileMissing || standaloneFileMissing) {
            Toast.makeText(
                context,
                "The file no longer exists at its path; choose where to save it",
                Toast.LENGTH_LONG
            ).show()
            pendingSaveAsForMissingFile = true
            return@saveActive
        }
        if (document != null) {
            scope.launch {
                val saved = workspace.saveDocument(document)
                workspace.refreshTree()
                // The reopen list follows the save, so an editor left right after a
                // save reopens exactly what was stored.
                workspace.persistOpenTabs()
                if (saved) {
                    // Name the absolute path actually written: when a document lived
                    // in an old cache copy the user could not tell where the bytes went.
                    val written = workspace.lastSavedPath ?: document.file.absolutePath
                    Toast.makeText(context, "Saved: $written", Toast.LENGTH_LONG).show()
                }
                // The hint comments in the saved file stay: they are part of the file now
                // (the bracket-scan hint must survive a save). Only the explainer record
                // is reset here, so the next compile writes a fresh JSON and does not
                // print stale hints over the ones already saved.
                val path = workspace.lastSavedPath ?: document.file.absolutePath
                runCatching { DiagnosticsStore.clear(context, path) }
                    .onFailure { android.util.Log.e("Xed", "Failed to clear diagnostics", it) }
            }
        } else if (viewModel.isTemporaryFile) {
            Toast.makeText(
                context,
                "The internal temporary file cannot be saved. Use Save As to create a Pawn file.",
                Toast.LENGTH_SHORT
            ).show()
        } else {
            val content = editorRef?.text?.toString() ?: ""
            viewModel.saveFile(content)
            // Same reset for the single-file mode.
            scope.launch {
                val path = viewModel.filePath.takeIf { it.isNotBlank() } ?: return@launch
                runCatching { DiagnosticsStore.clear(context, path) }
                    .onFailure { android.util.Log.e("Xed", "Failed to clear diagnostics", it) }
            }
        }
    }

    val openWorkspaceFile: (File) -> Unit = { file ->
        workspace.openFile(file)
        // Opening a file is an explicit switch of the canvas: it must never be swallowed
        // by the "what changed?" guards the reload watcher uses, so the question of
        // which buffer the widget shows is asked again right away.
        viewModel.invalidateWorkspaceObservation()
        isExplorerVisible = true
    }

    /** Searches the whole workspace; hits are listed in the explorer panel. */
    val runWorkspaceSearch: () -> Unit = {
        isExplorerVisible = true
        workspace.search(toolFind)
    }

    /** Replaces inside the file currently open. */
    val runReplacePerFile: (Boolean) -> Unit = { allOccurrences ->
        if (toolFind.isNotEmpty()) {
            val editor = editorRef
            val document = workspace.activeDocument
            if (document == null) {
                editor?.searcher?.apply {
                    EditorSearch.start(this, toolFind)
                    if (allOccurrences) EditorSearch.replaceAll(this, toolFind, toolReplace)
                    else EditorSearch.replaceThis(this, toolFind, toolReplace)
                    EditorSearch.stop(this)
                }
            } else {
                isToolBusy = true
                scope.launch {
                    workspace.replaceInFile(document.file, toolFind, toolReplace, allOccurrences)
                    editorReloadToken++
                    isToolBusy = false
                }
            }
        }
    }

    /** Replaces inside every file of the workspace and reloads the open buffer. */
    val runReplaceAllFiles: () -> Unit = {
        if (toolFind.isNotEmpty()) {
            isToolBusy = true
            scope.launch {
                workspace.replaceInAllFiles(toolFind, toolReplace)
                workspace.refreshTree()
                editorReloadToken++
                isToolBusy = false
            }
        }
    }

    val saveAsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri: Uri? ->
        val targetUri = uri ?: return@rememberLauncherForActivityResult
        syncActiveBufferFromEditor()
        val document = workspace.activeDocument
        val content = if (document != null && document.isLoaded) {
            // The workspace document is the source of truth for the open buffer; reading
            // the widget can race a recomposition right after the picker returns.
            document.content
        } else {
            val widgetText = editorRef?.text?.toString()
            if (widgetText != null) widgetText
            else if (!viewModel.isLoading) viewModel.fileContent ?: ""
            else null
        }
        if (content == null) {
            Toast.makeText(context, "Save As failed: editor is not ready", Toast.LENGTH_SHORT).show()
            return@rememberLauncherForActivityResult
        }

        try {
            context.contentResolver.takePersistableUriPermission(
                targetUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        } catch (e: Exception) {
            // Not every provider grants persistable access; the write below is still
            // attempted with the transient grant the picker returned. Failing here used to
            // abort the whole Save As, which is what made it look like nothing happened.
        }

        val displayName = try {
            context.contentResolver.query(
                targetUri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    cursor.getString(cursor.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME))
                } else null
            } ?: targetUri.lastPathSegment?.substringAfterLast('/') ?: viewModel.fileName
        } catch (e: Exception) {
            Toast.makeText(
                context,
                "Save As failed: ${e.localizedMessage ?: "Unable to read the selected filename"}",
                Toast.LENGTH_SHORT
            ).show()
            return@rememberLauncherForActivityResult
        }
        viewModel.saveAs(targetUri, content, displayName) { saved ->
            if (saved) {
                Toast.makeText(context, "Saved as: $displayName", Toast.LENGTH_SHORT).show()
                // Reopen the saved file under its new path so a plain Save keeps working
                // there (the old path was renamed/removed outside the editor).
                val newPath = viewModel.filePath
                if (newPath.isNotBlank() && workspace.isWorkspaceOpen) {
                    val newFile = File(newPath)
                    val missingActive = workspace.activeDocument?.file
                    if (missingActive != null && !missingActive.isFile) {
                        workspace.closeDocument(missingActive)
                    }
                    workspace.openFile(newFile, displayName = displayName)
                    viewModel.invalidateWorkspaceObservation()
                    isExplorerVisible = true
                }
            }
            pendingSaveAsForMissingFile = false
        }
    }

    // A Save on a document whose file is gone is redirected to the system Save As picker.
    LaunchedEffect(pendingSaveAsForMissingFile) {
        if (!pendingSaveAsForMissingFile) return@LaunchedEffect
        val suggested = (workspace.activeDocument?.name
            ?: viewModel.visibleFileName.takeIf { it.isNotBlank() }
            ?: "untitled.pwn")
            .substringAfterLast('/')
            .ifBlank { "untitled.pwn" }
        saveAsLauncher.launch(suggested)
    }

    val hashFilePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uri = result.data?.data ?: return@rememberLauncherForActivityResult
        hashFileUri = uri
        hashFileName = context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        } ?: uri.lastPathSegment
        hashResult = null
        hashError = null
    }

    // The open file changed on disk behind the editor's back (edited by another app).
    // The two texts must not be mixed: ask to Save As or Reopen before typing continues.
    externalChangePath?.let { conflictPath ->
        val conflictName = File(conflictPath).name
        AlertDialog(
            onDismissRequest = { /* must choose */ },
            title = {
                Column {
                    Text("File changed outside the editor")
                    com.rvdjv.pawnmc.user_interface.common.SectionRule()
                }
            },
            text = {
                Text(
                    "'$conflictName' was modified by another app while open here. " +
                        "Choose Save As to keep your text under a new name, or Reopen to load the disk version."
                )
            },
            confirmButton = {
                TextButton(onClick = buttonInfoAction("xed.external.reopen", "Reopen from disk") {
                    val targetFile = File(conflictPath)
                    runCatching {
                        val document = workspace.activeDocument
                        if (document != null && document.file.absolutePath == conflictPath) {
                            document.updateContent(targetFile.readText())
                            document.markSaved()
                        } else if (viewModel.filePath == conflictPath) {
                            viewModel.loadFile()
                        }
                        loadedBuffer.storeDiskBaseline(targetFile)
                        loadedBuffer.content = targetFile.readText()
                    }
                    externalChangePath = null
                    editorReloadToken++
                    Toast.makeText(context, "Reloaded: $conflictName", Toast.LENGTH_SHORT).show()
                }) { Text("Reopen") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = buttonInfoAction("xed.external.save_as", "Save As") {
                        externalChangePath = null
                        pendingSaveAsForMissingFile = true
                    }) { Text("Save As") }
                    TextButton(onClick = buttonInfoAction("xed.external.keep", "Keep editing") {
                        // Keep the editor text as-is; refresh the baseline so the
                        // question is not asked again for this change.
                        loadedBuffer.storeDiskBaseline(File(conflictPath))
                        externalChangePath = null
                    }) { Text("Keep") }
                }
            }
        )
    }

    if (showSaveChoiceDialog) {
        AlertDialog(
            onDismissRequest = { showSaveChoiceDialog = false },
            title = {
                Column {
                    Text(localizer.get("editor.dialog.save.title", appLanguage, "Save"))
                    com.rvdjv.pawnmc.user_interface.common.SectionRule()
                }
            },
            text = {
                Text(
                    localizer.get(
                        "editor.dialog.save.message",
                        appLanguage,
                        "Save every modified workspace file, or save this file under a new name?"
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = buttonInfoAction(
                    "xed.save_all",
                    localizer.get("editor.dialog.save_all", appLanguage, "Save All")
                ) {
                    showSaveChoiceDialog = false
                    syncActiveBufferFromEditor()
                    scope.launch {
                        var allSaved = true
                        workspace.openWorkspaces.forEach { openWorkspace ->
                            val dirtyCount = openWorkspace.documents.count { it.isDirty }
                            if (workspace.saveAll(openWorkspace) != dirtyCount) allSaved = false
                        }
                        // Show the save result right away as a toast; the pending
                        // workspace status message would otherwise surface late (the
                        // "Notice: Saved N file(s)" appearing only on a second visit).
                        consumeWorkspaceStatusNow()
                        workspace.refreshTree()
                        if (!allSaved) {
                            Toast.makeText(
                                context,
                                localizer.get("editor.dialog.save_failed", appLanguage, "Some files could not be saved."),
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                }) { Text(localizer.get("editor.dialog.save_all", appLanguage, "Save All")) }
            },
            dismissButton = {
                TextButton(onClick = buttonInfoAction(
                    "xed.save_as",
                    localizer.get("editor.dialog.save_as", appLanguage, "Save As")
                ) {
                    showSaveChoiceDialog = false
                    val suggested = (workspace.activeDocument?.name
                        ?: viewModel.visibleFileName.takeIf { it.isNotBlank() }
                        ?: "untitled.pwn")
                        .substringAfterLast('/')
                        .ifBlank { "untitled.pwn" }
                    saveAsLauncher.launch(suggested)
                }) { Text(localizer.get("editor.dialog.save_as", appLanguage, "Save As")) }
            }
        )
    }

    if (showNewFileDialog) {
        AlertDialog(
            onDismissRequest = { showNewFileDialog = false },
            title = {
                Column {
                    Text(localizer.get("editor.dialog.new_file.title", appLanguage, "New Code File"))
                    com.rvdjv.pawnmc.user_interface.common.SectionRule()
                }
            },
            text = {
                OutlinedTextField(
                    value = newFileName,
                    onValueChange = { newFileName = it },
                    label = {
                        Text(localizer.get("editor.dialog.new_file.name", appLanguage, "File name"))
                    },
                    placeholder = { Text("Server.pwn") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done)
                )
            },
            confirmButton = {
                TextButton(
                    enabled = newFileName.isNotBlank(),
                    onClick = buttonInfoAction(
                        "workspace.create_file",
                        localizer.get("editor.dialog.new_file.action", appLanguage, "Create Pawn file")
                    ) {
                        scope.launch {
                            if (workspace.createNewPawnFile(newFileName, newFileParent) != null) {
                                showNewFileDialog = false
                            }
                        }
                    }
                ) {
                    Text(localizer.get("editor.dialog.create", appLanguage, "Create"))
                }
            },
            dismissButton = {
                TextButton(onClick = buttonInfoAction(
                    "workspace.create_file.cancel",
                    localizer.get("editor.dialog.new_file.cancel_action", appLanguage, "Cancel")
                ) { showNewFileDialog = false }) {
                    Text(localizer.get("editor.dialog.new_file.cancel_action", appLanguage, "Cancel"))
                }
            }
        )
    }

    if (showNewFolderDialog) {
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            title = {
                Column {
                    Text(localizer.get("editor.dialog.new_folder.title", appLanguage, "New Folder"))
                    com.rvdjv.pawnmc.user_interface.common.SectionRule()
                }
            },
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    label = {
                        Text(localizer.get("editor.dialog.new_folder.name", appLanguage, "Folder name"))
                    },
                    placeholder = { Text("gamemodes") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done)
                )
            },
            confirmButton = {
                TextButton(
                    enabled = newFolderName.isNotBlank(),
                    onClick = buttonInfoAction(
                        "workspace.create_folder",
                        localizer.get("editor.dialog.new_folder.action", appLanguage, "Create folder")
                    ) {
                        scope.launch {
                            if (workspace.createNewFolder(newFolderName, newFileParent) != null) {
                                showNewFolderDialog = false
                            }
                        }
                    }
                ) {
                    Text(localizer.get("editor.dialog.create", appLanguage, "Create"))
                }
            },
            dismissButton = {
                TextButton(onClick = buttonInfoAction(
                    "workspace.create_folder.cancel",
                    localizer.get("editor.dialog.new_folder.cancel_action", appLanguage, "Cancel")
                ) { showNewFolderDialog = false }) {
                    Text(localizer.get("editor.dialog.new_folder.cancel_action", appLanguage, "Cancel"))
                }
            }
        )
    }

    BackHandler {
        // A running compile must not be abandoned mid-flight: back is blocked
        // until the job finishes, matching the disabled back button in the bar.
        if (isCompiling) return@BackHandler
        if (hasUnsavedChanges) {
            showExitDialog = true
        } else {
            // Remember what was open before leaving, so the next entry into the
            // editor reopens the same tabs instead of an empty session.
            workspace.persistOpenTabs()
            onNavigateBack()
        }
    }

    LaunchedEffect(viewModel.statusMessage) {
        viewModel.statusMessage?.let { msg ->
            showEditorStatusMessage(msg)
            viewModel.clearStatusMessage()
        }
    }

    noticeMessage?.let { message ->
        AlertDialog(
            onDismissRequest = { noticeMessage = null },
            title = {
                Column {
                    Text(localizer.get("editor.dialog.notice.title", appLanguage, "Notice"))
                    com.rvdjv.pawnmc.user_interface.common.SectionRule()
                }
            },
            text = { Text(message) },
            confirmButton = {
                TextButton(onClick = buttonInfoAction(
                    "xed.notice.dismiss",
                    localizer.get("editor.dialog.notice.dismiss_action", appLanguage, "Dismiss notice")
                ) { noticeMessage = null }) {
                    Text(localizer.get("editor.dialog.notice.dismiss", appLanguage, "Dismiss"))
                }
            }
        )
    }

    if (showExitDialog) {
        AlertDialog(
            onDismissRequest = { showExitDialog = false },
            title = {
                Column {
                    Text("Unsaved Changes")
                    com.rvdjv.pawnmc.user_interface.common.SectionRule()
                }
            },
            text = {
                Text(
                    if (workspace.isWorkspaceOpen) {
                        "Some files of this workspace have unsaved modifications. Do you want to save them before closing?"
                    } else {
                        "File '${viewModel.fileName}' has unsaved modifications. Do you want to save before closing?"
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = buttonInfoAction("xed.save_before_exit", if (workspace.isWorkspaceOpen) "Save All" else "Save") {
                        if (workspace.isWorkspaceOpen) {
                            syncActiveBufferFromEditor()
                            scope.launch {
                                // Every open workspace, not just the one in front.
                                var allSaved = true
                                workspace.openWorkspaces.forEach { target ->
                                    val dirtyCount = target.documents.count { it.isDirty }
                                    if (workspace.saveAll(target) != dirtyCount) allSaved = false
                                }
                                consumeWorkspaceStatusNow()
                                showExitDialog = false
                                if (allSaved) {
                                    workspace.openWorkspaces.forEach { openWorkspace ->
                                        openWorkspace.documents.forEach { document -> workspace.openFile(document.file, openWorkspace) }
                                    }
                                    // The tab list is written after saving so a reopen
                                    // matches what was just flushed to disk.
                                    workspace.persistOpenTabs()
                                    onNavigateBack()
                                } else {
                                    Toast.makeText(
                                        context,
                                        "Some files could not be saved. Review the unsaved tabs and retry.",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            }
                        } else {
                            val currentText = editorRef?.text?.toString() ?: ""
                            viewModel.saveFile(currentText) { success ->
                                showExitDialog = false
                                if (success) {
                                    viewModel.loadFile()
                                    onNavigateBack()
                                }
                            }
                        }
                    },
                    modifier = Modifier.testTag("dialog_save_button")
                ) {
                    Text(if (workspace.isWorkspaceOpen) "Save All" else "Save")
                }
            },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = buttonInfoAction("xed.discard_changes", "Discard") {
                            showExitDialog = false
                            scope.launch {
                                // Discard rolls every dirty buffer back to what is
                                // already on disk, so the file keeps its original
                                // content; only Save commits the edits.
                                workspace.openWorkspaces.forEach { target ->
                                    target.documents.filter { it.isDirty }.forEach { document ->
                                        runCatching {
                                            document.updateContent(document.file.readText())
                                            document.markSaved()
                                        }
                                    }
                                }
                                if (!viewModel.isTemporaryFile && viewModel.hasUnsavedChanges) {
                                    viewModel.loadFile()
                                }
                                workspace.persistOpenTabs()
                                // A discard here is the exit-dialog discard: the buffer
                                // rolled back to disk, so the explainer record of every
                                // touched file is wiped too - no stale JSON survives
                                // into the next session.
                                val discardedPaths = buildList {
                                    workspace.openWorkspaces.forEach { target ->
                                        target.documents.forEach { document ->
                                            add(document.file.absolutePath)
                                        }
                                    }
                                    viewModel.filePath.takeIf { it.isNotBlank() }?.let { add(it) }
                                }.distinct()
                                discardedPaths.forEach { path ->
                                    DiagnosticsStore.clear(context, path)
                                }
                                onNavigateBack()
                            }
                        },
                        modifier = Modifier.testTag("dialog_discard_button")
                    ) {
                        Text("Discard")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    TextButton(
                        onClick = buttonInfoAction("xed.exit.cancel", "Cancel") { showExitDialog = false },
                        modifier = Modifier.testTag("dialog_cancel_button")
                    ) {
                        Text("Cancel")
                    }
                }
            }
        )
    }

    /**
     * Clears the editor surface when the last workspace closes.
     *
     * The user asked for "no file open" to be total: no leftover title, no leftover
     * path, no editable buffer from a previously opened file. The standalone buffer
     * state is dropped and the canvas shows the empty state instead of reopening a
     * starter file behind the user's back.
     */
    fun clearEditorIfNoWorkspace() {
        if (!workspace.isWorkspaceOpen) {
            viewModel.clearStandaloneBuffer()
            isExplorerVisible = false
        }
    }

    fun requestCloseWorkspace(target: Workspace) {
        syncActiveBufferFromEditor()
        val dirty = workspace.dirtyDocumentsOf(target)
        if (dirty.isNotEmpty()) {
            closeWorkspaceTargets = listOf(target)
            showCloseWorkspaceDialog = true
        } else {
            workspace.closeWorkspace(target)
            isExplorerVisible = workspace.isWorkspaceOpen
            clearEditorIfNoWorkspace()
        }
    }

    fun requestCloseAllWorkspaces() {
        syncActiveBufferFromEditor()
        val dirty = workspace.allDirtyDocuments
        if (dirty.isNotEmpty()) {
            closeWorkspaceTargets = workspace.openWorkspaces.toList()
            showCloseWorkspaceDialog = true
        } else {
            workspace.closeAllWorkspaces()
            isExplorerVisible = false
            clearEditorIfNoWorkspace()
        }
    }

    if (showWorkspaceSelectorDialog) {
        val openWorkspaces = workspace.openWorkspaces.toList()
        AlertDialog(
                onDismissRequest = {
                    showWorkspaceSelectorDialog = false
                    selectedWorkspacePath = null
                },
                title = {
                    Column {
                        Text("Close Workspace")
                        com.rvdjv.pawnmc.user_interface.common.SectionRule()
                    }
                },
                text = {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        openWorkspaces.forEach { target ->
                            val selected = selectedWorkspacePath == target.root.absolutePath
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedWorkspacePath = target.root.absolutePath }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = selected,
                                    onClick = { selectedWorkspacePath = target.root.absolutePath }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(target.name)
                                    Text(
                                        target.root.path,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = selectedWorkspacePath != null,
                        onClick = buttonInfoAction("workspace.close_selected", "Close selected workspace") {
                            val target = openWorkspaces.firstOrNull {
                                it.root.absolutePath == selectedWorkspacePath
                            }
                            showWorkspaceSelectorDialog = false
                            selectedWorkspacePath = null
                            if (target != null) requestCloseWorkspace(target)
                        }
                    ) { Text("Close") }
                },
                dismissButton = {
                    TextButton(onClick = buttonInfoAction("workspace.close_selector.cancel", "Cancel") {
                        showWorkspaceSelectorDialog = false
                        selectedWorkspacePath = null
                    }) { Text("Cancel") }
                }
            )
    }

    if (showCloseWorkspaceDialog) {
        val targets = closeWorkspaceTargets
        val totalDirty = targets.flatMap { it.documents.filter { it.isDirty } }.size
        AlertDialog(
            onDismissRequest = { showCloseWorkspaceDialog = false },
            title = {
                Column {
                    Text("Unsaved Changes in Workspace")
                    com.rvdjv.pawnmc.user_interface.common.SectionRule()
                }
            },
            text = {
                Text(
                    if (targets.size == 1) {
                        "File '${targets.first().name}' has $totalDirty unsaved modification(s). Save before closing?"
                    } else {
                        "$totalDirty unsaved modification(s) across ${targets.size} workspace(s). Save all before closing?"
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = buttonInfoAction("workspace.save_and_close", "Save and close workspace") {
                        syncActiveBufferFromEditor()
                        scope.launch {
                            var allSaved = true
                            targets.forEach { target ->
                                val dirtyCount = target.documents.count { it.isDirty }
                                if (workspace.saveAll(target) != dirtyCount) allSaved = false
                            }
                            consumeWorkspaceStatusNow()
                            showCloseWorkspaceDialog = false
                            closeWorkspaceTargets = emptyList()
                            if (allSaved) {
                                targets.forEach { target ->
                                    workspace.closeWorkspace(target, saveDirty = false)
                                }
                                isExplorerVisible = workspace.isWorkspaceOpen
                                clearEditorIfNoWorkspace()
                            } else {
                                Toast.makeText(
                                    context,
                                    "Some files could not be saved. Review the unsaved tabs and retry.",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    },
                    modifier = Modifier.testTag("dialog_close_save_button")
                ) {
                    Text("Save All")
                }
            },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = buttonInfoAction("workspace.discard_and_close", "Discard and close workspace") {
                            showCloseWorkspaceDialog = false
                            closeWorkspaceTargets = emptyList()
                            scope.launch {
                                // Roll dirty buffers back to disk content before closing.
                                targets.forEach { target ->
                                    target.documents.filter { it.isDirty }.forEach { document ->
                                        runCatching {
                                            document.updateContent(document.file.readText())
                                            document.markSaved()
                                        }
                                    }
                                }
                                targets.forEach { target ->
                                    workspace.closeWorkspace(target, saveDirty = false)
                                }
                                isExplorerVisible = workspace.isWorkspaceOpen
                                clearEditorIfNoWorkspace()
                            }
                        },
                        modifier = Modifier.testTag("dialog_close_discard_button")
                    ) {
                        Text("Discard All")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    TextButton(
                        onClick = buttonInfoAction("workspace.close.cancel", "Cancel") {
                            showCloseWorkspaceDialog = false
                            closeWorkspaceTargets = emptyList()
                        },
                        modifier = Modifier.testTag("dialog_close_cancel_button")
                    ) {
                        Text("Cancel")
                    }
                }
            }
        )
    }

    if (showSaveBeforeWorkspaceDialog) {
        val target = pendingWorkspaceFolder
        val dirtyCount = workspace.allDirtyDocuments.size
        AlertDialog(
            onDismissRequest = {
                showSaveBeforeWorkspaceDialog = false
                pendingWorkspaceFolder = null
            },
            title = {
                Column {
                    Text("Unsaved Changes")
                    com.rvdjv.pawnmc.user_interface.common.SectionRule()
                }
            },
            text = {
                Text(
                    "You have $dirtyCount unsaved file(s). Save them before opening '${target?.name}'?"
                )
            },
            confirmButton = {
                Button(
                    onClick = buttonInfoAction("workspace.save_before_open", "Save before opening workspace") {
                        syncActiveBufferFromEditor()
                        scope.launch {
                            var allSaved = true
                            workspace.openWorkspaces.forEach { ws ->
                                val dc = ws.documents.count { it.isDirty }
                                if (workspace.saveAll(ws) != dc) allSaved = false
                            }
                            consumeWorkspaceStatusNow()
                            showSaveBeforeWorkspaceDialog = false
                            val folder = pendingWorkspaceFolder
                            pendingWorkspaceFolder = null
                            if (allSaved && folder != null) {
                                workspace.openWorkspace(folder)
                                isExplorerVisible = true
                            } else if (!allSaved) {
                                Toast.makeText(
                                    context,
                                    "Some files could not be saved. Review the unsaved tabs and retry.",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    },
                    modifier = Modifier.testTag("dialog_savews_save_button")
                ) {
                    Text("Save All")
                }
            },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = buttonInfoAction("workspace.discard_before_open", "Discard and open workspace") {
                            showSaveBeforeWorkspaceDialog = false
                            val folder = pendingWorkspaceFolder
                            pendingWorkspaceFolder = null
                            scope.launch {
                                // Discard: roll dirty buffers back to disk, then open.
                                workspace.allDirtyDocuments.forEach { document ->
                                    runCatching {
                                        document.updateContent(document.file.readText())
                                        document.markSaved()
                                    }
                                }
                                if (folder != null) {
                                    workspace.openWorkspace(folder)
                                    isExplorerVisible = true
                                }
                            }
                        },
                        modifier = Modifier.testTag("dialog_savews_discard_button")
                    ) {
                        Text("Discard All")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    TextButton(
                        onClick = buttonInfoAction("workspace.open.cancel", "Cancel") {
                            showSaveBeforeWorkspaceDialog = false
                            pendingWorkspaceFolder = null
                        },
                        modifier = Modifier.testTag("dialog_savews_cancel_button")
                    ) {
                        Text("Cancel")
                    }
                }
            }
        )
    }

    if (showJumpDialog) {
        // When the dialog opens, auto-open a damaged file if the current one has no
        // errors. This lets Jump to Line take the user straight to the broken file
        // instead of an unrelated, error-free buffer.
        LaunchedEffect(showJumpDialog) {
            if (!showJumpDialog) return@LaunchedEffect
            val currentPath = if (workspace.isWorkspaceOpen) {
                workspace.activeDocument?.file?.absolutePath
            } else {
                viewModel.filePath.takeIf { it.isNotBlank() }
            }
            val currentDamaged =
                currentPath?.let { DiagnosticsStore.damagedLines(context, it) }.orEmpty()
            if (currentDamaged.isNotEmpty()) return@LaunchedEffect

            // Collect paths of every file already open (any workspace or single file).
            val openPaths = mutableSetOf<String>()
            if (workspace.isWorkspaceOpen) {
                workspace.openWorkspaces.forEach { ws ->
                    ws.documents.forEach { doc -> openPaths.add(doc.file.absolutePath) }
                }
            }
            currentPath?.let { openPaths.add(it) }

            // Pick a damaged file that is not already open; fall back to any damaged file.
            val damaged = DiagnosticsStore.damagedFiles(context)
            val target =
                damaged.firstOrNull { it !in openPaths } ?: damaged.firstOrNull()
            if (target != null && target != currentPath && File(target).isFile) {
                if (workspace.isWorkspaceOpen) {
                    workspace.openFile(File(target))
                } else {
                    viewModel.attachFile(target)
                }
            }
        }

        // Opening the dialog processes `injector_data.json`: the damaged lines of the
        // file now open become the rotating shadow hints of the line input.
        val jumpTargetPath = if (workspace.isWorkspaceOpen) {
            workspace.activeDocument?.file?.absolutePath
        } else {
            viewModel.filePath.takeIf { it.isNotBlank() }
        }
        val damagedLines = remember(jumpTargetPath) {
            jumpTargetPath?.let { DiagnosticsStore.damagedLines(context, it) }.orEmpty()
        }
        // When no damaged line exists the placeholder stays the plain localized
        // "line number" label; otherwise it cycles random damaged lines while
        // the user keeps the field idle.
        var shadowLine by remember(damagedLines) {
            mutableStateOf(damagedLines.randomOrNull())
        }
        LaunchedEffect(damagedLines) {
            while (damagedLines.size > 1) {
                delay(4_000L)
                // Pick a different line than the one showing, so the rotation
                // is always visible to the user.
                val next = damagedLines.filter { it != shadowLine }.randomOrNull()
                if (next != null) shadowLine = next
            }
        }
        var lineInput by remember { mutableStateOf("") }
        var columnInput by remember { mutableStateOf("") }
        var showColumnInput by remember { mutableStateOf(false) }
        val linePlaceholder = when (shadowLine) {
            null -> localizer.get("editor.jump.shadow.line", appLanguage, "line number")
            else -> "$shadowLine ${localizer.get("editor.jump.shadow.damaged", appLanguage, "damaged line")}"
        }
        AlertDialog(
            onDismissRequest = { showJumpDialog = false },
            title = {
                Column {
                    Text(localizer.get("editor.dialog.jump.title", appLanguage, "Jump to Position"))
                    com.rvdjv.pawnmc.user_interface.common.SectionRule()
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = lineInput,
                        onValueChange = { lineInput = it.filter { ch -> ch.isDigit() } },
                        label = {
                            Text(localizer.get("editor.dialog.jump.line", appLanguage, "Line number"))
                        },
                        placeholder = {
                            Text(
                                linePlaceholder,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true
                    )
                    if (damagedLines.isNotEmpty()) {
                        // One-tap fill: tapping a damaged line drops it into the
                        // input so pressing Go jumps straight to it.
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            damagedLines.take(6).forEach { damaged ->
                                AssistChip(
                                    onClick = buttonInfoAction("xed.jump_line.quick.$damaged", "Use line $damaged") {
                                        lineInput = damaged.toString()
                                    },
                                    label = { Text(damaged.toString()) }
                                )
                            }
                        }
                    }
                    TextButton(
                        onClick = buttonInfoAction("xed.jump_line", "Go to line") {
                            if (showColumnInput) columnInput = ""
                            showColumnInput = !showColumnInput
                        }
                    ) {
                        Text(
                            if (showColumnInput) {
                                localizer.get("editor.dialog.jump.hide_column", appLanguage, "Hide Column")
                            } else {
                                localizer.get("editor.dialog.jump.show_column", appLanguage, "Show Column")
                            }
                        )
                    }
                    if (showColumnInput) {
                        OutlinedTextField(
                            value = columnInput,
                            onValueChange = { columnInput = it.filter { ch -> ch.isDigit() } },
                            label = {
                                Text(
                                    localizer.get("editor.dialog.jump.column", appLanguage, "Column (optional)")
                                )
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = buttonInfoAction(
                        "xed.jump_line",
                        localizer.get("editor.dialog.jump.action", appLanguage, "Jump to Line")
                    ) {
                        val targetLine = lineInput.toIntOrNull()
                        if (targetLine != null && targetLine > 0) {
                            editorRef?.let { editor ->
                                val line = (targetLine - 1).coerceIn(0, editor.text.lineCount - 1)
                                val lineLength = editor.text.getLine(line).length
                                val column = resolveJumpColumn(
                                    columnInput.takeIf { showColumnInput },
                                    lineLength
                                )
                                editor.jumpToLine(line)
                                editor.setSelection(line, column)
                            }
                        }
                        showJumpDialog = false
                    }
                ) {
                    Text(localizer.get("editor.dialog.jump.go", appLanguage, "Go"))
                }
            },
            dismissButton = {
                TextButton(onClick = buttonInfoAction(
                    "xed.jump_line.cancel",
                    localizer.get("editor.dialog.jump.cancel_action", appLanguage, "Cancel")
                ) { showJumpDialog = false }) {
                    Text(localizer.get("editor.dialog.jump.cancel_action", appLanguage, "Cancel"))
                }
            }
        )
    }

    if (showAboutDialog) {
        EditorAboutDialog(
            localizer = localizer,
            language = appLanguage,
            onDismiss = { showAboutDialog = false }
        )
    }

    if (showHashDialog) {
        AlertDialog(
            onDismissRequest = { showHashDialog = false },
            title = {
                Column {
                    Text("Hash Generator")
                    com.rvdjv.pawnmc.user_interface.common.SectionRule()
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (!hashTextMode) {
                            FilledTonalButton(onClick = buttonInfoAction("hash.current_file", "Current file") {
                                hashTextMode = false; hashResult = null; hashError = null
                            }) {
                                Text("Current file")
                            }
                        } else {
                            TextButton(onClick = buttonInfoAction("hash.current_file", "Current file") {
                                hashTextMode = false; hashResult = null; hashError = null
                            }) {
                                Text("Current file")
                            }
                        }
                        if (hashTextMode) {
                            FilledTonalButton(onClick = buttonInfoAction("hash.text", "Text") {
                                hashTextMode = true; hashResult = null; hashError = null
                            }) {
                                Text("Text")
                            }
                        } else {
                            TextButton(onClick = buttonInfoAction("hash.text", "Text") {
                                hashTextMode = true; hashResult = null; hashError = null
                            }) {
                                Text("Text")
                            }
                        }
                        Box {
                            TextButton(onClick = buttonInfoAction("hash.select_algorithm", "Select hash algorithm") {
                                showHashAlgorithmMenu = true
                            }) {
                                Text(hashAlgorithm)
                            }
                            DropdownMenu(
                                expanded = showHashAlgorithmMenu,
                                onDismissRequest = { showHashAlgorithmMenu = false }
                            ) {
                                listOf("MD5", "SHA-1", "SHA-256", "SHA-512").forEach { algorithm ->
                                    DropdownMenuItem(
                                        text = { Text(algorithm) },
                                        onClick = buttonInfoAction("hash.algorithm.$algorithm", "Select $algorithm") {
                                            hashAlgorithm = algorithm
                                            hashResult = null
                                            hashError = null
                                            showHashAlgorithmMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                    if (hashTextMode) {
                        OutlinedTextField(
                            value = hashText,
                            onValueChange = { hashText = it; hashResult = null; hashError = null },
                            label = { Text("Text to hash") },
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 2
                        )
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = hashFileName
                                    ?: activeDocument?.file?.name
                                    ?: viewModel.fileName.ifBlank { "No file open" },
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = buttonInfoAction("hash.choose_file", "Choose file") {
                                    hashFilePickerLauncher.launch(buildFilePickerIntent())
                                }
                            ) {
                                Icon(Icons.Filled.FolderOpen, contentDescription = null)
                                Text("Choose file")
                            }
                        }
                    }
                    hashError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    hashResult?.let { result ->
                        Text(
                            text = result,
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.bodySmall
                        )
                        TextButton(onClick = buttonInfoAction("hash.copy", "Copy hash") {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("$hashAlgorithm hash", result))
                        }) {
                            Text("Copy")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !isHashing,
                    onClick = buttonInfoAction("hash.compute", "Compute hash") {
                    val selectedUri = if (hashTextMode) null else hashFileUri
                    val editorBytes = when {
                        hashTextMode -> hashText.toByteArray(Charsets.UTF_8)
                        selectedUri == null -> editorRef?.text?.toString()?.toByteArray(Charsets.UTF_8)
                        else -> null
                    }
                    if (!hashTextMode && selectedUri == null && editorBytes == null) {
                        hashError = "Open a file first"
                    } else {
                        isHashing = true
                        scope.launch {
                            runCatching {
                                val digest = java.security.MessageDigest.getInstance(hashAlgorithm)
                                if (selectedUri != null) {
                                    withContext(Dispatchers.IO) {
                                        val input = context.contentResolver.openInputStream(selectedUri)
                                            ?: fault("Unable to open selected file")
                                        input.use { stream ->
                                            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                                            while (true) {
                                                val count = stream.read(buffer)
                                                if (count < 0) break
                                                digest.update(buffer, 0, count)
                                            }
                                        }
                                        digest.digest()
                                    }
                                } else {
                                    digest.digest(editorBytes ?: fault("Open a file first"))
                                }.joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
                            }.onSuccess {
                                hashResult = it
                                hashError = null
                            }.onFailure {
                                hashError = it.localizedMessage ?: "Unable to generate hash"
                            }
                            isHashing = false
                        }
                    }
                }) {
                    Text(if (isHashing) "Generating..." else "Generate")
                }
            },
            dismissButton = {
                TextButton(onClick = buttonInfoAction("xed.hash.close", "Close") { showHashDialog = false }) {
                    Text("Close")
                }
            }
        )
    }

    Scaffold(
        // The scaffold keeps the page tone so the brighter code area in the middle
        // reads as its own surface, with toolbar/status bars one step above it.
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = displayFileName + if (hasUnsavedChanges) " *" else "",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = displayFilePath,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = buttonInfoAction("navigation.back", "Back") {
                            dismissAutoCompletion()
                            if (isCompiling) {
                                Toast.makeText(
                                    context,
                                    "Compilation in progress, please wait",
                                    Toast.LENGTH_SHORT
                                ).show()
                                return@buttonInfoAction
                            }
                            if (hasUnsavedChanges) {
                                showExitDialog = true
                            } else {
                                workspace.persistOpenTabs()
                                onNavigateBack()
                            }
                        },
                        enabled = !isCompiling,
                        modifier = Modifier.testTag("editor_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = buttonInfoAction("xed.undo", "Undo") {
                            dismissAutoCompletion()
                            editorRef?.undo()
                            canUndo = editorRef?.canUndo() == true
                            canRedo = editorRef?.canRedo() == true
                        },
                        enabled = canUndo,
                        modifier = Modifier.testTag("editor_undo_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Undo,
                            contentDescription = "Undo"
                        )
                    }

                    IconButton(
                        onClick = buttonInfoAction("xed.redo", "Redo") {
                            dismissAutoCompletion()
                            editorRef?.redo()
                            canUndo = editorRef?.canUndo() == true
                            canRedo = editorRef?.canRedo() == true
                        },
                        enabled = canRedo,
                        modifier = Modifier.testTag("editor_redo_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Redo,
                            contentDescription = "Redo"
                        )
                    }

                    // Search, Open Workspace, Save and Save As/Save All live on the
                    // floating rectangle toolbar above the compile button, so the top
                    // bar only keeps history and the overflow menu.
                    Box {
                        IconButton(onClick = buttonInfoAction("xed.options", "Editor options") {
                            dismissAutoCompletion()
                            showMenu = true
                        }) {
                            Icon(Icons.Filled.HourglassEmpty, contentDescription = "Editor options")
                        }
                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Open Workspace Folder...") },
                                leadingIcon = {
                                    Icon(_Icons.Workspace, contentDescription = null, tint = XED_MENU_ICON_TINT)
                                },
                                onClick = buttonInfoAction("workspace.open_folder", "Open Workspace Folder") {
                                    dismissAutoCompletion()
                                    showMenu = false
                                    requestWorkspaceFolder()
                                }
                            )
                            if (workspace.openWorkspaces.isNotEmpty()) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (workspace.openWorkspaces.size >= MAX_OPEN_WORKSPACES) {
                                                "Close Workspace (max $MAX_OPEN_WORKSPACES reached)"
                                            } else {
                                                "Close Workspace"
                                            }
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(Icons.Filled.FolderOpen, contentDescription = null, tint = XED_MENU_ICON_TINT)
                                    },
                                    enabled = workspace.openWorkspaces.isNotEmpty(),
                                    onClick = buttonInfoAction("workspace.close", "Close Workspace") {
                                        dismissAutoCompletion()
                                        showMenu = false
                                        selectedWorkspacePath = workspace.activeWorkspace?.root?.absolutePath
                                            ?: workspace.openWorkspaces.firstOrNull()?.root?.absolutePath
                                        showWorkspaceSelectorDialog = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Close All Workspaces") },
                                    leadingIcon = {
                                        Icon(Icons.Filled.Close, contentDescription = null, tint = XED_MENU_ICON_TINT)
                                    },
                                    enabled = workspace.openWorkspaces.isNotEmpty(),
                                    onClick = buttonInfoAction("workspace.close_all", "Close All Workspaces") {
                                        dismissAutoCompletion()
                                        showMenu = false
                                        requestCloseAllWorkspaces()
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Search in Workspace") },
                                leadingIcon = {
                                    Icon(Icons.Filled.Search, contentDescription = null, tint = XED_MENU_ICON_TINT)
                                },
                                onClick = buttonInfoAction("xed.search_workspace", "Search in Workspace") {
                                    dismissAutoCompletion()
                                    showMenu = false
                                    toolPanelMode = ToolPanelMode.SearchWorkspace
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Replace Words per File") },
                                leadingIcon = {
                                    Icon(Icons.Filled.FindReplace, contentDescription = null, tint = XED_MENU_ICON_TINT)
                                },
                                onClick = buttonInfoAction("xed.replace_file", "Replace Words per File") {
                                    dismissAutoCompletion()
                                    showMenu = false
                                    toolPanelMode = ToolPanelMode.ReplacePerFile
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Replace Words All Files") },
                                leadingIcon = {
                                    Icon(Icons.Filled.FindReplace, contentDescription = null, tint = XED_MENU_ICON_TINT)
                                },
                                onClick = buttonInfoAction("xed.replace_all_files", "Replace Words All Files") {
                                    dismissAutoCompletion()
                                    showMenu = false
                                    toolPanelMode = ToolPanelMode.ReplaceAllFiles
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Hash Generator") },
                                leadingIcon = {
                                    Icon(Icons.Filled.PrecisionManufacturing, contentDescription = null, tint = XED_MENU_ICON_TINT)
                                },
                                onClick = buttonInfoAction("xed.hash", "Hash Generator") {
                                    dismissAutoCompletion()
                                    showMenu = false
                                    hashResult = null
                                    hashError = null
                                    hashFileUri = null
                                    hashFileName = null
                                    showHashDialog = true
                                }
                            )
                            val workspacePanelLabel = if (isExplorerVisible) {
                                localizer.get("editor.menu.workspace.hide", appLanguage, "Hide Workspace Panel")
                            } else {
                                localizer.get("editor.menu.workspace.show", appLanguage, "Show Workspace Panel")
                            }
                            DropdownMenuItem(
                                text = { Text(workspacePanelLabel) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (isExplorerVisible) Icons.Filled.ChevronRight else Icons.Filled.Explore,
                                        contentDescription = null,
                                        tint = XED_MENU_ICON_TINT
                                    )
                                },
                                onClick = buttonInfoAction("xed.workspace", workspacePanelLabel) {
                                    dismissAutoCompletion()
                                    showMenu = false
                                    isExplorerVisible = !isExplorerVisible
                                }
                            )
                            val floatingButtonsLabel = if (floatingButtonsHidden) {
                                localizer.get("editor.menu.floating.show", appLanguage, "Show floating buttons")
                            } else {
                                localizer.get("editor.menu.floating.hide", appLanguage, "Hide floating buttons")
                            }
                            DropdownMenuItem(
                                text = { Text(floatingButtonsLabel) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (floatingButtonsHidden) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                                        contentDescription = null,
                                        tint = XED_MENU_ICON_TINT
                                    )
                                },
                                onClick = buttonInfoAction("xed.toggle_floating_buttons", floatingButtonsLabel) {
                                    dismissAutoCompletion()
                                    showMenu = false
                                    floatingButtonsHidden = !floatingButtonsHidden
                                }
                            )
                            // Syntax highlighter switch: an X icon, state driven by the
                            // `Documents/PawnMC/_noSyntaxH` marker (re-read every time the
                            // editor opens). Toggling updates the marker and re-applies the
                            // language so the change hits the currently open file too.
                            val syntaxHighlightLabel = if (syntaxHighlightDisabled) {
                                localizer.get("editor.menu.syntax.enable", appLanguage, "Enable syntax highlighter")
                            } else {
                                localizer.get("editor.menu.syntax.disable", appLanguage, "Disable syntax highlighter")
                            }
                            DropdownMenuItem(
                                text = { Text(syntaxHighlightLabel) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = null,
                                        tint = XED_MENU_ICON_TINT
                                    )
                                },
                                onClick = buttonInfoAction("xed.toggle_syntax_highlight", syntaxHighlightLabel) {
                                    dismissAutoCompletion()
                                    showMenu = false
                                    syntaxHighlightDisabled = SyntaxHighlightState.toggle(context)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(localizer.get("editor.menu.select_all", appLanguage, "Select All")) },
                                leadingIcon = {
                                    Icon(Icons.Filled.SelectAll, contentDescription = null, tint = XED_MENU_ICON_TINT)
                                },
                                onClick = buttonInfoAction("xed.select_all", "Select All") {
                                    dismissAutoCompletion()
                                    showMenu = false
                                    editorRef?.selectAll()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(localizer.get("editor.menu.jump", appLanguage, "Jump to Line...")) },
                                leadingIcon = {
                                    Icon(
                                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = XED_MENU_ICON_TINT
                                    )
                                },
                                onClick = buttonInfoAction("xed.jump_line", "Jump to Line") {
                                    dismissAutoCompletion()
                                    showMenu = false
                                    showJumpDialog = true
                                }
                            )
                            // Slide the gutter scrollbar (with its two line
                            // numbers) in and out of view, the same way the
                            // floating buttons are hidden.
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (gutterScrollbarVisible) {
                                            localizer.get(
                                                "editor.gutter.hide",
                                                appLanguage,
                                                "Hide scrollbar and line numbers"
                                            )
                                        } else {
                                            localizer.get(
                                                "editor.gutter.show",
                                                appLanguage,
                                                "Show scrollbar and line numbers"
                                            )
                                        }
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.SwapHoriz,
                                        contentDescription = null,
                                        tint = XED_MENU_ICON_TINT
                                    )
                                },
                                onClick = buttonInfoAction("xed.toggle_gutter", if (gutterScrollbarVisible) "Hide scrollbar and line numbers" else "Show scrollbar and line numbers") {
                                    dismissAutoCompletion()
                                    showMenu = false
                                    gutterScrollbarVisible = !gutterScrollbarVisible
                                }
                            )
                            val autoCloseLabel = if (editorAutoCloseEnabled) {
                                localizer.get("editor.menu.autoclose.disable", appLanguage, "Disable auto-close brackets")
                            } else {
                                localizer.get("editor.menu.autoclose.enable", appLanguage, "Enable auto-close brackets")
                            }
                            DropdownMenuItem(
                                text = { Text(autoCloseLabel) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (editorAutoCloseEnabled) Icons.Filled.Code else Icons.Filled.Block,
                                        contentDescription = null,
                                        tint = XED_MENU_ICON_TINT
                                    )
                                },
                                onClick = buttonInfoAction("xed.toggle_auto_close", autoCloseLabel) {
                                    dismissAutoCompletion()
                                    showMenu = false
                                    editorAutoCloseEnabled = !editorAutoCloseEnabled
                                    ContentConfig.getInstance(context).n_editor_auto_close =
                                        if (editorAutoCloseEnabled) {
                                            ContentConfig.EditorAutoClose.PAIR_ALWAYS
                                        } else {
                                            ContentConfig.EditorAutoClose.SMART
                                        }
                                    val toastText = if (editorAutoCloseEnabled) {
                                        localizer.get("editor.toast.autoclose.enabled", appLanguage, "Auto-close brackets enabled")
                                    } else {
                                        localizer.get("editor.toast.autoclose.disabled", appLanguage, "Auto-close brackets disabled")
                                    }
                                    Toast.makeText(context, toastText, Toast.LENGTH_SHORT).show()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(localizer.get("editor.menu.jump_bracket", appLanguage, "Jump to Matching Bracket")) },
                                leadingIcon = {
                                    Icon(Icons.Filled.Code, contentDescription = null, tint = XED_MENU_ICON_TINT)
                                },
                                onClick = buttonInfoAction("xed.jump_bracket", "Jump to Matching Bracket") {
                                    dismissAutoCompletion()
                                    showMenu = false
                                    editorRef?.let { editor ->
                                        val match = findMatchingBracketPosition(editor)
                                        if (match != null) {
                                            editor.jumpToLine(match.first)
                                            editor.setSelection(match.first, match.second)
                                        }
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (isWordWrap) "Disable Word Wrap" else "Enable Word Wrap") },
                                leadingIcon = {
                                    Icon(
                                        Icons.AutoMirrored.Filled.WrapText,
                                        contentDescription = null,
                                        tint = XED_MENU_ICON_TINT
                                    )
                                },
                                onClick = buttonInfoAction("xed.toggle_word_wrap", if (isWordWrap) "Disable Word Wrap" else "Enable Word Wrap") {
                                    dismissAutoCompletion()
                                    showMenu = false
                                    isWordWrap = !isWordWrap
                                    editorRef?.isWordwrap = isWordWrap
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (isReadOnly) "Enable Editing" else "Read-Only Mode"
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (isReadOnly) Icons.Filled.EditNote
                                        else Icons.Filled.Visibility,
                                        contentDescription = null,
                                        tint = XED_MENU_ICON_TINT
                                    )
                                },
                                onClick = buttonInfoAction("xed.toggle_read_only", if (isReadOnly) "Enable Editing" else "Read-Only Mode") {
                                    dismissAutoCompletion()
                                    showMenu = false
                                    isReadOnly = !isReadOnly
                                    editorRef?.editable = !isReadOnly
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (isLineNumbers) "Hide Line Numbers" else "Show Line Numbers") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (isLineNumbers) Icons.Filled.FormatListNumbered else Icons.Filled.VisibilityOff,
                                        contentDescription = null,
                                        tint = XED_MENU_ICON_TINT
                                    )
                                },
                                onClick = buttonInfoAction("xed.toggle_line_numbers", if (isLineNumbers) "Hide Line Numbers" else "Show Line Numbers") {
                                    dismissAutoCompletion()
                                    showMenu = false
                                    isLineNumbers = !isLineNumbers
                                    editorRef?.isLineNumberEnabled = isLineNumbers
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        localizer.get(
                                            if (isQuickSymbolBarVisible) "editor.quickkeys.hide" else "editor.quickkeys.show",
                                            appLanguage,
                                            if (isQuickSymbolBarVisible) "Hide Quick Keys" else "Show Quick Keys"
                                        )
                                    )
                                },
                                leadingIcon = {
                                    Icon(Icons.Filled.Keyboard, contentDescription = null, tint = XED_MENU_ICON_TINT)
                                },
                                onClick = buttonInfoAction("xed.toggle_quick_keys", if (isQuickSymbolBarVisible) "Hide Quick Keys" else "Show Quick Keys") {
                                    isQuickSymbolBarVisible = !isQuickSymbolBarVisible
                                    showMenu = false
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(localizer.get("editor.about.menu", appLanguage, "About PawnMC Editor"))
                                },
                                leadingIcon = {
                                    Icon(Icons.Filled.Info, contentDescription = null, tint = XED_MENU_ICON_TINT)
                                },
                                onClick = buttonInfoAction("xed.about", "About PawnMC Editor") {
                                    showMenu = false
                                    showAboutDialog = true
                                }
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                    navigationIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    actionIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .imePadding()
                .fillMaxSize()
        ) {
            AnimatedVisibility(visible = showSearchBar) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { q ->
                                    searchQuery = q
                                    // Sora throws `pattern not set` on a move with no
                                    // search started, so every search call goes through
                                    // EditorSearch and the active flag tracks whether a
                                    // pattern for this query is really set.
                                    searchActive = EditorSearch.start(editorRef?.searcher, q)
                                },
                                label = { Text("Find in code") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = {
                                    searchActive = EditorSearch.move(
                                        editorRef?.searcher, searchQuery, forward = true,
                                        searchActiveForQuery = searchActive
                                    )
                                })
                            )
                            IconButton(
                                onClick = buttonInfoAction("xed.previous_match", "Previous match") {
                                    searchActive = EditorSearch.move(
                                        editorRef?.searcher, searchQuery, forward = false,
                                        searchActiveForQuery = searchActive
                                    )
                                }
                            ) {
                                Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Previous match")
                            }
                            IconButton(
                                onClick = buttonInfoAction("xed.next_match", "Next match") {
                                    searchActive = EditorSearch.move(
                                        editorRef?.searcher, searchQuery, forward = true,
                                        searchActiveForQuery = searchActive
                                    )
                                }
                            ) {
                                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Next match")
                            }
                            IconButton(onClick = buttonInfoAction("xed.search.close", "Close search") {
                                showSearchBar = false
                                searchActive = false
                                EditorSearch.stop(editorRef?.searcher)
                            }) {
                                Icon(Icons.Filled.Close, contentDescription = "Close search")
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            TextButton(onClick = buttonInfoAction("xed.replace", "Show or hide Replace") {
                                showReplaceRow = !showReplaceRow
                            }) {
                                Text(if (showReplaceRow) "Hide Replace" else "Show Replace")
                            }
                        }

                        if (showReplaceRow) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                OutlinedTextField(
                                    value = replaceQuery,
                                    onValueChange = { replaceQuery = it },
                                    label = { Text("Replace with") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Button(onClick = buttonInfoAction("xed.replace", "Replace this match") {
                                    if (searchQuery.isNotEmpty()) {
                                        if (!searchActive) searchActive = EditorSearch.start(editorRef?.searcher, searchQuery)
                                        EditorSearch.replaceThis(editorRef?.searcher, searchQuery, replaceQuery)
                                    }
                                }) {
                                    Text("Replace")
                                }
                                Spacer(modifier = Modifier.width(4.dp))
                                Button(onClick = buttonInfoAction("xed.replace_all", "Replace all matches") {
                                    if (searchQuery.isNotEmpty()) {
                                        if (!searchActive) searchActive = EditorSearch.start(editorRef?.searcher, searchQuery)
                                        EditorSearch.replaceAll(editorRef?.searcher, searchQuery, replaceQuery)
                                    }
                                }) {
                                    Text("All")
                                }
                            }
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                // Visual Studio Code style tab strip above the code canvas.
                EditorTabStrip(
                    documents = workspace.documents,
                    activePath = workspace.activePath,
                    onSelectTab = { file ->
                        dismissAutoCompletion()
                        // Explicit tab switch: re-ask which buffer the canvas shows even when
                        // the document object and its text did not change.
                        workspace.openFile(file)
                        viewModel.invalidateWorkspaceObservation()
                    },
                    onCloseTab = { file ->
                        dismissAutoCompletion()
                        // Close through the view model so a standalone buffer that is
                        // also the host's current file stops being rendered instead of
                        // reappearing from the standing "current file" announcement.
                        viewModel.closeDocument(file)
                        workspace.persistOpenTabs()
                    },
                    onNewTabClick = {
                        dismissAutoCompletion()
                        isExplorerVisible = !isExplorerVisible
                    },
                    onOpenFileClick = {
                        dismissAutoCompletion()
                        requestWorkspaceFolder()
                    },
                    onOpenPawnFileClick = {
                        dismissAutoCompletion()
                        pawnFilePickerLauncher.launch(buildFilePickerIntent())
                    },
                    onCreateFileClick = {
                        dismissAutoCompletion()
                        openNewFileDialog(workspace.activeWorkspace?.root ?: context.filesDir)
                    }
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    when {
                    // The standalone buffer is its own mode: when the open file is not part
                    // of any workspace (a document from another app, or a single file),
                    // its loading and error states must not be masked by a restored
                    // workspace sitting in the background.
                    standaloneFile && viewModel.isLoading -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                    standaloneFile && viewModel.loadError != null -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = viewModel.loadError ?: "Failed to open file",
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodyLarge
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Button(onClick = buttonInfoAction("xed.retry_open", "Retry opening file") {
                                    viewModel.loadFile()
                                }) {
                                    Text("Retry")
                                }
                            }
                        }
                    }
                    viewModel.isLoading && !workspace.isWorkspaceOpen -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                    viewModel.loadError != null && !workspace.isWorkspaceOpen -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = viewModel.loadError ?: "Failed to open file",
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodyLarge
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Button(onClick = buttonInfoAction("xed.retry_open", "Retry opening file") {
                                    viewModel.loadFile()
                                }) {
                                    Text("Retry")
                                }
                            }
                        }
                    }
                    else -> {
                        // An empty workspace, or no open file at all, must not fall through
                        // to a stale single-file buffer such as TMP/normal.pwn; offer
                        // navigation instead and show "No file open".
                        if (!hasOpenFile) {
                            EmptyWorkspaceView(
                                onBrowseExplorer = { isExplorerVisible = !isExplorerVisible },
                                onOpenFolder = { requestWorkspaceFolder() }
                            )
                        } else {
                        // Explicit type argument: without it Kotlin cannot infer the view type of the
// factory and the update block is reported as untyped.
                        AndroidView<XedCodeEditor>(
                            factory = { ctx: Context ->
                                // The last expression must be the editor itself: an
                                // `apply` block returns Unit, which would break the
                                // factory's return type.
                                val created = XedCodeEditor(ctx)
                                created.apply {
                                    typefaceText = Typeface.MONOSPACE
                                    isLineNumberEnabled = isLineNumbers
                                    isWordwrap = isWordWrap
                                    editable = editorEditable
                                    this.autoCloseMode = when {
                                        !editorAutoCloseEnabled -> ContentConfig.EditorAutoClose.SMART
                                        storedAutoCloseMode != ContentConfig.EditorAutoClose.SMART -> storedAutoCloseMode
                                        else -> ContentConfig.EditorAutoClose.PAIR_ALWAYS
                                    }
                                    this.autoCloseQuotes = editorQuoteCloseEnabled
                                    setTextSize(14f)
                                    // Same crash guard as the update pass: the very
                                    // first scheme install can race the editor's lazy
                                    // internals on a re-created composition.
                                    runCatching { setColorScheme(editorScheme) }
                                    setEditorLanguage(codeLanguage)
                                    setText(if (workspace.isWorkspaceOpen) workspace.activeDocument?.content.orEmpty() else viewModel.fileContent.orEmpty())
                                    // Reserve room for the "-<column>" suffix now
                                    // that the document is loaded; later edits are
                                    // cheap enough to re-measure on the fly.
                                    refreshColumnSuffixWidth()
                                    scheduleCursorLabelSettle()
                                    invalidate()

                                    subscribeEvent(ContentChangeEvent::class.java) { _, _ ->
                                        canUndo = canUndo()
                                        canRedo = canRedo()
                                        // Longest line may have changed, so the
                                        // reserved column-label width is re-measured.
                                        refreshColumnSuffixWidth()
                                        val document = workspace.activeDocument
                                        // Before the edit is applied: did the file on
                                        // disk change behind the editor's back (edited by
                                        // another app)? Then the two texts must not mix -
                                        // ask Save As / Reopen first.
                                        val currentPath = document?.file ?: viewModel.filePath
                                            .takeIf { it.isNotBlank() }?.let(::File)
                                        val pathNow = currentPath?.absolutePath
                                        if (pathNow != null && loadedBuffer.path == pathNow &&
                                            loadedBuffer.content != null &&
                                            text.toString() != loadedBuffer.content &&
                                            externalChangePath == null &&
                                            loadedBuffer.diskChangedExternally(currentPath)
                                        ) {
                                            externalChangePath = pathNow
                                            return@subscribeEvent
                                        }
                                        if (document != null) {
                                            workspace.updateContent(document.file, text.toString())
                                            // The widget already shows this text, so the
                                            // reload watcher must not push it back and
                                            // reset the caret on every keystroke.
                                            loadedBuffer.content = text.toString()
                                        } else {
                                            viewModel.onContentChanged(text.toString())
                                        }
                                    }

                                    subscribeEvent(SelectionChangeEvent::class.java) { _, _ ->
                                        // No +1 here: the status bar applies the
                                        // single one-based conversion itself.
                                        // Publish only after the movement settles;
                                        // the gutter width still reserves room for
                                        // the live caret immediately, so the label
                                        // never clips while the readout waits.
                                        publishCursorReadout(cursor.leftLine, cursor.leftColumn)
                                        scheduleCursorLabelSettle()
                                        refreshColumnSuffixWidth()
                                    }

                                    editorRef = created
                                }
                                created
                            },
                            update = { editor: XedCodeEditor ->
                                editorRef = editor
                                editor.editable = editorEditable
                                // The gutter scrollbar paints from the editor's own offsets,
                                // so it needs no state of its own - only a redraw when the
                                // scrolled range changes. Driving it from the update block
                                // keeps it in step with the buffer swaps above.
                                editor.invalidate()
                                // A `server.cfg` keeps the Pawn grammar out of the way: the
                                // widget must re-analyse with the config language as soon as a
                                // workspace file with another extension is activated.
                                if (appliedLanguage.current !== codeLanguage) {
                                    editor.setEditorLanguage(codeLanguage)
                                    appliedLanguage.current = codeLanguage
                                    // setEditorLanguage resets the symbol-pair
                                    // matcher underneath; re-assert the toggle so
                                    // the auto-close state survives the swap.
                                    editor.autoCloseMode = editor.autoCloseMode
                                    editor.autoCloseQuotes = editorQuoteCloseEnabled
                                }
                                // Re-tint when the app theme (and therefore the surface
                                // ramp) changes while the editor view is still alive.
                                if (appliedScheme.current !== editorScheme) {
                                    // A theme swap lands on the same frame the sora
                                    // internals can still be re-creating their render
                                    // queue (an `addLast` on a not-yet-created list);
                                    // dropping one repaint is invisible, a crash is not.
                                    runCatching { editor.setColorScheme(editorScheme) }
                                    appliedScheme.current = editorScheme
                                }
                                // The toggle decides live: off means never insert a
                                // closer, on means the stored mode (or "Always pair"
                                // when the stored mode is the off-flavoured SMART).
                                editor.autoCloseMode = when {
                                    !editorAutoCloseEnabled -> ContentConfig.EditorAutoClose.SMART
                                    storedAutoCloseMode != ContentConfig.EditorAutoClose.SMART -> storedAutoCloseMode
                                    else -> ContentConfig.EditorAutoClose.PAIR_ALWAYS
                                }
                                editor.autoCloseQuotes = editorQuoteCloseEnabled
                                // Push the buffer of the file the workspace panel
                                // activated, or of the single file opened from the
                                // browser. Only runs when the shown path or content
                                // really changed, so typing is never interrupted.
                                val document = if (standaloneFile) null else workspace.activeDocument
                                val singlePath = if (standaloneFile || !workspace.isWorkspaceOpen) {
                                    viewModel.filePath
                                } else {
                                    ""
                                }
                                val singleContent = if (standaloneFile || !workspace.isWorkspaceOpen) {
                                    viewModel.fileContent ?: ""
                                } else {
                                    ""
                                }
                                val targetPath = document?.file?.absolutePath ?: singlePath
                                val targetContent = document?.content ?: singleContent
                                if (loadedBuffer.needsReload(document, singlePath, singleContent, editorReloadToken)) {
                                    // A document whose disk read is still in flight reports empty
                                    // content, and rendering it would erase the previous file
                                    // (and its caret) for a frame. Switching tabs now waits
                                    // for the buffer instead - unless the document is the one
                                    // already on screen, whose empty text is genuine.
                                    val waitingForRead = document != null &&
                                        !document.isLoaded &&
                                        document.file.absolutePath != loadedBuffer.path &&
                                        targetContent.isEmpty()
                                    if (waitingForRead) {
                                        // Do nothing: the update block reads the document's
                                        // snapshot state, so it runs again the moment the disk
                                        // read lands and this branch is re-evaluated.
                                    } else {
                                        editor.setText(targetContent)
                                        loadedBuffer.store(document, targetPath, targetContent, editorReloadToken)
                                        // Baseline for the outside-change detector: the buffer is
                                        // now exactly what is (or was last) on disk.
                                        runCatching {
                                            loadedBuffer.storeDiskBaseline(
                                                targetPath.takeIf { it.isNotBlank() }?.let(::File)
                                            )
                                        }
                                        // A pending debounce from the previous buffer must not
                                        // paint the old caret onto the freshly loaded document.
                                        cursorReadoutJob?.cancel()
                                        cursorLine = 0
                                        cursorCol = 0
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                        // Scrollbar column, right of the code: the upper label is the
                        // line at the top of the thumb, the lower one the line at its
                        // bottom, so both move while scrolling.
                        // The widget reads its state lazily, so the instance is enough:
                        // it must not depend on `editorRef` state changes, which would
                        // re-create the AndroidView on every recomposition.
                        if (gutterScrollbarVisible) {
                        GutterScrollbar(
                            editor = editorRef,
                            activeColor = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(top = 28.dp)
                        )
                        }
                        }
                    }
                }

                // Floating explorer: like every other floating surface it is a free-floating
                // card that the user drags anywhere inside the editor canvas, not a
                // docked sidebar welded to one edge.
                if (isExplorerVisible) {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val density = LocalDensity.current
                        val panelWidth = explorerWidth.dp
                            .coerceAtMost(maxWidth - (EXPLORER_EDGE_MARGIN * 2))
                        // The card is anchored to the top start, so the drag range is the
                        // leftover room: horizontally minus the panel width, vertically
                        // minus the height the card itself occupies.
                        val maxOffsetX = with(density) {
                            (maxWidth - panelWidth - EXPLORER_EDGE_MARGIN).toPx()
                                .coerceAtLeast(0f).roundToInt()
                        }
                        val maxOffsetY = with(density) {
                            (maxHeight - maxHeight * EXPLORER_HEIGHT_FRACTION - EXPLORER_EDGE_MARGIN)
                                .toPx().coerceAtLeast(0f).roundToInt()
                        }
                        val imeBottom = WindowInsets.ime.getBottom(density)
                        val isKeyboardVisible = imeBottom > 0
                        val clampedExplorerOffset = IntOffset(
                            explorerOffset.x.coerceIn(0, maxOffsetX),
                            explorerOffset.y.coerceIn(0, maxOffsetY)
                        )
                        val controlsRightX = with(density) { (maxWidth - 68.dp).toPx().roundToInt().coerceAtLeast(0) }
                        val controlsLeftX = with(density) { 12.dp.toPx().roundToInt() }
                        val controlY = with(density) { (maxHeight - imeBottom.toDp() - 150.dp).toPx().roundToInt().coerceAtLeast(0) }
                        val panelWidthPx = with(density) { panelWidth.toPx().roundToInt() }
                        val overlapsRightControls = isKeyboardVisible &&
                            clampedExplorerOffset.x + panelWidthPx > controlsRightX &&
                            clampedExplorerOffset.y + with(density) { (maxHeight.roundToPx() * EXPLORER_HEIGHT_FRACTION).roundToInt() } > controlY
                        Surface(
                            shape = if (isPanelExpanded) RectangleShape else RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = if (isPanelExpanded) {
                                null
                            } else {
                                BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant)
                            },
                            shadowElevation = if (isPanelExpanded) 0.dp else 10.dp,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .offset {
                                    if (isPanelExpanded) return@offset IntOffset.Zero
                                    val safeOffset = IntOffset(
                                        clampedExplorerOffset.x.coerceIn(0, maxOffsetX),
                                        clampedExplorerOffset.y.coerceIn(0, maxOffsetY)
                                    )
                                    if (!overlapsRightControls) safeOffset
                                    else {
                                        val shift = with(density) { 64.dp.roundToPx() }
                                        val leftCandidate = (safeOffset.x - shift).coerceIn(0, maxOffsetX)
                                        val rightCandidate = (safeOffset.x + shift).coerceIn(0, maxOffsetX)
                                        val leftCanMove = leftCandidate < safeOffset.x
                                        val rightCanMove = rightCandidate > safeOffset.x
                                        val nextX = when {
                                            leftCanMove -> leftCandidate
                                            rightCanMove -> rightCandidate
                                            else -> safeOffset.x
                                        }
                                        IntOffset(nextX, safeOffset.y)
                                    }
                                }
                                .padding(
                                    start = if (isPanelExpanded) 0.dp else EXPLORER_EDGE_MARGIN,
                                    top = if (isPanelExpanded) 0.dp else EXPLORER_EDGE_MARGIN
                                )
                                .width(panelWidth)
                                .fillMaxHeight(if (isPanelExpanded) 1f else EXPLORER_HEIGHT_FRACTION)
                                .zIndex(2f)
                        ) {
                            WorkspacePanel(
                                session = workspace,
                                outputText = compileOutput,
                                isCompiling = isCompiling,
                                onCancelCompile = onCancelCompile,
                                // Jump to line: opens the editor's "Jump to Position" dialog.
                                onJumpClick = { showJumpDialog = true },
                                hasCompiled = hasCompiled,
                                amxAvailable = canOfferAmxArchive,
                                onArchiveAmxClick = {
                                    if (canOfferAmxArchive) archiveCompiledAmx()
                                },
                                logSourcePath = activeFilePath,
                                onOpenFile = { file ->
                                    dismissAutoCompletion()
                                    openWorkspaceFile(file)
                                },
                                onCloseFile = { file ->
                                    dismissAutoCompletion()
                                    // Same path as the tab strip's close button, so the
                                    // view model also drops a closed standalone buffer.
                                    viewModel.closeDocument(file)
                                },
                                onSelectFile = { file ->
                                    dismissAutoCompletion()
                                    // Same explicit switch as the explorer rows: a tab click
                                    // must reload the canvas even when the document was already
                                    // activated earlier (returning to it after another file).
                                    openWorkspaceFile(file)
                                },
                                onOpenHit = { hit ->
                                    dismissAutoCompletion()
                                    workspace.openFile(hit.file)
                                    viewModel.invalidateWorkspaceObservation()
                                    // The buffer is filled asynchronously, so the jump has
                                    // to wait for the reload to land in the widget.
                                    editorRef?.postDelayed({
                                        EditorJump.jumpToLine(editorRef, hit.line)
                                    }, 250)
                                },
                                // Closing the panel must also clear the focus-mode flag:
                                // if the panel was shut while expanded to the whole canvas,
                                // the floating stack would stay suppressed forever and the
                                // buttons would only come back after the expand toggle was
                                // clicked again on a panel that no longer exists.
                                onClosePanel = {
                                    isPanelExpanded = false
                                    isExplorerVisible = false
                                },
                                onCloseWorkspace = { target ->
                                    dismissAutoCompletion()
                                    requestCloseWorkspace(target)
                                },
                                onOpenFolder = {
                                    dismissAutoCompletion()
                                    requestWorkspaceFolder()
                                },
                                onCreateFileAt = { directory ->
                                    dismissAutoCompletion()
                                    openNewFileDialog(directory)
                                },
                                onCreateFolderAt = { directory ->
                                    dismissAutoCompletion()
                                    openNewFolderDialog(directory)
                                },
                                onBeforeAction = ::dismissAutoCompletion,
                                onExpandedChange = { isPanelExpanded = it },
                                compileFocusToken = compileFocusToken,
                                onHeaderDrag = { delta ->
                                    explorerOffset = IntOffset(
                                        (clampedExplorerOffset.x + delta.x).coerceIn(0, maxOffsetX),
                                        (clampedExplorerOffset.y + delta.y).coerceIn(0, maxOffsetY)
                                    )
                                }
                            )
                        }
                    }
                }
                }
                }

                toolPanelMode?.let { mode ->
                    ToolPanel(
                        mode = mode,
                        find = toolFind,
                        replace = toolReplace,
                        isBusy = isToolBusy,
                        onFindChange = { toolFind = it },
                        onReplaceChange = { toolReplace = it },
                        onRun = {
                            dismissAutoCompletion()
                            when (mode) {
                                ToolPanelMode.SearchWorkspace -> runWorkspaceSearch()
                                ToolPanelMode.ReplacePerFile -> runReplacePerFile(true)
                                ToolPanelMode.ReplaceAllFiles -> runReplaceAllFiles()
                            }
                        },
                        onRunSecondary = if (mode == ToolPanelMode.ReplacePerFile) {
                            {
                                dismissAutoCompletion()
                                runReplacePerFile(false)
                            }
                        } else {
                            null
                        },
                        onClose = {
                            dismissAutoCompletion()
                            toolPanelMode = null
                        },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(12.dp)
                    )
                }

            // Master gate: when hidden, the whole floating stack (Developer Portal,
            // orientation, workspace toggle, rectangle toolbar, compile button)
            // disappears and the canvas is left clean. The same happens when either
            // floating surface expanded itself to the whole canvas: it owns the
            // screen and every other control steps aside until it is collapsed.
            val floatStackSuppressed = floatingButtonsHidden || isPortalExpanded || isPanelExpanded
            if (!floatStackSuppressed) {
            FloatingRoundAction(
                size = PANEL_BUTTON_SIZE,
                icon = Icons.Filled.Extension,
                contentDescription = "Open the Developer Portal",
                helpId = "xed.portal",
                    testTag = "editor_terminal_toggle",
                    tint = FLOAT_TINT_PORTAL,
                    isActive = isPawnTerminalVisible,
                    reservedBelow = TOOLBAR_HEIGHT + FLOAT_GAP + PANEL_BUTTON_SIZE + FLOAT_GAP,
                    bubbleIndex = 0,
                    editor = editorRef,
                    sessionEpoch = sessionEpoch,
                    onClick = { isPawnTerminalVisible = !isPawnTerminalVisible }
                )

                // Portrait / Landscape toggle: a floating round action at the left side of
                // the canvas, so it never stacks on top of the right column of buttons.
                // It flips the activity orientation lock and the icon reflects the mode
                // so the current state is obvious even without reading the label.
                FloatingRoundAction(
                    size = PANEL_BUTTON_SIZE,
                    icon = _Icons.Scarf,
                    contentDescription = if (isLandscapeForced) "Switch to Portrait" else "Switch to Landscape",
                    helpId = "xed.orientation",
                    testTag = "editor_orientation_toggle",
                    tint = FLOAT_TINT_ORIENTATION,
                    isActive = isLandscapeForced,
                    alignRight = false,
                    bubbleIndex = 1,
                    editor = editorRef,
                    sessionEpoch = sessionEpoch,
                    onClick = {
                        val next = !isLandscapeForced
                        isLandscapeForced = next
                        (context as? Activity)?.requestedOrientation = if (next) {
                            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                        } else {
                            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                        }
                    }
                )

                // Keep the workspace toggle above the toolbar so it remains reachable
                // while the explorer panel is open.
                FloatingRoundAction(
                    size = PANEL_BUTTON_SIZE,
                    icon = Icons.Filled.Explore,
                    contentDescription = if (isExplorerVisible) "Hide workspace panel" else "Show workspace panel",
                    helpId = "xed.workspace",
                    testTag = "editor_explorer_toggle",
                    tint = FLOAT_TINT_NEUTRAL,
                    isActive = isExplorerVisible,
                    reservedBelow = TOOLBAR_HEIGHT + FLOAT_GAP,
                    bubbleIndex = 2,
                    editor = editorRef,
                    sessionEpoch = sessionEpoch,
                    onClick = { isExplorerVisible = !isExplorerVisible }
                )

                // Rectangle-style toolbar remains directly above the compile button.
                FloatingRectToolbar(
                    hasUnsavedChanges = hasUnsavedChanges,
                    // The last entry is "Save All" only while a workspace truly has
                    // something to write; with nothing dirty it becomes "Save As", which
                    // is what tapping it now does.
                    workspaceOpen = workspace.isWorkspaceOpen &&
                        workspace.openWorkspaces.any { openWorkspace ->
                            openWorkspace.documents.any { it.isDirty }
                        },
                    saveEnabled = workspace.isWorkspaceOpen || !viewModel.isTemporaryFile,
                    isSearchOpen = showSearchBar,
                    sessionEpoch = sessionEpoch,
                    onBeforeAction = ::dismissAutoCompletion,
                    onSearchClick = {
                        showSearchBar = !showSearchBar
                        if (!showSearchBar) {
                            searchActive = false
                            EditorSearch.stop(editorRef?.searcher)
                        }
                    },
                    onOpenWorkspaceClick = { requestWorkspaceFolder() },
                    onSaveClick = { saveActiveFile() },
                    onSaveAllClick = {
                        // "Save All" and "Save As" share the button. When a workspace
                        // folder is open the tap first asks which one is wanted - via a
                        // two-button dialog with localized labels - instead of silently
                        // guessing from whether anything happens to be dirty. Without an
                        // open workspace there is nothing to save-all, so Save As opens
                        // right away.
                        // Push the live editor text into its document first: a fast
                        // edit-then-save must never write the previous buffer.
                        syncActiveBufferFromEditor()
                        val hasDirty = workspace.openWorkspaces.any { openWorkspace ->
                            openWorkspace.documents.any { it.isDirty }
                        }
                        if (workspace.isWorkspaceOpen) {
                            showSaveChoiceDialog = true
                        } else if (hasDirty) {
                            scope.launch {
                                var allSaved = true
                                workspace.openWorkspaces.forEach { openWorkspace ->
                                    val dirtyCount = openWorkspace.documents.count { it.isDirty }
                                    if (workspace.saveAll(openWorkspace) != dirtyCount) allSaved = false
                                }
                                consumeWorkspaceStatusNow()
                                workspace.refreshTree()
                                if (!allSaved) {
                                    Toast.makeText(
                                        context,
                                        "Some files could not be saved.",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            }
                        } else {
                            // Save As never needs the editor buffer to be dirty: the
                            // current text is what gets written to the chosen destination.
                            val suggested = (workspace.activeDocument?.name
                                ?: viewModel.visibleFileName.takeIf { it.isNotBlank() }
                                ?: "untitled.pwn")
                                .substringAfterLast('/')
                                .ifBlank { "untitled.pwn" }
                            saveAsLauncher.launch(suggested)
                        }
                    }
                )

                /**
                 * Quick-compile hotspot at the bottom of the floating stack.
                 *
                 * It was removed by mistake together with the download action: they
                 * were different buttons and this one is the fastest path to a build.
                 * The toolbar and the menu can compile too, but this is one tap and
                 * always where the thumb already is.
                 */
                FloatingCompileButton(
                    enabled = !isCompiling,
                    onClick = buttonInfoAction("xed.compile", "Compile active file") {
                        dismissAutoCompletion()
                        val target = activeFilePath.orEmpty()
                        if (target.isBlank()) {
                            Toast.makeText(context, "Open a file first", Toast.LENGTH_SHORT).show()
                        } else if (!activeCompilerReady) {
                            Toast.makeText(
                                context,
                                "Compiler library lib${portalConfig.n_compiler_version.libraryName}.so is loading; wait a moment",
                                Toast.LENGTH_SHORT
                            ).show()
                        } else if (editorCompileRequestAccepted()) {
                            /*
                             * Unsaved buffers are written first so the compiler
                             * sees exactly what is on screen.
                             */
                            syncActiveBufferFromEditor()
                            scope.launch {
                                val allSaved = saveOnlyCompiledFile(target)
                                if (allSaved) {
                                    workspace.refreshTree()
                                    onCompileRequest(target)
                                    compileFocusToken++
                                    isExplorerVisible = true
                                } else {
                                    Toast.makeText(
                                        context,
                                        "Compilation cancelled because a file could not be saved.",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            }
                        }
                    },
                    sessionEpoch = sessionEpoch,
                    modifier = Modifier.align(Alignment.TopStart)
                )
            }

                if (isPawnTerminalVisible) {
                    val terminalSource = activeFilePath?.takeIf { it.isNotBlank() }?.let(::File)
                    DeveloperPortal(
                        context = context,
                        language = appLanguage,
                        activeSource = terminalSource,
                        workspaceRoot = workspace.activeWorkspace?.root ?: terminalSource?.parentFile,
                        selectedVersion = pawnConsoleVersion,
                        // `switchCommand` already stores the version and turns Forced
                        // mode on via `Compiler.bindForcedContentVersion`; here the
                        // portal only mirrors the new value for this composition.
                        onVersionChange = { version -> pawnConsoleVersion = version },
                        onClose = { isPawnTerminalVisible = false },
                        onExpandedChange = { isPortalExpanded = it },
                        onCompile = { source, manualOptions, version ->
                            syncActiveBufferFromEditor()
                            var allSaved = true
                            val normalizedSource = source.absolutePath
                            val active = workspace.activeDocument
                            if (active != null) {
                                if (active.file.absolutePath == normalizedSource && active.isDirty) {
                                    allSaved = workspace.saveDocument(active)
                                }
                            } else if (activeDocument == null) {
                                val sameAsOpen = viewModel.filePath.isBlank() ||
                                    runCatching { File(viewModel.filePath).absolutePath }.getOrNull() == normalizedSource
                                if (sameAsOpen && viewModel.hasUnsavedChanges) {
                                    allSaved = viewModel.saveFileSync(editorRef?.text?.toString() ?: "")
                                }
                            }

                            if (!allSaved) {
                                "Compilation cancelled because a file could not be saved."
                            } else {
                                // A Developer Portal `pawncc` compile never shows the Star
                                // minigame, regardless of the `._nostar` marker.
                                onAmxCompilationStarted(true)
                                val (explained, exitCode) = withContext(Dispatchers.IO) {
                                    val result = Compiler.compileManual(
                                        sourceFile = source.absolutePath,
                                        options = manualOptions,
                                        version = version
                                    )
                                    val explainedOutput = Compiler.explainCompilerOutput(
                                        rawText = result.second,
                                        cacheDir = context.cacheDir,
                                        language = appLanguage,
                                        // Without the source the Explainer records the
                                        // diagnostics under the *previous* compile's file:
                                        // error.pwn's hints then landed in normal.pwn's
                                        // record and this console printed no `<<>>` lines.
                                        sourcePath = source.absolutePath
                                    ) + "\nExit code: ${result.first}"
                                    explainedOutput to result.first
                                }
                                onAmxCompilationFinished(source.absolutePath, manualOptions, exitCode)
                                // The archive flow lives in the editor, so it tracks the
                                // freshly written .amx itself instead of asking the host.
                                compiledAmxFile = com.rvdjv.pawnmc.apps_data.data_compiler.AmxToArchive
                                    .outputFileFor(source.absolutePath, manualOptions)
                                    .takeIf(com.rvdjv.pawnmc.apps_data.data_compiler.AmxToArchive::isArchiveableOutput)
                                // The compile above refreshed the diagnostics
                                // JSON; apply the hints right away so the
                                // comments show up while the user is still
                                // looking at the code, not only after leaving
                                // and reopening the editor.
                                refreshExplainHints()
                                explained
                            }
                        }
                    )
                }
            }

            if (isQuickSymbolBarVisible) {
                QuickSymbolBar(
                    onSymbolClick = { symbol ->
                        dismissAutoCompletion()
                        val editor = editorRef
                        if (editor != null && symbol.length == 1) {
                            val cursor = editor.cursor
                            val nextChar = runCatching {
                                editor.text.getLine(cursor.leftLine).getOrNull(cursor.leftColumn)
                            }.getOrNull()
                            if (symbol[0] in setOf(')', '}', ']') && nextChar == symbol[0]) {
                                editor.setSelection(cursor.leftLine, cursor.leftColumn + 1)
                            } else {
                                editor.text.insert(cursor.leftLine, cursor.leftColumn, symbol)
                            }
                        }
                    },
                    onTabClick = { bindTabAction(editorRef) }
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (hasUnsavedChanges) {
                        "Modified"
                    } else {
                        val extension = activeDocument?.file?.extension?.uppercase()
                            ?: viewModel.file.extension.uppercase()
                        workspace.activeWorkspace?.name?.let { "$it - $extension" } ?: "Pawn ($extension)"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (hasUnsavedChanges) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                )
                // Compact caret readout: no padding around the numbers, no spacing
                // between them, so the pill covers as little of the editor as possible.
                Text(
                    text = cursorPositionLabel(cursorLine, cursorCol),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .background(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(6.dp)
                        )
                        .padding(horizontal = 8.dp, vertical = 1.dp)
                )
            }
        }
    }

    if (showBuiltInWorkspaceBrowser) {
        BuiltInFolderBrowser(
            startDirectory = workspace.activeWorkspace?.root,
            onFolderSelected = { folder ->
                showBuiltInWorkspaceBrowser = false
                openWorkspaceFolder(folder)
            },
            onDismiss = { showBuiltInWorkspaceBrowser = false }
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            editorRef?.release()
            editorRef = null
        }
    }
}

private data class EditorAboutItem(
    val key: String,
    val title: String,
    val description: String
)

/** Plain holder for the installed editor language; written during composition. */
private class LanguageHolder {
    var current: io.github.rosemoe.sora.lang.Language? = null
}

@Composable
private fun EditorAboutDialog(
    localizer: AppLocalization,
    language: ContentConfig.AppLanguage,
    onDismiss: () -> Unit
) {
    val items = listOf(
        EditorAboutItem("editor.about.back", "Back", "Return to the file selection and compiler screen."),
        EditorAboutItem("editor.about.undo", "Undo", "Undo the most recent edit."),
        EditorAboutItem("editor.about.redo", "Redo", "Restore the most recently undone edit."),
        EditorAboutItem("editor.about.options", "Editor options", "Open workspace, search and replace tools, view controls, quick keys, and this About page."),
        EditorAboutItem("editor.about.open_workspace", "Open Workspace Folder", "Choose a local folder and browse its files in the workspace panel."),
        EditorAboutItem("editor.about.close_workspace", "Close Workspace", "Close the active workspace while keeping other open workspaces available."),
        EditorAboutItem("editor.about.close_all", "Close All Workspaces", "Close every workspace currently open in the editor."),
        EditorAboutItem("editor.about.search_workspace", "Search in Workspace", "Find text across files in the active workspace."),
        EditorAboutItem("editor.about.replace_file", "Replace Words per File", "Replace matches in the current file, one occurrence or all at once."),
        EditorAboutItem("editor.about.replace_workspace", "Replace Words All Files", "Replace matching text across the workspace files."),
        EditorAboutItem("editor.about.workspace_panel", "Show or Hide Workspace Panel", "Toggle the panel containing open files, folders, and search results."),
        EditorAboutItem("editor.about.select_all", "Select All", "Select all text in the current file."),
        EditorAboutItem("editor.about.jump", "Jump to Line", "Move the cursor directly to a line number."),
        EditorAboutItem("editor.about.wrap", "Word Wrap", "Turn line wrapping on or off."),
        EditorAboutItem("editor.about.read_only", "Read-Only Mode", "Prevent edits until editing is enabled again."),
        EditorAboutItem("editor.about.line_numbers", "Line Numbers", "Show or hide line numbers and the current column."),
        EditorAboutItem("editor.about.quickkeys_toggle", "Quick Keys Toggle", "Show or hide the bottom row with TAB, symbols, and digits."),
        EditorAboutItem("editor.about.about", "About PawnMC Editor", "Open this guide to PawnMC's editor controls."),
        EditorAboutItem("editor.about.search_file", "Search in File", "Find text in the current file and move between matches."),
        EditorAboutItem("editor.about.open_folder", "Open Folder", "Choose a workspace folder from the floating toolbar."),
        EditorAboutItem("editor.about.save", "Save", "Save the active file."),
        EditorAboutItem("editor.about.save_as_all", "Save As or Save All", "Save the current file under a new name, or save all modified workspace files."),
        EditorAboutItem("editor.about.compile", "Compile", "Save open workspace changes and compile the active Pawn file."),
        EditorAboutItem("editor.about.explorer", "Workspace Panel Button", "Show or hide the floating workspace panel."),
        EditorAboutItem("editor.about.tabs", "File Tabs", "Switch between open files or close a file from its tab."),
        EditorAboutItem("editor.about.new_tab", "Add or Open File", "Open the workspace panel or choose another folder."),
        EditorAboutItem("editor.about.tab_key", "TAB", "Insert one indentation level at the cursor."),
        EditorAboutItem("editor.about.symbol_keys", "Symbol and Number Keys", "Insert braces, parentheses, brackets, punctuation, or digits at the cursor.")
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(localizer.get("editor.about.title", language, "About PawnMC Editor"))
                com.rvdjv.pawnmc.user_interface.common.SectionRule()
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    localizer.get(
                        "editor.about.intro",
                        language,
                        "The PawnMC editor gives you syntax highlighting, completion, workspace tools, and direct compilation."
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                items.forEach { item ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            localizer.get("${item.key}.title", language, item.title),
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            localizer.get("${item.key}.desc", language, item.description),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = buttonInfoAction("xed.about.close", "Close", onDismiss)) {
                Text(localizer.get("editor.about.close", language, "Close"))
            }
        }
    )
}

/**
 * Shown when a workspace has no open document at all.
 */
@Composable
private fun EmptyWorkspaceView(
    onBrowseExplorer: () -> Unit,
    onOpenFolder: () -> Unit
) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(24.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Explore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(40.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "No file open",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Browse the workspace panel or open another folder to start editing.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilledTonalButton(onClick = buttonInfoAction("workspace.browse_files", "Browse workspace files", onBrowseExplorer)) {
                    Icon(Icons.Filled.Explore, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Explorer")
                }
                FilledTonalButton(onClick = buttonInfoAction("workspace.open_folder", "Open workspace folder", onOpenFolder)) {
                    Icon(_Icons.FolderRect, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Open Folder")
                }
            }
        }
    }
}

/** Side of the editor the floating compile button rests on. */
private val FLOAT_MARGIN = 16.dp

/**
 * Extensions the Xed editor accepts when a file is opened into it.
 *
 * The compiler only ever accepts `.pawn/.pwn/.p/.inc`; the extra text formats
 * (`.txt`, `.log`, `.cfg`) are editor-only: they can be read and edited, but a
 * compile request against them is rejected by the main view model.
 */
internal val EDITOR_OPENABLE_EXTENSIONS = setOf("pawn", "pwn", "p", "inc", "txt", "log", "cfg", "html", "json")

/** Vertical gap between the stacked floating controls. */
private val FLOAT_GAP = 10.dp

/** Diameter of the floating compile button. */
private val COMPILE_BUTTON_SIZE = 58.dp

/** Diameter of the floating workspace panel button. */
private val PANEL_BUTTON_SIZE = 48.dp

/**
 * Tint for every leading icon in the editor options menu.
 *
 * The icons used to inherit `onSurface` (black on a light theme, white on a dark
 * one), which made the whole menu read as one flat grey column. A single warm
 * orange - the same family as the syntax palette's keywords - gives each row a
 * fixed accent that no longer depends on the app theme.
 */
private val XED_MENU_ICON_TINT = Color(0xFFFF8A00)

/** Icon colours for the floating actions. */
private val FLOAT_TINT_NEUTRAL = Color(0xFF8A8A94)
private val FLOAT_TINT_PORTAL = Color(0xFFE7C66A)
private val FLOAT_TINT_ACTION = Color(0xFF43A047)
private val FLOAT_TINT_ORIENTATION = Color(0xFFE35B52)

/** Width of the rectangle-style floating toolbar. */
private val TOOLBAR_WIDTH = 52.dp

/** Height fraction of the canvas the floating workspace panel occupies. */
private const val EXPLORER_HEIGHT_FRACTION = 0.7f

/** Gap kept between the floating workspace panel and the canvas edges. */
private val EXPLORER_EDGE_MARGIN = 10.dp

/** Height of the rectangle-style floating toolbar (drag handle + four entries). */
private val TOOLBAR_HEIGHT = 232.dp

/**
 * Rest position of a floating control above the compile button.
 */
internal fun restOffsetAbove(
    controlWidth: Dp,
    controlHeight: Dp,
    maxWidthPx: Float,
    maxHeightPx: Float,
    density: Density,
    reservedBelow: Dp = 0.dp,
    alignRight: Boolean = true
): IntOffset = with(density) {
    val compilePx = COMPILE_BUTTON_SIZE.toPx()
    val controlWidthPx = controlWidth.toPx()
    val controlHeightPx = controlHeight.toPx()
    val marginPx = FLOAT_MARGIN.toPx()
    val gapPx = FLOAT_GAP.toPx()
    val reservedBelowPx = reservedBelow.toPx()

    val x = if (alignRight) {
        (maxWidthPx - marginPx - controlWidthPx - (compilePx - controlWidthPx) / 2f)
            .coerceAtLeast(0f)
    } else {
        // Left column: mirrored of the right rest position, so the gap between the
        // control and the left edge equals the gap the right column keeps.
        (marginPx - (compilePx - controlWidthPx) / 2f).coerceAtLeast(0f)
    }
    val compileTop = maxHeightPx - marginPx - compilePx
    val y = (compileTop - gapPx - reservedBelowPx - controlHeightPx).coerceAtLeast(0f)

    IntOffset(x.roundToInt(), y.roundToInt())
}

/**
 * Floating rectangle toolbar of the editor: Search, Open Workspace, Save File and
 * Save As / Save All, stacked top to bottom.
 *
 * The group is dragged anywhere inside the editor area with the same gesture physics
 * and boundary clamping as the compile button, and a plain tap on one of its entries
 * runs that action without starting a drag.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FloatingRectToolbar(
    hasUnsavedChanges: Boolean,
    workspaceOpen: Boolean,
    saveEnabled: Boolean,
    isSearchOpen: Boolean,
    onBeforeAction: () -> Unit,
    onSearchClick: () -> Unit,
    onOpenWorkspaceClick: () -> Unit,
    onSaveClick: () -> Unit,
    onSaveAllClick: () -> Unit,
    sessionEpoch: Int = 0,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val maxWidthPx = with(density) { maxWidth.toPx() }
        val maxHeightPx = with(density) { maxHeight.toPx() }
        val restOffset = restOffsetAbove(TOOLBAR_WIDTH, TOOLBAR_HEIGHT, maxWidthPx, maxHeightPx, density)
        val toolbarWidthPx = with(density) { TOOLBAR_WIDTH.toPx() }
        val toolbarHeightPx = with(density) { TOOLBAR_HEIGHT.toPx() }

        val draggedOffset = remember(sessionEpoch) { mutableStateOf<IntOffset?>(null) }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant),
            shadowElevation = 6.dp,
            modifier = Modifier
                .offset { draggedOffset.value ?: restOffset }
                .width(TOOLBAR_WIDTH)
                .height(TOOLBAR_HEIGHT)
                .pointerInput(maxWidthPx, maxHeightPx, toolbarWidthPx, toolbarHeightPx, restOffset) {
                    detectDragGestures(
                        onDragEnd = { },
                        onDragCancel = { },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            val current = draggedOffset.value ?: restOffset
                            val newX = (current.x + dragAmount.x)
                                .coerceIn(0f, (maxWidthPx - toolbarWidthPx).coerceAtLeast(0f))
                            val newY = (current.y + dragAmount.y)
                                .coerceIn(0f, (maxHeightPx - toolbarHeightPx).coerceAtLeast(0f))
                            draggedOffset.value = IntOffset(newX.roundToInt(), newY.roundToInt())
                        }
                    )
                }
                .testTag("editor_floating_toolbar")
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Drag indicator bar.
                Box(
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .width(20.dp)
                        .height(3.dp)
                        .background(
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(2.dp)
                        )
                )

                ToolBarEntry(
                    icon = Icons.Filled.Search,
                    contentDescription = "Search",
                    testTag = "editor_floating_search",
                    isActive = isSearchOpen,
                    tint = FLOAT_TINT_ACTION,
                    onClick = {
                        onBeforeAction()
                        onSearchClick()
                    }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                ToolBarEntry(
                    icon = _Icons.FolderRect,
                    contentDescription = "Open workspace folder",
                    testTag = "editor_floating_open_workspace",
                    tint = FLOAT_TINT_ACTION,
                    onClick = {
                        onBeforeAction()
                        onOpenWorkspaceClick()
                    }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                ToolBarEntry(
                    // Stopwatch-style save: the running save differs from the
                    // save-as/save-all entry below so the two never read as twins.
                    icon = Icons.Filled.Timer,
                    contentDescription = "Save file",
                    testTag = "editor_floating_save",
                    isActive = hasUnsavedChanges,
                    tint = FLOAT_TINT_ACTION,
                    onClick = {
                        onBeforeAction()
                        onSaveClick()
                    },
                    enabled = saveEnabled
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                ToolBarEntry(
                    icon = Icons.Filled.TimerOff,
                    contentDescription = if (workspaceOpen) "Save All" else "Save As",
                    testTag = "editor_floating_save_all",
                    tint = FLOAT_TINT_ACTION,
                    onClick = {
                        onBeforeAction()
                        onSaveAllClick()
                    }
                )
            }
        }
    }
}

/** One entry of the floating rectangle toolbar. */
@Composable
private fun ToolBarEntry(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    testTag: String,
    onClick: () -> Unit,
    isActive: Boolean = false,
    enabled: Boolean = true,
    /** Icon colour; the toolbar actions share the green action tint. */
    tint: Color = Color.Unspecified
) {
    IconButton(
        onClick = buttonInfoAction(
            when (testTag) {
                "editor_floating_search" -> "xed.search"
                "editor_floating_open_workspace" -> "workspace.open_folder"
                "editor_floating_save" -> "xed.save"
                else -> "xed.save_all"
            },
            contentDescription,
            onClick
        ),
        enabled = enabled,
        modifier = Modifier
            .size(46.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = when {
                !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                tint != Color.Unspecified -> tint
                isActive -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.size(22.dp)
        )
    }
}

/**
 * Floating round action, used by the workspace panel button that sits directly above
 * the compile button and opens or closes the explorer card.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FloatingRoundAction(
    size: Dp,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    helpId: String,
    testTag: String,
    isActive: Boolean = false,
    reservedBelow: Dp = 0.dp,
    alignRight: Boolean = true,
    bubbleIndex: Int = 0,
    /** Icon colour. Each action carries its own so the stack reads by function. */
    tint: Color = Color.Unspecified,
    editor: CodeEditor?,
    sessionEpoch: Int = 0,
    onClick: () -> Unit
) {
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(1f)
    ) {
        val maxWidthPx = with(density) { maxWidth.toPx() }
        val maxHeightPx = with(density) { maxHeight.toPx() }
        val restOffset = restOffsetAbove(
            size,
            size,
            maxWidthPx,
            maxHeightPx,
            density,
            reservedBelow,
            alignRight
        )
        val sizePx = with(density) { size.toPx() }

        val draggedOffset = remember(sessionEpoch) { mutableStateOf<IntOffset?>(null) }

        // First-entrance bubble: each floating button rises into place one after
        // another, scaled like a bubble surfacing, instead of the whole stack
        // popping in at once. One-shot: once it has played, it never plays again.
        var bubbleShown by rememberSaveable { mutableStateOf(false) }
        val bubbleProgress = remember { Animatable(if (bubbleShown) 1f else 0f) }
        LaunchedEffect(Unit) {
            if (!bubbleShown) {
                delay(bubbleIndex * 90L)
                bubbleProgress.animateTo(
                    1f,
                    spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow)
                )
                bubbleShown = true
            }
        }

        Surface(
            onClick = buttonInfoAction(helpId, contentDescription) {
                hideAutoCompletion(editor)
                onClick()
            },
            shape = RoundedCornerShape(14.dp),
            color = if (isActive) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
            shadowElevation = 6.dp,
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .alpha(bubbleProgress.value.coerceIn(0f, 1f))
                .offset {
                    IntOffset(
                        draggedOffset.value?.x ?: restOffset.x,
                        (draggedOffset.value?.y ?: restOffset.y) +
                            ((1f - bubbleProgress.value) * 40.dp.toPx()).roundToInt()
                    )
                }
                .scale(
                    0.6f + 0.4f * bubbleProgress.value.coerceIn(0f, 1f)
                )
                .size(size)
                .pointerInput(maxWidthPx, maxHeightPx, sizePx, restOffset) {
                    detectDragGestures(
                        onDragEnd = { },
                        onDragCancel = { },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            val current = draggedOffset.value ?: restOffset
                            val newX = (current.x + dragAmount.x)
                                .coerceIn(0f, (maxWidthPx - sizePx).coerceAtLeast(0f))
                            val newY = (current.y + dragAmount.y)
                                .coerceIn(0f, (maxHeightPx - sizePx).coerceAtLeast(0f))
                            draggedOffset.value = IntOffset(newX.roundToInt(), newY.roundToInt())
                        }
                    )
                }
                .testTag(testTag)
        ) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = if (tint != Color.Unspecified) {
                        tint
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

/**
 * Floating compile button of the editor.
 *
 * The button is dragged anywhere inside the editor area and stays where the user
 * put it, and a plain tap hands the currently active file to the compiler. The
 * offset is remembered in pixels, so it survives recomposition and theme changes.
 */
@OptIn(ExperimentalMaterial3Api::class)

/** Narrowest width the workspace panel may be dragged to. */
private const val MIN_EXPLORER_WIDTH = 200f

/** Widest width the workspace panel may be dragged to. */
private const val MAX_EXPLORER_WIDTH = 640f

/**
 * Visual Studio Code style tab strip above the code canvas.
 *
 * Each open document is a tab with a file-type icon, an unsaved dot and its own close
 * button; the active tab is drawn on the editor surface with the primary accent line
 * along its top edge. The last entry opens the explorer or a new file, so a tab strip
 * alone is enough to navigate the workspace.
 */
@Composable
private fun EditorTabStrip(
    documents: List<OpenDocument>,
    activePath: String?,
    onSelectTab: (java.io.File) -> Unit,
    onCloseTab: (java.io.File) -> Unit,
    onNewTabClick: () -> Unit,
    onOpenFileClick: () -> Unit,
    onOpenPawnFileClick: () -> Unit,
    onCreateFileClick: () -> Unit
) {
    var showAddMenu by remember { mutableStateOf(false) }
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(TAB_STRIP_HEIGHT)
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically
        ) {
            documents.forEach { document ->
                val isActive = document.file.absolutePath == activePath
                Box(
                    modifier = Modifier
                        .background(
                            color = if (isActive) {
                                MaterialTheme.colorScheme.surfaceContainerLowest
                            } else {
                                MaterialTheme.colorScheme.surfaceContainer
                            }
                        )
                        .clickable(
                            onClick = buttonInfoAction("xed.select_tab.${document.name}", "Open ${document.name}") {
                                onSelectTab(document.file)
                            }
                        )
                        .padding(start = 12.dp, end = 4.dp)
                        .testTag("editor_tab_${document.name}")
                ) {
                    // Signature accent line on top of the active tab.
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .height(2.dp)
                            .background(
                                color = if (isActive) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    Color.Transparent
                                }
                            )
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.height(TAB_STRIP_HEIGHT)
                    ) {
                        Icon(
                            imageVector = if (document.file.extension.equals("inc", ignoreCase = true)) {
                                _Icons.IncludeRect
                            } else {
                                _Icons.FileRect
                            },
                            contentDescription = null,
                            tint = if (document.file.extension.equals("inc", ignoreCase = true)) {
                                MaterialTheme.colorScheme.tertiary
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = document.name,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .widthIn(max = 140.dp)
                                .padding(start = 6.dp)
                        )
                        if (document.isDirty) {
                            /// *U* = unsaved here.
                            Text(
                                text = "*U*",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(start = 4.dp)
                            )
                        }
                        IconButton(
                            onClick = buttonInfoAction("xed.close_tab.${document.name}", "Close ${document.name}") {
                                onCloseTab(document.file)
                            },
                            modifier = Modifier.size(26.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Close ${document.name}",
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }

            IconButton(
                onClick = buttonInfoAction("xed.toggle_workspace_panel", "Toggle workspace panel", onNewTabClick),
                modifier = Modifier
                    .size(TAB_STRIP_HEIGHT)
                    .testTag("editor_tab_explorer_toggle")
            ) {
                Icon(
                    imageVector = Icons.Filled.Explore,
                    contentDescription = "Toggle workspace panel",
                    modifier = Modifier.size(18.dp)
                )
            }
            Box {
                IconButton(
                    onClick = buttonInfoAction("xed.add_file_menu", "Add or open a file") { showAddMenu = true },
                    modifier = Modifier
                        .size(TAB_STRIP_HEIGHT)
                        .testTag("editor_tab_open_file")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = "Add file",
                        modifier = Modifier.size(18.dp)
                    )
                }
                DropdownMenu(
                    expanded = showAddMenu,
                    onDismissRequest = { showAddMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Open workspace folder") },
                        onClick = buttonInfoAction("workspace.open_folder", "Open workspace folder") {
                            showAddMenu = false
                            onOpenFileClick()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Open a file") },
                        onClick = buttonInfoAction("workspace.open_file", "Open a file") {
                            showAddMenu = false
                            onOpenPawnFileClick()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("New Pawn file") },
                        onClick = buttonInfoAction("workspace.create_file", "New Pawn file") {
                            showAddMenu = false
                            onCreateFileClick()
                        }
                    )
                }
            }
        }
    }
}

/** Compact height of the tab strip, matching the Visual Studio Code density. */
private val TAB_STRIP_HEIGHT = 38.dp

/** Remembers which buffer the native editor widget is currently showing. */
private class LoadedBufferHolder {
    var document: OpenDocument? = null
    var path: String? = null
    var content: String? = null
    var token: Int = 0
    /** Cheap disk fingerprint (length:lastModified) when the buffer was loaded/saved. */
    var diskQuick: String? = null
    /** SHA-256 of the file bytes when the buffer was loaded/saved. */
    var diskHash: String? = null

    /** Records the disk baseline for the buffer just loaded. */
    fun storeDiskBaseline(file: File?) {
        diskQuick = EditorDiskFingerprint.quick(file)
        diskHash = EditorDiskFingerprint.hash(file)
    }

    /**
     * True when the file on disk differs from the baseline recorded at load/save time:
     * the document was changed outside the editor while it was open.
     */
    fun diskChangedExternally(file: File?): Boolean {
        val currentQuick = EditorDiskFingerprint.quick(file) ?: return false
        if (currentQuick != diskQuick) return true
        val baseline = diskHash ?: return false
        val current = EditorDiskFingerprint.hash(file) ?: return false
        return current != baseline
    }

    /**
     * Whether the widget has to receive a new buffer.
     *
     * Both the file *and* the content are compared. The document object alone is not
     * enough: tapping a file in the workspace explorer swaps the active document, but
     * the buffer only arrives once the disk read finished, so a path-only or
     * identity-only check could latch onto the still-empty previous text and drop the
     * file the user just tapped.
     */
    fun needsReload(document: OpenDocument?, singleFilePath: String, singleFileContent: String, reloadToken: Int): Boolean {
        val targetPath = document?.file?.absolutePath ?: singleFilePath
        val targetContent = document?.content ?: singleFileContent
        return this.document !== document ||
            this.path != targetPath ||
            this.content != targetContent ||
            this.token != reloadToken
    }

    fun store(document: OpenDocument?, targetPath: String, targetContent: String, reloadToken: Int) {
        this.document = document
        this.path = targetPath
        this.content = targetContent
        this.token = reloadToken
    }
}

/**
 * Indents the line the caret currently sits on.
 *
 * The caret is read from the live editor at the moment of the tap instead of
 * from the cached `cursorLine`/`cursorCol` state, so the [TAB] key always acts
 * on the active selection even when the editor has not reported a selection
 * change yet (right after a paste, an undo, or when the editor is restored).
 *
 * The caret is the one the *user* placed, so the indent is inserted at the
 * caret rather than at the end of the line; that keeps [TAB] usable for
 * indenting a partially typed line. Sora advances the caret by itself after
 * `text.insert`, so no follow-up selection call is needed.
 */
private fun insertIndentAtCursor(editor: CodeEditor?) {
    val target = editor ?: return
    val line = target.cursor.leftLine
    val column = target.cursor.leftColumn
    val lineText = target.text.getLine(line).toString()

    // Match the leading whitespace of the current line and add one level on top,
    // so consecutive [TAB] presses walk in cleanly instead of drifting right by
    // a fixed amount every time.
    val leading = lineText.take(column).indexOfFirst { !it.isWhitespace() }
        .let { if (it < 0) column else it }
    val baseIndent = lineText.take(leading)
    target.text.insert(line, column, baseIndent + "    ")
}

/** Idle delay before the debounced caret readout (line-column) is published. */
internal const val CURSOR_READOUT_IDLE_MS = 350L

/**
 * Formats the caret readout of the status bar as `line-column`, both one-based.
 *
 * [line] and [column] are the raw, 0-based values a `GtkTextIter`-style caret
 * reports, so the one-based conversion happens here and nowhere else. Doing the
 * `+1` both where the state is captured and again here is what made the bar show
 * "5-7" for a caret on line 4, column 7.
 */
internal fun cursorPositionLabel(line: Int, column: Int): String =
    "${line + 1}${LINE_COLUMN_SEPARATOR}${column + 1}"

internal fun resolveJumpColumn(input: String?, lineLength: Int): Int =
    input
        ?.toIntOrNull()
        ?.takeIf { it > 0 && it - 1 <= lineLength }
        ?.minus(1)
        ?: 0

/**
 * Bracket characters the "Jump to Matching Bracket" action recognises.
 * Openers jump forward to their closer, closers jump backward to their opener.
 */
private val BRACKET_PAIRS = mapOf(
    '(' to ')',
    '{' to '}',
    '[' to ']'
)

/**
 * Finds the bracket that matches the one at the caret and returns its
 * `line to column` position (both 0-based), or `null` when the caret is not
 * on a bracket or the bracket is unmatched.
 */
internal fun findMatchingBracketPosition(editor: CodeEditor): Pair<Int, Int>? {
    val cursor = editor.cursor
    val line = cursor.leftLine
    val column = cursor.leftColumn
    if (line < 0 || line >= editor.text.lineCount) return null

    val lineText = editor.text.getLine(line).toString()
    if (column >= lineText.length) return null
    val start = lineText[column]

    val opening = BRACKET_PAIRS[start]
    val closing = BRACKET_PAIRS.entries.firstOrNull { it.value == start }?.key
    if (opening == null && closing == null) return null

    if (opening != null) {
        // Forward scan: count nesting depth of the same kind of pair.
        var depth = 0
        for (l in line until editor.text.lineCount) {
            val text = editor.text.getLine(l).toString()
            val from = if (l == line) column else 0
            for (c in from until text.length) {
                when (text[c]) {
                    start -> depth++
                    opening -> {
                        depth--
                        if (depth == 0) return l to c
                    }
                }
            }
        }
        return null
    }

    // Backward scan for a closer.
    var depth = 0
    for (l in line downTo 0) {
        val text = editor.text.getLine(l).toString()
        val from = if (l == line) column else text.length - 1
        for (c in from downTo 0) {
            when (text[c]) {
                start -> depth++
                closing -> {
                    depth--
                    if (depth == 0) return l to c
                }
            }
        }
    }
    return null
}

/** Accepts the visible completion, or indents when no suggestion is open. */
private fun bindTabAction(editor: CodeEditor?) {
    val target = editor ?: return
    val completion = target.getComponent(EditorAutoCompletion::class.java)
    if (completion.isShowing()) {
        if (completion.getCurrentPosition() == -1) completion.moveDown()
        if (completion.select()) return
    }

    completion.hide()
    insertIndentAtCursor(target)
}

private fun hideAutoCompletion(editor: CodeEditor?) {
    editor?.getComponent(EditorAutoCompletion::class.java)?.hide()
}

/** One key in the quick symbol row. */
@Composable
private fun QuickSymbolKey(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            fontFamily = FontFamily.Monospace,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun QuickSymbolBar(
    onSymbolClick: (String) -> Unit,
    onTabClick: () -> Unit
) {
    /*
     * The bar shows the digits by default and keeps the symbol row hidden until it
     * is asked for. A permanent symbol row plus a digits row took two stack lines out
     * of the editor viewport for keys most edits never touch.
     */
    val symbols = listOf(
        "{", "}", "(", ")", "[", "]", ";", ":", ",", "\"", "'", "#", "=", ">", "<", "!", "&", "|"
    )
    val digits = listOf("0", "1", "2", "3", "4", "5", "6", "7", "8", "9")

    var symbolsVisible by rememberSaveable { mutableStateOf(false) }
    val symbolScroll = rememberScrollState()

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(vertical = 4.dp)) {
            if (symbolsVisible) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(symbolScroll)
                        .padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    QuickSymbolKey(
                        label = "TAB",
                        onClick = buttonInfoAction("xed.insert_tab", "Insert tab", onTabClick),
                        modifier = Modifier.testTag("editor_tab_button")
                    )

                    symbols.forEach { sym ->
                        QuickSymbolKey(
                            label = sym,
                            onClick = buttonInfoAction("xed.insert_symbol.$sym", "Insert $sym") {
                                onSymbolClick(sym)
                            },
                            modifier = if (sym == "{") Modifier.testTag("editor_symbol_brace_open") else Modifier
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 8.dp, top = if (symbolsVisible) 6.dp else 0.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                /*
                 * The toggle sits ahead of the digits, at the same weight, so it never
                 * shifts the row when the symbol line appears or disappears.
                 */
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (symbolsVisible) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLowest
                    },
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = buttonInfoAction("xed.toggle_symbol_keys", if (symbolsVisible) "Hide extra keys" else "Show extra keys") {
                            symbolsVisible = !symbolsVisible
                        })
                        .testTag("editor_symbols_toggle")
                ) {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (symbolsVisible) {
                                Icons.Filled.KeyboardArrowDown
                            } else {
                                Icons.Filled.KeyboardArrowUp
                            },
                            contentDescription = if (symbolsVisible) {
                                "Hide the extra keys"
                            } else {
                                "Show the extra keys"
                            },
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .padding(vertical = 6.dp)
                                .size(14.dp)
                        )
                    }
                }

                digits.forEach { d ->
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        modifier = Modifier
                            .weight(1f)
                            .clickable(onClick = buttonInfoAction("xed.insert_digit.$d", "Insert $d") {
                                onSymbolClick(d)
                            })
                    ) {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = d,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FloatingCompileButton(
    enabled: Boolean,
    onClick: () -> Unit,
    sessionEpoch: Int = 0,
    modifier: Modifier = Modifier
) {
    val n_density = LocalDensity.current
    val n_diameter: Dp = COMPILE_BUTTON_SIZE

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val n_maxWidth = with(n_density) { maxWidth.toPx() }
        val n_maxHeight = with(n_density) { maxHeight.toPx() }
        val n_diameterPx = with(n_density) { n_diameter.toPx() }

        // `null` means "not dragged yet", so the button starts in the bottom end
        // corner and follows the panel whenever it has not been moved.
        val n_draggedOffset = remember(sessionEpoch) { mutableStateOf<IntOffset?>(null) }
        val n_restOffset = IntOffset(
            x = (n_maxWidth - n_diameterPx - with(n_density) { 16.dp.toPx() })
                .coerceAtLeast(0f)
                .roundToInt(),
            y = (n_maxHeight - n_diameterPx - with(n_density) { 16.dp.toPx() })
                .coerceAtLeast(0f)
                .roundToInt()
        )
        Surface(
            onClick = buttonInfoAction("xed.compile", "Compile active file", onClick),
            enabled = enabled,
            shape = CircleShape,
            color = if (enabled) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHighest
            },
            contentColor = if (enabled) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            shadowElevation = 6.dp,
            modifier = Modifier
                .offset { n_draggedOffset.value ?: n_restOffset }
                .size(n_diameter)
                .pointerInput(enabled, n_maxWidth, n_maxHeight, n_diameterPx, n_restOffset) {
                    detectDragGestures(
                        onDragEnd = { },
                        onDragCancel = { },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            val n_current = n_draggedOffset.value ?: n_restOffset
                            val n_newX = (n_current.x + dragAmount.x)
                                .coerceIn(0f, (n_maxWidth - n_diameterPx).coerceAtLeast(0f))
                            val n_newY = (n_current.y + dragAmount.y)
                                .coerceIn(0f, (n_maxHeight - n_diameterPx).coerceAtLeast(0f))
                            n_draggedOffset.value = IntOffset(n_newX.roundToInt(), n_newY.roundToInt())
                        }
                    )
                }
                .testTag("editor_compile_fab")
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = _Icons.Hotspot,
                    contentDescription = "Compile active file",
                    // Bright yellow-green: the compile action reads as "go" and
                    // stays readable against the olive primaryContainer background.
                    tint = if (enabled) Color(0xFFFFE066) else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(30.dp)
                )
            }
        }
    }
}
