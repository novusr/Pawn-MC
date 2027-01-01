package com.rvdjv.pawnmc.user_interface.editor.workspace
import com.rvdjv.pawnmc.apps_data.data_logging.fault
import com.rvdjv.pawnmc.apps_data.data_logging.PawnMcFault

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Add

import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.animation.animateColorAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.rvdjv.pawnmc.user_interface.main.explainHighlightedText
import com.rvdjv.pawnmc.user_interface.common.OverlayScrollbar
import com.rvdjv.pawnmc.user_interface.common.lineCountOf
import com.rvdjv.pawnmc.apps_data.data_config.ContentConfig
import com.rvdjv.pawnmc.apps_data.data_logging._log_export
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import com.rvdjv.pawnmc.user_interface._Icons
import com.rvdjv.pawnmc.user_interface.common.Button.buttonInfoAction
import java.io.File
import kotlinx.coroutines.delay
import kotlin.math.roundToInt/** Minimum height of a touch target in the panel, per the accessibility guidance. */
private val PanelRowMinHeight = 44.dp

/**
 * Floating workspace panel: the opened editors, the folder tree of the active
 * workspace and the workspace-wide search hits, laid out like the Visual Studio Code
 * explorer.
 *
 * Every list now lives in **one** [LazyColumn]. The panel used to render the opened
 * editors and the explorer as two independent scrolling columns that competed for the
 * same vertical gesture: the inner list swallowed the drag, so taps on files and
 * folders never reached their `clickable` and the explorer looked frozen.
 *
 * The tree is remembered against [Workspace.tree] and [Workspace.collapsedPaths]
 * rather than being rebuilt inside the item loop. `flattenWorkspaceNodes` is a plain
 * function, so Compose cannot observe the snapshot reads inside it; without the
 * `remember` the flat list was computed once and folder toggles never recomposed it.
 *
 * ## Scrolling
 *
 * The [LazyColumn] has a bounded height inside the [Column], and each item exposes
 * its content type so the list can reuse compatible rows. Compiler output has a
 * bounded, independently touch-scrollable viewport; vertical and horizontal swipes
 * reveal the complete output without preventing the explorer itself from scrolling.
 */
@Composable
fun WorkspacePanel(
    session: WorkspaceSession,
    outputText: String = "",
    isCompiling: Boolean = false,
    onCancelCompile: () -> Unit = {},
    onOpenFile: (File) -> Unit,
    onCloseFile: (File) -> Unit,
    onSelectFile: (File) -> Unit,
    onOpenHit: (WorkspaceSearchHit) -> Unit,
    modifier: Modifier = Modifier,
    onClosePanel: () -> Unit = {},
    onCloseWorkspace: (Workspace) -> Unit = {},
    onOpenFolder: () -> Unit = {},
    onHeaderDrag: (IntOffset) -> Unit = {},
    onCreateFileAt: (File) -> Unit = {},
    onCreateFolderAt: (File) -> Unit = {},
    onBeforeAction: () -> Unit = {},
    /** Shortcut for the editor's "Jump to Line" action. */
    onJumpClick: () -> Unit = {},
    /** True once a compile has finished, used to tint the jump button green. */
    hasCompiled: Boolean = false,
    /** True while a compiled .amx exists, so download can offer both artefacts. */
    amxAvailable: Boolean = false,
    /** Opens the system folder picker so the compiled .amx archive can be saved. */
    onArchiveAmxClick: () -> Unit = {},
    /** Path of the active source file, used in the downloaded log header. */
    logSourcePath: String? = null,
    /** Reported while the panel demands the whole screen to itself. */
    onExpandedChange: (Boolean) -> Unit = {},
    /**
     * Compile-focus mode: set right after the user taps the compile button (not
     * when the panel is opened normally). The output section is scrolled to the
     * very bottom immediately so the freshest log lines are the first thing seen,
     * and the section keeps an unbounded viewport until the user interacts with
     * the explorer again - the log is then never hidden behind the folder list.
     */
    compileFocusToken: Int = 0
) {
    val context = LocalContext.current
    val isIndonesian = remember(context) {
        ContentConfig.getInstance(context).n_app_language == ContentConfig.AppLanguage.ID
    }
    // Full-screen focus mode: like the portal's expand toggle, the panel takes the
    // whole canvas and the host hides its floating controls while it is on.
    var isExpanded by remember { mutableStateOf(false) }
    LaunchedEffect(isExpanded) { onExpandedChange(isExpanded) }

    val workspace = session.activeWorkspace
    val tree = workspace?.tree
    val collapsedPaths = workspace?.collapsedPaths

    // Tracked explicitly so both a fresh scan and a folder toggle invalidate the
    // flattened list together with the rows rendered from it.
    val flatNodes: List<FlatNode> = remember(tree, collapsedPaths, workspace) {
        if (workspace == null) emptyList() else flattenWorkspaceNodes(workspace)
    }
    var visibleNodeCount by remember(flatNodes) {
        mutableIntStateOf(minOf(flatNodes.size, INITIAL_VISIBLE_NODES))
    }
    LaunchedEffect(flatNodes) {
        visibleNodeCount = minOf(flatNodes.size, INITIAL_VISIBLE_NODES)
        while (visibleNodeCount < flatNodes.size) {
            delay(NODE_REVEAL_INTERVAL_MS)
            visibleNodeCount = (visibleNodeCount + NODE_REVEAL_BATCH_SIZE).coerceAtMost(flatNodes.size)
        }
    }
    val visibleNodes = flatNodes.take(visibleNodeCount)

    // Separate scroll states keep the explorer and compiler output independently
    // touch-scrollable, including logs wider than the floating panel.
    val explorerListState = rememberLazyListState()
    val outputScrollState = rememberScrollState()
    val outputHorizontalScrollState = rememberScrollState()

    // Compile focus: whenever the token ticks (a compile was requested), the whole
    // list scrolls to the compiler-output item - the last section of the panel -
    // instead of leaving the log hidden under the folder/file manager rows. Opening
    // the panel normally never ticks the token, so browsing is not yanked downwards.
    LaunchedEffect(compileFocusToken, outputText) {
        if (compileFocusToken <= 0) return@LaunchedEffect
        // The output item is one of the trailing items; scrolling to the very end
        // of the list is the simplest reliable way to land on it.
        explorerListState.animateScrollToItem(explorerListState.layoutInfo.totalItemsCount - 1)
    }

    // `documents` is a SnapshotStateList, so `toList()` would hand the list a fresh
    // instance on every recomposition and make it re-diff the rows. Keyed on the size,
    // the snapshot conversion happens only when a tab really opened or closed.
    // The size is part of the key on purpose: keyed on the workspace alone the snapshot
    // was captured once and "Opened Editors" stayed empty for every file opened later.
    // The `toList()` call is also what subscribes this composable to the list's changes.
    val openDocuments: List<OpenDocument> = remember(workspace, workspace?.documents?.size) {
        workspace?.documents?.toList().orEmpty()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = if (isExpanded) RectangleShape else RoundedCornerShape(18.dp),
            )
    ) {
        if (session.openWorkspaces.isNotEmpty()) {
            WorkspaceSwitcherRow(
                session = session,
                onCreateFileAt = onCreateFileAt,
                onCreateFolderAt = onCreateFolderAt,
                onBeforeAction = onBeforeAction,
                onCloseWorkspace = onCloseWorkspace
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        }

        SectionHeader(
            title = (workspace?.name ?: "Share a folder").uppercase(),
            subtitle = workspace?.root?.path ?: "Tap here to open a folder into this panel",
            onClose = {
                onBeforeAction()
                onClosePanel()
            },
            // The folder picker lives in the panel itself, so a workspace folder can
            // be chosen from right where it is browsed. The folder is remembered
            // permanently, unlike the single temporary file the main screen picks.
            onOpenFolder = {
                onBeforeAction()
                onOpenFolder()
            },
            onDrag = onHeaderDrag,
            // The expand toggle sits left of the folder button, the same
            // focus-mode switch the Developer Portal header carries.
            isExpanded = isExpanded,
            onToggleExpand = { isExpanded = !isExpanded }
        )

        // The log is drawn on `surfaceContainerLow`, one step below the app surface, so
        // that canvas decides the gold of a value and of a `(12)` line number.
        val darkCanvas = MaterialTheme.colorScheme.surfaceContainerLow.luminance() < 0.5f

        // Compile result marks for the file list: the offending file turns reddish on
        // an error and green on a warning; a clean compile resets every mark.
        val compileMarks = remember(outputText) {
            com.rvdjv.pawnmc.apps_data.data_compiler.CompileFileMarks.classify(outputText)
        }

        LazyColumn(
            state = explorerListState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            // Captured into a local so the null check above survives the lambda: the
            // smart cast of a nullable local is not available inside a composable lambda.
            val current = workspace
            if (current != null && openDocuments.isNotEmpty()) {
                item(key = "__opened_editors__", contentType = "section-label") { SectionLabel("Opened Editors") }

                items(
                    items = openDocuments,
                    key = { doc: OpenDocument -> "open:${doc.file.absolutePath}" },
                    contentType = { "open-document" }
                ) { document ->
                    OpenEditorRow(
                        name = document.name,
                        path = document.file.parentFile?.name.orEmpty(),
                        isActive = document.file.absolutePath == current.activePath,
                        isDirty = document.isDirty,
                        onSelect = { onSelectFile(document.file) },
                        onClose = { onCloseFile(document.file) }
                    )
                }

                item(key = "__explorer__", contentType = "section-label") { SectionLabel("Explorer") }
            }

            items(
                    items = visibleNodes,
                    key = { entry: FlatNode -> "node:${entry.node.key}" },
                    // Lets the list reuse a row composable for a row of the same kind
                    // while scrolling, instead of rebuilding every row it draws.
                    contentType = { entry: FlatNode ->
                        if (entry.node.isDirectory) "folder" else "file"
                    }
                ) { entry ->
                val node = entry.node
                val current2 = workspace
                when {
                    node.isDirectory -> FolderRow(
                        node = node,
                        depth = entry.depth,
                        collapsed = current2?.isExpanded(node) == false,
                        onToggle = {
                            onBeforeAction()
                            current2?.toggleFolder(node)
                        },
                        onBeforeCreate = onBeforeAction,
                        onCreateFile = { onCreateFileAt(node.file) },
                        onCreateFolder = { onCreateFolderAt(node.file) }
                    )
                    else -> FileRow(
                        node = node,
                        depth = entry.depth,
                        isActive = node.file.absolutePath == current2?.activePath,
                        isDirty = current2?.documentFor(node.file)?.isDirty == true,
                        compileMark = com.rvdjv.pawnmc.apps_data.data_compiler.CompileFileMarks
                            .markFor(compileMarks, node.file.absolutePath),
                        onOpen = { onOpenFile(node.file) }
                    )
                }
            }

            if (visibleNodeCount < flatNodes.size) {
                item(key = "__loading_workspace_nodes__", contentType = "loading") {
                    Text(
                        text = if (isIndonesian) "Memuat isi workspace..." else "Loading workspace entries...",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }
            }
            if (workspace?.isScanTruncated == true) {
                item(key = "__workspace_scan_limit__", contentType = "scan-limit") {
                    Text(
                        text = if (isIndonesian) {
                            "Hanya 4.000 entri pertama ditampilkan."
                        } else {
                            "Only the first 4,000 workspace entries are shown."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }
            }

            val current3 = workspace
            if (outputText.isNotBlank()) {
                item(key = "__compiler_output__", contentType = "compiler-output") {
                    OutputHeaderRow(
                        outputText = outputText,
                        isCompiling = isCompiling,
                        onCancelCompile = onCancelCompile,
                        onBeforeAction = onBeforeAction,
                        onJumpClick = onJumpClick,
                        hasCompiled = hasCompiled,
                        amxAvailable = amxAvailable,
                        onArchiveAmxClick = onArchiveAmxClick,
                        logSourcePath = logSourcePath
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 180.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(outputScrollState)
                                .horizontalScroll(outputHorizontalScrollState)
                                .padding(start = 12.dp, end = 28.dp, top = 8.dp, bottom = 8.dp)
                        ) {
                            Text(
                                text = explainHighlightedText(outputText, darkCanvas = darkCanvas),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                softWrap = false,
                            )
                        }
                        // Where errors, warnings and the explainer lines are printed the
                        // panel gets its own scrollbar, with the first and last visible
                        // log line framed above and below the thumb.
                        OverlayScrollbar(
                            state = outputScrollState,
                            unitCount = lineCountOf(outputText)
                        )
                    }
                }
            }
            if (current3 != null && current3.searchQuery.isNotEmpty()) {
                item(key = "__search_results__", contentType = "section-label") {
                    SectionLabel(
                        if (current3.isSearching) "Searching..." else "Results (${current3.searchResults.size})"
                    )
                }
                items(
                    items = current3.searchResults,
                    key = { hit: WorkspaceSearchHit -> "hit:${hit.file.absolutePath}:${hit.line}" },
                    contentType = { "search-hit" }
                ) { hit ->
                    SearchHitRow(hit = hit, onOpen = { onOpenHit(hit) })
                }
            }
        }
    }
}

/**
 * Header of the Output section inside the workspace panel.
 *
 * Mirrors the copy / download affordance of the main-screen compiler output:
 *
 *  - **Copy** puts the whole output text on the clipboard.
 *  - **Download** opens the system "create document" picker, exactly like the
 *    main interface, so the log can be saved anywhere the user owns.
 *
 * Both buttons are disabled while a compile is still running, so a partially
 * streamed output is never captured by accident.
 */
@Composable
private fun OutputHeaderRow(
    outputText: String,
    isCompiling: Boolean,
    onCancelCompile: () -> Unit,
    onBeforeAction: () -> Unit,
    onJumpClick: () -> Unit,
    hasCompiled: Boolean,
    amxAvailable: Boolean,
    onArchiveAmxClick: () -> Unit,
    logSourcePath: String?
) {
    val context = LocalContext.current
    val appVersion = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull()
    var pendingLogText by remember { mutableStateOf("") }
    // With a compiled .amx on disk the download tap asks which artefact to keep;
    // without one (compile failed) the log save-as picker opens with no dialog.
    var showDownloadChoiceDialog by remember { mutableStateOf(false) }
    val downloadLogLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            val saved = runCatching {
                context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { writer ->
                    writer.write(pendingLogText)
                } ?: fault("Could not open the selected destination")
            }.isSuccess
            Toast.makeText(
                context,
                if (saved) "Log downloaded successfully" else "Failed to download log",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 4.dp, top = 10.dp)
    ) {
        SectionLabelInline("Output")
        Spacer(modifier = Modifier.weight(1f))
        // Compile status dot sits next to the output actions (Copy output), where the
        // status is most relevant while reading the compiler output.
        val panelStatus = when {
            isCompiling -> com.rvdjv.pawnmc.user_interface.main.CompileStatus.COMPILING
            !hasCompiled -> com.rvdjv.pawnmc.user_interface.main.CompileStatus.IDLE
            amxAvailable -> com.rvdjv.pawnmc.user_interface.main.CompileStatus.SUCCESS
            else -> com.rvdjv.pawnmc.user_interface.main.CompileStatus.ERROR
        }
        com.rvdjv.pawnmc.user_interface.main.StatusChip(status = panelStatus)
        WorkspaceActionIconButton(
            onClick = buttonInfoAction("main.cancel_compile", "Cancel compilation") {
                onBeforeAction()
                onCancelCompile()
            },
            icon = Icons.Filled.Close,
            contentDescription = "Cancel compilation",
            tint = if (isCompiling) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.onSurfaceVariant,
            enabled = isCompiling
        )
        // Shortcut to the editor's "Jump to Line" action.
        WorkspaceActionIconButton(
            onClick = buttonInfoAction("xed.jump_line", "Jump to line") {
                onBeforeAction()
                onJumpClick()
            },
            icon = Icons.Filled.ArrowUpward,
            contentDescription = "Jump to line",
            tint = when {
                isCompiling -> (if (hasCompiled) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant).copy(alpha = 0.38f)
                hasCompiled -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
        WorkspaceActionIconButton(
            onClick = buttonInfoAction("main.download_output", "Download output log") {
                onBeforeAction()
                if (outputText.isBlank()) {
                    Toast.makeText(
                        context, "Output is empty", Toast.LENGTH_SHORT
                    ).show()
                    return@buttonInfoAction
                }
                val info = _log_export.HeaderInfo(
                    compilerVersion = ContentConfig.getInstance(context).n_compiler_version.label,
                    appVersion = appVersion,
                    sourcePath = logSourcePath,
                    exitCode = null,
                    durationLabel = null,
                    lineCount = outputText.lines().size
                )
                pendingLogText = _log_export.buildHeader(info) + outputText
                val baseName = logSourcePath?.let { File(it).nameWithoutExtension }
                    ?.takeIf { it.isNotBlank() } ?: "pawnmc-compile-output"
                // A successful compile with a located .amx asks first; otherwise
                // the log save-as picker opens directly.
                if (amxAvailable) {
                    showDownloadChoiceDialog = true
                } else {
                    downloadLogLauncher.launch("$baseName.log")
                }
            },
            icon = Icons.Filled.ArrowDownward,
            contentDescription = "Download output log",
            tint = if (!isCompiling) MaterialTheme.colorScheme.onSurfaceVariant
            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
            enabled = !isCompiling,
        )
        WorkspaceActionIconButton(
            onClick = buttonInfoAction("main.copy_output", "Copy output") {
                onBeforeAction()
                val clipboard =
                    context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("Compilation Result", outputText))
                Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
            },
            icon = _Icons.CopySlash,
            contentDescription = "Copy output",
            tint = if (!isCompiling) MaterialTheme.colorScheme.onSurfaceVariant
            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
            enabled = !isCompiling,
        )
    }

    if (showDownloadChoiceDialog) {
        AlertDialog(
            onDismissRequest = { showDownloadChoiceDialog = false },
            title = {
                Column {
                    Text("Download compile result")
                    com.rvdjv.pawnmc.user_interface.common.SectionRule()
                }
            },
            text = { Text("The compile produced a .amx. Choose what you want to save.") },
            confirmButton = {
                TextButton(onClick = {
                    showDownloadChoiceDialog = false
                    onArchiveAmxClick()
                }) { Text("Compiled .amx") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showDownloadChoiceDialog = false
                    val baseName = logSourcePath?.let { File(it).nameWithoutExtension }
                        ?.takeIf { it.isNotBlank() } ?: "pawnmc-compile-output"
                    downloadLogLauncher.launch("$baseName.log")
                }) { Text("Compile log (.log)") }
            }
        )
    }
}

@Composable
private fun WorkspaceActionIconButton(
    onClick: () -> Unit,
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    enabled: Boolean = true
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isPressed by interactionSource.collectIsPressedAsState()
    val backgroundAlpha = when {
        !enabled -> 0.035f
        isPressed -> 0.13f
        isHovered -> 0.09f
        else -> 0.055f
    }
    val backgroundColor by animateColorAsState(
        targetValue = Color.White.copy(alpha = backgroundAlpha),
        label = "workspace-action-background"
    )

    IconButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        modifier = Modifier.size(48.dp)
    ) {
        Box(
            modifier = Modifier
                .size(18.dp)
                .background(backgroundColor, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

/** Inline variant of [SectionLabel] that fits inside the output header row. */
@Composable
private fun SectionLabelInline(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

/**
 * Row of the open workspaces, Visual Studio style: the one in front is marked,
 * tapping another one switches the panel and the editor to it, and the `X`
 * closes that workspace.
 */
@Composable
private fun WorkspaceSwitcherRow(
    session: WorkspaceSession,
    onCreateFileAt: (File) -> Unit,
    onCreateFolderAt: (File) -> Unit,
    onBeforeAction: () -> Unit,
    onCloseWorkspace: (Workspace) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        session.openWorkspaces.forEach { workspace ->
            val isActive = workspace.root.absolutePath == session.activeWorkspace?.root?.absolutePath
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = PanelRowMinHeight)
                    .background(
                        if (isActive) {
                            MaterialTheme.colorScheme.surfaceContainerHighest
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        shape = RoundedCornerShape(10.dp)
                    )
                    .clickable(onClick = buttonInfoAction(
                        "workspace.activate.${workspace.root.name}",
                        "Switch to ${workspace.root.name}"
                    ) {
                        onBeforeAction()
                        session.activateWorkspace(workspace)
                    })
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Icon(
                    imageVector = _Icons.FolderRectOpen,
                    contentDescription = null,
                    tint = if (isActive) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = workspaceTabName(workspace.name, session.openWorkspaces.size),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 6.dp)
                )
                CreateEntryMenu(
                    directory = workspace.root,
                    onBeforeOpen = onBeforeAction,
                    onCreateFile = {
                        session.activateWorkspace(workspace)
                        onCreateFileAt(workspace.root)
                    },
                    onCreateFolder = {
                        session.activateWorkspace(workspace)
                        onCreateFolderAt(workspace.root)
                    }
                )
                IconButton(
                    onClick = buttonInfoAction("workspace.close", "Close workspace ${workspace.name}") {
                        onBeforeAction()
                        onCloseWorkspace(workspace)
                    },
                    modifier = Modifier.size(20.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Close ${workspace.name}",
                        modifier = Modifier.size(12.dp)
                    )
                }

            }
        }

        if (session.openWorkspaces.size < MAX_OPEN_WORKSPACES) {
            val remaining = MAX_OPEN_WORKSPACES - session.openWorkspaces.size
            Text(
                text = "$remaining free",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun workspaceTabName(name: String, workspaceCount: Int): String =
    if (workspaceCount >= 3 && name.length > 10) {
        name.take(10) + "***"
    } else {
        name
    }

@Composable
private fun SectionHeader(
    title: String,
    subtitle: String?,
    onClose: () -> Unit = {},
    onOpenFolder: () -> Unit = {},
    onDrag: (IntOffset) -> Unit = {},
    isExpanded: Boolean = false,
    onToggleExpand: () -> Unit = {}
) {
    val currentOnDrag = rememberUpdatedState(onDrag)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                // A full-screen panel has nowhere to be dragged to.
                if (isExpanded) {
                    Modifier
                } else {
                    Modifier.pointerInput(Unit) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            currentOnDrag.value(
                                IntOffset(dragAmount.x.roundToInt(), dragAmount.y.roundToInt())
                            )
                        }
                    }
                }
            )
    ) {
        // Grab bar: makes the panel obviously draggable, the same cue the floating
        // compile button and the rectangle toolbar use.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 2.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .width(20.dp)
                    .height(3.dp)
                    .background(
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(2.dp)
                    )
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 4.dp)
        ) {
        // The title block is clickable when there is no workspace behind it: "Share a folder"
        // is then the picker affordance itself, not a dead label.
        Column(
            modifier = Modifier
                .weight(1f)
                .then(
                    if (title == "Share a folder") {
                        Modifier.clickable(
                            onClick = buttonInfoAction("workspace.open_folder", "Open workspace folder", onOpenFolder)
                        )
                    } else {
                        Modifier
                    }
                )
        ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (!subtitle.isNullOrEmpty()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        }
        IconButton(
            onClick = buttonInfoAction("workspace.expand", "Expand workspace panel", onToggleExpand),
            modifier = Modifier.size(32.dp).testTag("workspace_panel_expand")
        ) {
            Icon(
                imageVector = _Icons.ExpandGlass,
                contentDescription = if (isExpanded) "Collapse workspace panel" else "Expand workspace panel",
                tint = if (isExpanded) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(16.dp)
            )
        }
        IconButton(
            onClick = buttonInfoAction("workspace.open_folder", "Open workspace folder", onOpenFolder),
            modifier = Modifier.size(32.dp)
        ) {
            Icon(
                imageVector = _Icons.FolderRectOpen,
                contentDescription = "Open workspace folder",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
        }
        IconButton(
            onClick = buttonInfoAction("workspace.close", "Close workspace", onClose),
            modifier = Modifier.size(32.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "Close workspace panel",
                modifier = Modifier.size(16.dp)
            )
        }
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 2.dp)
    )
}

/**
 * Document glyph of a panel row.
 *
 * Include files carry the `+` sheet and every other document the `{}` sheet, so a
 * Pawn source and an `#include` are told apart without reading the file name.
 */
@Composable
private fun DocumentIcon(extension: String, modifier: Modifier = Modifier) {
    val isInclude = extension.equals("inc", ignoreCase = true)
    Icon(
        imageVector = if (isInclude) _Icons.IncludeRect else _Icons.FileRect,
        contentDescription = null,
        tint = if (isInclude) {
            MaterialTheme.colorScheme.tertiary
        } else {
            MaterialTheme.colorScheme.primary
        },
        modifier = modifier.size(18.dp)
    )
}

@Composable
private fun OpenEditorRow(
    name: String,
    path: String,
    isActive: Boolean,
    isDirty: Boolean,
    onSelect: () -> Unit,
    onClose: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = PanelRowMinHeight)
            .background(
                color = if (isActive) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent
            )
            .clickable(onClick = buttonInfoAction("workspace.open_file", "Open file", onSelect))
            .padding(start = 12.dp, end = 4.dp)
    ) {
        DocumentIcon(name.substringAfterLast('.', ""))

        Column(modifier = Modifier
            .weight(1f)
            .padding(start = 8.dp)) {
            Text(
                text = name,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (path.isNotEmpty()) {
                Text(
                    text = path,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (isDirty) {
            Text(
                text = "•",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }

        IconButton(
            onClick = buttonInfoAction("workspace.close", "Close workspace", onClose),
            modifier = Modifier.size(32.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "Close $name",
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun FolderRow(
    node: WorkspaceNode,
    depth: Int,
    collapsed: Boolean,
    onToggle: () -> Unit,
    onBeforeCreate: () -> Unit,
    onCreateFile: () -> Unit,
    onCreateFolder: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = PanelRowMinHeight)
            .clickable(onClick = buttonInfoAction("workspace.toggle_folder", "Expand or collapse folder", onToggle))
            .padding(start = (4 + depth * 12).dp, end = 8.dp)
    ) {
        // The chevron rotates instead of swapping glyphs, so whether a directory is
        // open or closed is readable at a glance even at 18dp.
        Icon(
            imageVector = if (collapsed) Icons.AutoMirrored.Filled.KeyboardArrowRight else Icons.Filled.ExpandMore,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .size(18.dp)
                .graphicsLayer { rotationZ = if (collapsed) 0f else 90f }
        )
        Icon(
            imageVector = if (collapsed) _Icons.FolderRect else _Icons.FolderRectOpen,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier
                .padding(start = 2.dp)
                .size(18.dp)
        )
        Text(
            text = node.file.name,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(start = 8.dp)
        )
        Spacer(modifier = Modifier.weight(1f))
        CreateEntryMenu(
            directory = node.file,
            onBeforeOpen = onBeforeCreate,
            onCreateFile = onCreateFile,
            onCreateFolder = onCreateFolder
        )
    }
}

@Composable
private fun CreateEntryMenu(
    directory: File,
    onBeforeOpen: () -> Unit,
    onCreateFile: () -> Unit,
    onCreateFolder: () -> Unit
) {
    val context = LocalContext.current
    val appLanguage = remember(context) { ContentConfig.getInstance(context).n_app_language }
    val isIndonesian = appLanguage == ContentConfig.AppLanguage.ID
    var expanded by remember(directory) { mutableStateOf(false) }
    Box {
        IconButton(
            onClick = buttonInfoAction("workspace.create_menu.${directory.absolutePath}", "Create file or folder in ${directory.name}") {
                onBeforeOpen()
                expanded = true
            },
            modifier = Modifier.size(32.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = if (isIndonesian) {
                    "Buat di ${directory.name}"
                } else {
                    "Create in ${directory.name}"
                },
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(if (isIndonesian) "File baru" else "New file") },
                onClick = buttonInfoAction("workspace.create_file", if (isIndonesian) "File baru" else "New file") {
                    expanded = false
                    onCreateFile()
                }
            )
            DropdownMenuItem(
                text = { Text(if (isIndonesian) "Folder baru" else "New folder") },
                onClick = buttonInfoAction("workspace.create_folder", if (isIndonesian) "Folder baru" else "New folder") {
                    expanded = false
                    onCreateFolder()
                }
            )
        }
    }
}

@Composable
private fun FileRow(
    node: WorkspaceNode,
    depth: Int,
    isActive: Boolean,
    isDirty: Boolean,
    compileMark: com.rvdjv.pawnmc.apps_data.data_compiler.CompileFileMarks.Mark? = null,
    onOpen: () -> Unit
) {
    val nameColor = when (compileMark) {
        com.rvdjv.pawnmc.apps_data.data_compiler.CompileFileMarks.Mark.ERROR ->
            Color(0xFFEF4444)
        com.rvdjv.pawnmc.apps_data.data_compiler.CompileFileMarks.Mark.WARNING ->
            Color(0xFF22C55E)
        null -> if (isDirty) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = PanelRowMinHeight)
            .background(
                color = if (isActive) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent
            )
            .clickable(onClick = buttonInfoAction("workspace.open_file", "Open file", onOpen))
            .padding(start = (26 + depth * 12).dp, end = 8.dp)
    ) {
        DocumentIcon(node.file.extension)

        Text(
            text = node.file.name,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            color = nameColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(start = 8.dp)
        )

        if (isDirty) {
            Text(
                text = "•",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun SearchHitRow(hit: WorkspaceSearchHit, onOpen: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = PanelRowMinHeight)
            .clickable(onClick = buttonInfoAction("workspace.open_folder", "Open folder", onOpen))
            .padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        Text(
            text = "${hit.file.name}:${hit.line}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = hit.preview,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** One tree entry paired with its indent depth. */
private data class FlatNode(val node: WorkspaceNode, val depth: Int)

private const val INITIAL_VISIBLE_NODES = 80
private const val NODE_REVEAL_BATCH_SIZE = 80
private const val NODE_REVEAL_INTERVAL_MS = 24L

/**
 * Turns the recursive [WorkspaceNode] tree into the flat, depth-annotated list a
 * [LazyColumn] can render, skipping the children of collapsed folders.
 *
 * Must be called from a `remember` keyed on [Workspace.tree] and
 * [Workspace.collapsedPaths]: the snapshot reads happen inside this plain function,
 * so Compose cannot observe them and would otherwise reuse a stale list.
 */
private fun flattenWorkspaceNodes(workspace: Workspace): List<FlatNode> {
    val output = mutableListOf<FlatNode>()

    fun walk(nodes: List<WorkspaceNode>, depth: Int) {
        nodes.forEach { node ->
            output += FlatNode(node, depth)
            if (node.isDirectory && workspace.isExpanded(node)) {
                walk(node.children, depth + 1)
            }
        }
    }

    walk(workspace.tree, 0)
    return output
}
