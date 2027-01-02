package com.rvdjv.pawnmc.user_interface.editor.portal
import com.rvdjv.pawnmc.apps_data.data_logging.fault
import com.rvdjv.pawnmc.apps_data.data_logging.PawnMcFault

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.material3.CircularProgressIndicator

import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.rvdjv.pawnmc.apps_data.data_compiler.Compiler
import com.rvdjv.pawnmc.apps_data.data_config.AppStorage
import com.rvdjv.pawnmc.apps_data.data_config.ContentConfig
import com.rvdjv.pawnmc.apps_data.data_config.StarStorage
import com.rvdjv.pawnmc.apps_data.data_logging._log_export
import com.rvdjv.pawnmc.user_interface._Icons
import com.rvdjv.pawnmc.user_interface.common.Button.buttonInfoAction
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

internal data class PortalEntry(
    val command: String,
    val output: String,
    val markdown: Boolean = false,
    /** Whether the `% command` line is echoed above the output. */
    val showPrompt: Boolean = true,
    /** Source path of a `pawncc` run, fed into the exported log header. */
    val sourcePath: String? = null,
    /** Compile time of a `pawncc` run, fed into the exported log header. */
    val durationLabel: String? = null
)

@Composable
internal fun DeveloperPortal(
    context: Context,
    language: ContentConfig.AppLanguage,
    activeSource: File?,
    workspaceRoot: File?,
    selectedVersion: ContentConfig.CompilerVersion,
    onVersionChange: (ContentConfig.CompilerVersion) -> Unit,
    onClose: () -> Unit,
    onExpandedChange: (Boolean) -> Unit = {},
    onCompile: suspend (File, List<String>, ContentConfig.CompilerVersion) -> String
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val keyboard = LocalSoftwareKeyboardController.current
    val scrollState = rememberScrollState()
    val entries = remember {
        mutableStateListOf<PortalEntry>().apply {
            addAll(PortalStore.load(context, limit = 24))
        }
    }
    var input by remember { mutableStateOf("") }
    var isRunning by remember { mutableStateOf(false) }
    var inputImmersive by remember { mutableStateOf(true) }
    var dragOffset by remember { mutableStateOf(IntOffset.Zero) }
    val currentDragOffset = rememberUpdatedState(dragOffset)
    // Full-screen mode: the card fills the whole canvas, drag is disabled and the
    // host hides every other floating control while it is on (see [isPortalExpanded]).
    var isExpanded by remember { mutableStateOf(false) }
    // The host reacts to the focus-mode switch: hiding the floating stack and
    // reporting the mode back through the callback so the portal owns the screen.
    LaunchedEffect(isExpanded) { onExpandedChange(isExpanded) }

    fun text(key: String) = PortalText.get(context, key, language)

    // Saving a log is the same flow as the main interface and the workspace panel:
    // the system "create document" picker, so the `.log` lands wherever the user owns.
    var pendingLogText by remember { mutableStateOf("") }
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
                text(if (saved) "terminal.log.download.success" else "terminal.log.download.failed"),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    /** Runs [commandLine] as if it had been typed in the console. */
    fun submit(commandLine: String = input.trim(), isAutomatic: Boolean = false) {
        if (commandLine.isEmpty() || isRunning) return
        input = ""
        keyboard?.hide()
        isRunning = true
        scope.launch {
            runCommandAndUpdateTranscript(
                commandLine = commandLine,
                isAutomatic = isAutomatic,
                context = context,
                language = language,
                activeSource = activeSource,
                workspaceRoot = workspaceRoot,
                selectedVersion = selectedVersion,
                onVersionChange = onVersionChange,
                onCompile = onCompile,
                entries = entries,
                setRunning = { isRunning = it },
                onCommandFinished = { _, _ -> }
            )
        }
    }

    // Opening the portal should never show an empty console, so `docs` runs once
    // as soon as it appears. The docs entry is marked as pre-recorded, which keeps
    // the `% docs` prompt out of the transcript while still filling the view.
    LaunchedEffect(Unit) {
        if (entries.isEmpty()) submit("docs", isAutomatic = true)
    }

    LaunchedEffect(entries.size, isRunning) {
        if (!isRunning) scrollState.animateScrollTo(scrollState.maxValue)
    }

    /**
     * Everything the console currently shows, in order, which is exactly what the
     * copy / download buttons act on. Markdown entries are plain text here.
     */
    fun transcriptText(): String = entries.joinToString("\n\n") { entry ->
        if (entry.showPrompt) "% ${entry.command}\n${entry.output}" else entry.output
    }.trim()

    /** Walks the transcript backwards to the most recent `pawncc` run. */
    fun lastCompileEntry(): PortalEntry? =
        entries.lastOrNull { it.command.trim().substringBefore(' ').equals("pawncc", ignoreCase = true) }

    /**
     * Builds the enriched `.log` header — date, compiler and app version, device,
     * compile info — in front of the transcript, the same block the main interface
     * writes. Returns `null` when no compile has run yet.
     */
    fun buildLogText(): String? {
        val lastCompile = lastCompileEntry() ?: return null
        val output = transcriptText().takeIf { it.isNotBlank() } ?: return null
        val appVersion = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull()
        val sourcePath = lastCompile.sourcePath
            ?: PortalCommandParser.tokenize(lastCompile.command)
                ?.drop(1)?.firstOrNull { !it.startsWith("-") }
            ?: activeSource?.path
        val info = _log_export.HeaderInfo(
            compilerVersion = selectedVersion.label,
            appVersion = appVersion,
            sourcePath = sourcePath,
            exitCode = null,
            durationLabel = lastCompile.durationLabel,
            lineCount = output.lines().size
        )
        // The recorded source wins over `activeSource`, which may have moved on
        // between the compile and the tap on download.
        return _log_export.buildHeader(info) + output
    }

    BackHandler(enabled = true, onBack = onClose)

    // Leaving the portal must never leave the host stuck in focus mode.
    DisposableEffect(Unit) {
        onDispose { onExpandedChange(false) }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(20f)
            .testTag("developer_portal")
    ) {
        val horizontalLimit = with(density) { (maxWidth / 2f - 36.dp).toPx().coerceAtLeast(0f) }
        val verticalLimit = with(density) { (maxHeight / 2f - 48.dp).toPx().coerceAtLeast(0f) }
        val limitedDragOffset = IntOffset(
            dragOffset.x.coerceIn(-horizontalLimit.roundToInt(), horizontalLimit.roundToInt()),
            dragOffset.y.coerceIn(-verticalLimit.roundToInt(), verticalLimit.roundToInt())
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.scrim.copy(alpha = if (isExpanded) 0.55f else 0.12f))
                .pointerInput(Unit) { detectTapGestures { } }
        )

        Surface(
            shape = if (isExpanded) RoundedCornerShape(0.dp) else RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = if (isExpanded) {
                null
            } else {
                BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            },
            shadowElevation = if (isExpanded) 0.dp else 14.dp,
            modifier = Modifier
                .align(Alignment.Center)
                .offset { if (isExpanded) IntOffset.Zero else limitedDragOffset }
                .fillMaxWidth(if (isExpanded) 1f else 0.92f)
                .then(
                    // `widthIn(max)` with an unspecified max is a no-op; skipping it
                    // in full-screen mode keeps the card exactly the canvas wide.
                    if (isExpanded) Modifier else Modifier.widthIn(max = 620.dp)
                )
                .fillMaxHeight(if (isExpanded) 1f else 0.78f)
                .heightIn(min = 220.dp)
                .imePadding()
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            // A full-screen card has nowhere to be dragged to.
                            if (isExpanded) Modifier else Modifier
                                .pointerInput(Unit) {
                                    detectDragGestures { change, dragAmount ->
                                        change.consume()
                                        dragOffset = IntOffset(
                                            currentDragOffset.value.x + dragAmount.x.roundToInt(),
                                            currentDragOffset.value.y + dragAmount.y.roundToInt()
                                        )
                                    }
                                }
                        ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Developer Portal",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = selectedVersion.value,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Hi!",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                    // Copy / download sit right before the expand toggle, with the
                    // same icons and behaviour the main interface and the workspace
                    // panel use. Both stay disabled until a `pawncc` run exists.
                    val logEnabled = !isRunning && lastCompileEntry() != null
                    val logTint = if (logEnabled) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                    }
                    IconButton(
                        onClick = buttonInfoAction("portal.download", text("terminal.download")) {
                            val logText = buildLogText()
                            if (logText == null) {
                                Toast.makeText(context, text("terminal.log.empty"), Toast.LENGTH_SHORT).show()
                            } else {
                                pendingLogText = logText
                                val baseName = lastCompileEntry()?.let { entry ->
                                    entry.sourcePath ?: PortalCommandParser.tokenize(entry.command)
                                        ?.drop(1)?.firstOrNull { arg -> !arg.startsWith("-") }
                                }?.let { File(it).nameWithoutExtension }
                                    ?.takeIf { it.isNotBlank() }
                                    ?: activeSource?.nameWithoutExtension
                                        ?.takeIf { it.isNotBlank() }
                                    ?: "pawnmc-compile-output"
                                downloadLogLauncher.launch("$baseName.log")
                            }
                        },
                        enabled = logEnabled,
                        modifier = Modifier.size(40.dp).testTag("developer_portal_download")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ArrowDownward,
                            contentDescription = text("terminal.download"),
                            tint = logTint
                        )
                    }
                    IconButton(
                        onClick = buttonInfoAction("portal.copy", text("terminal.copy")) {
                            val logText = buildLogText()
                            if (logText == null) {
                                Toast.makeText(context, text("terminal.log.empty"), Toast.LENGTH_SHORT).show()
                            } else {
                                // Chunked so a long console log is not clipped by the OS.
                                _log_export.copyChunked(context, logText, "PawnMC Compilation Result")
                                Toast.makeText(context, text("terminal.log.copy.success"), Toast.LENGTH_SHORT).show()
                            }
                        },
                        enabled = logEnabled,
                        modifier = Modifier.size(40.dp).testTag("developer_portal_copy")
                    ) {
                        Icon(
                            imageVector = _Icons.CopySlash,
                            contentDescription = text("terminal.copy"),
                            tint = logTint
                        )
                    }
                    // Expand toggle: right after the greeting and before the close
                    // cross, forcing the card over the whole canvas so every floating
                    // control of the host disappears while it is on.
                    IconButton(
                        onClick = buttonInfoAction(
                            "portal.expand",
                            if (isExpanded) text("terminal.expand.off") else text("terminal.expand.on")
                        ) { isExpanded = !isExpanded },
                        modifier = Modifier.size(40.dp).testTag("developer_portal_expand")
                    ) {
                        Icon(
                            imageVector = _Icons.ExpandGlass,
                            contentDescription = if (isExpanded) text("terminal.expand.off") else text("terminal.expand.on"),
                            tint = if (isExpanded) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    IconButton(
                        onClick = buttonInfoAction("portal.close", text("terminal.close"), onClose),
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = text("terminal.close"))
                    }
                }
                // Full-width rule under the "Developer Portal" title, the same style as
                // the rule under a level-1 heading in the docs output.
                com.rvdjv.pawnmc.user_interface.common.SectionRule(
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                        .verticalScroll(scrollState)
                        .testTag("developer_portal_output")
                ) {
                    if (entries.isEmpty()) {
                        Text(
                            text = text("terminal.ready"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    entries.forEach { entry ->
                        if (entry.showPrompt) {
                            Text(
                                text = "% ${entry.command}",
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                modifier = Modifier.padding(top = 6.dp, bottom = 3.dp)
                            )
                        }
                        if (entry.markdown) {
                            MarkdownOutput(entry.output)
                        } else {
                            // Colour the Explainer's `<<error>>` / `<<warning>>` /
                            // `<<fatal error>>` markers yellow (the same ExplainMarkerColor
                            // the main output panel uses) instead of the plain output text.
                            val highlighted = com.rvdjv.pawnmc.user_interface.main
                                .explainHighlightedText(entry.output)
                            Text(
                                text = highlighted,
                                color = MaterialTheme.colorScheme.onSurface,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                            )
                        }
                    }
                    if (isRunning) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(text("terminal.running"), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                // Input on top: the field now sits directly under the title bar, so it
                // is the first thing the eye meets and suggestions unfold below it
                // instead of being pushed off-screen by a growing transcript.
                val suggestions = PortalCommandParser.suggestions(input, activeSource?.name)
                AnimatedVisibility(
                    visible = inputImmersive || input.isNotBlank() || suggestions.isNotEmpty(),
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Column {
                        // 3x3 grid of what can actually be typed. With nothing typed
                        // it lists every everyday command (`ls`, `whoami`, `time`, ...)
                        // rather than only the PawnCC documentation; while typing it
                        // shows the prefix matches, still laid out as a grid so the
                        // rows never turn into a tall list that pushes the input off
                        // the bottom of the floating card.
                        val gridCells = if (input.isBlank()) {
                            PortalCommandParser.commandGrid(activeSource?.name)
                        } else {
                            suggestions
                        }
                        if (gridCells.isNotEmpty()) {
                            CommandSuggestionGrid(
                                cells = gridCells,
                                // A cell that completes a typed command is for the
                                // field (`hel` -> `help`) so the user can review it or
                                // add arguments before running it. The discoverability
                                // grid (nothing typed) keeps running a plain command
                                // straight on tap, and a full command template
                                // (`pawncc "file.pwn"`) only fills the field because
                                // compiling whatever is loaded stays an explicit choice.
                                onCellClick = { cell ->
                                    if (cell.contains(' ') || input.isNotBlank()) {
                                        input = cell
                                    } else {
                                        submit(cell)
                                    }
                                }
                            )
                        }
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = "%",
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
                                modifier = Modifier.padding(end = 8.dp, bottom = 10.dp)
                            )
                            OutlinedTextField(
                                value = input,
                                onValueChange = { input = it.take(500) },
                                modifier = Modifier.weight(1f).testTag("developer_portal_input"),
                                // Enter inserts a newline (like a PC text area) instead of
                                // sending the command; the Send button remains the only way to
                                // run it, so a multi-line command is never submitted early.
                                singleLine = false,
                                maxLines = 6,
                                enabled = !isRunning,
                                shape = RoundedCornerShape(12.dp),
                                placeholder = { Text(text("terminal.input.placeholder"), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                // Default IME action: Enter inserts a newline instead of sending.
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Default)
                            )
                            IconButton(
                                onClick = buttonInfoAction("portal.run", text("terminal.run")) { submit() },
                                enabled = !isRunning && input.isNotBlank()
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = text("terminal.run"))
                            }
                        }
                    }
                }
            }
        }
    }
}

private suspend fun runCommandAndUpdateTranscript(
    commandLine: String,
    isAutomatic: Boolean,
    context: Context,
    language: ContentConfig.AppLanguage,
    activeSource: File?,
    workspaceRoot: File?,
    selectedVersion: ContentConfig.CompilerVersion,
    onVersionChange: (ContentConfig.CompilerVersion) -> Unit,
    onCompile: suspend (File, List<String>, ContentConfig.CompilerVersion) -> String,
    entries: MutableList<PortalEntry>,
    setRunning: (Boolean) -> Unit,
    onCommandFinished: (String, Boolean) -> Unit
) {
    try {
        val result = executeCommand(
            commandLine, context, language, activeSource, workspaceRoot, selectedVersion,
            onVersionChange,
            onCompile,
            clearTranscript = {
                entries.clear()
                PortalStore.clear(context)
            }
        )
        if (result.record) {
            val entry = PortalEntry(
                commandLine,
                result.output,
                result.markdown,
                showPrompt = !isAutomatic,
                sourcePath = result.sourcePath,
                durationLabel = result.durationLabel
            )
            entries += entry
            PortalStore.record(context, entry)
            trimTranscript(entries)
        }
    } finally {
        setRunning(false)
        onCommandFinished(commandLine, isAutomatic)
    }
}

private data class PortalCommandResult(
    val output: String,
    val markdown: Boolean = false,
    val record: Boolean = true,
    /** Compile time of a `pawncc` run, for the exported log header. */
    val durationLabel: String? = null,
    /** Source path of a `pawncc` run, for the exported log header. */
    val sourcePath: String? = null
) {
    fun withSource(source: File?) = copy(
        sourcePath = source?.path,
        durationLabel = Regex("(?i)compilation time:\\s*(.+)")
            .find(output)?.groupValues?.get(1)?.trim()
    )
}

private suspend fun executeCommand(
    commandLine: String,
    context: Context,
    language: ContentConfig.AppLanguage,
    activeSource: File?,
    workspaceRoot: File?,
    selectedVersion: ContentConfig.CompilerVersion,
    onVersionChange: (ContentConfig.CompilerVersion) -> Unit,
    onCompile: suspend (File, List<String>, ContentConfig.CompilerVersion) -> String,
    clearTranscript: () -> Unit
): PortalCommandResult {
    val tokens = PortalCommandParser.tokenize(commandLine)
        ?: return PortalCommandResult(PortalText.get(context, "terminal.error.quote", language))
    val command = tokens.firstOrNull()?.lowercase().orEmpty()
    val text: (String) -> String = { key -> PortalText.get(context, key, language) }
    return when (command) {
        "help" -> PortalCommandResult(text("terminal.help"))
        "docs" -> PortalCommandResult(PortalDocs.content(language), markdown = true)
        "clear", "celar" -> {
            clearTranscript()
            PortalCommandResult("", record = false)
        }
        "switch" -> switchCommand(tokens, selectedVersion, onVersionChange, text)
        "pawncc" -> pawnccCommand(tokens, activeSource, workspaceRoot, selectedVersion, onCompile, text)
        "ls" -> listFilesCommand(activeSource, workspaceRoot)
        "whoami" -> PortalCommandResult("pawnmc")
        "time" -> PortalCommandResult(java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date()))
        "date" -> PortalCommandResult(java.text.SimpleDateFormat("EEE MMM dd HH:mm:ss z yyyy", java.util.Locale.US).format(java.util.Date()))
        "which" -> whichCommand(tokens, context, selectedVersion)
        "deviceinfo" -> deviceInfoCommand()
        "version" -> versionCommand(context, selectedVersion)
        "github" -> PortalCommandResult("https://github.com/novusr/PawnMC")
        "disnotify" -> {
            try {
                val disabled = AppStorage.toggleButtonHelpNotifications(context)
                PortalCommandResult(
                    text(if (disabled) "terminal.disnotify.enabled" else "terminal.disnotify.disabled")
                )
            } catch (error: java.io.IOException) {
                PortalCommandResult(
                    text("terminal.disnotify.failed").replace("{error}", error.message.orEmpty())
                )
            } catch (error: SecurityException) {
                PortalCommandResult(
                    text("terminal.disnotify.failed").replace("{error}", error.message.orEmpty())
                )
            }
        }
        "nostar" -> nostarCommand(tokens, context, text)
        else -> unknownCommand(command, text)
    }
}

/**
 * `nostar <enable|disable|status>` — controls the `Documents/PawnMC/._nostar` marker
 * that hides the Star compile minigame. Pure in-process file work: no shell, no
 * external process, and no duplicate marker (`disable` is a no-op when the marker
 * is already gone, `enable` is a no-op when it already exists).
 */
private fun nostarCommand(
    tokens: List<String>,
    context: Context,
    text: (String) -> String
): PortalCommandResult {
    val action = tokens.getOrNull(1)?.lowercase()
    if (tokens.size > 2 || action !in setOf("enable", "disable", "status")) {
        return PortalCommandResult(text("terminal.nostar.usage"))
    }
    return when (action) {
        "enable" -> {
            try {
                StarStorage.enableNoStar(context)
                PortalCommandResult(
                    text("terminal.nostar.enabled")
                        .replace("{path}", StarStorage.NOSTAR_MARKER_DISPLAY_PATH)
                )
            } catch (error: java.io.IOException) {
                PortalCommandResult(
                    text("terminal.nostar.failed").replace("{error}", error.message.orEmpty())
                )
            } catch (error: SecurityException) {
                PortalCommandResult(
                    text("terminal.nostar.failed").replace("{error}", error.message.orEmpty())
                )
            }
        }
        "disable" -> {
            try {
                StarStorage.disableNoStar(context)
                PortalCommandResult(text("terminal.nostar.disabled"))
            } catch (error: java.io.IOException) {
                PortalCommandResult(
                    text("terminal.nostar.failed").replace("{error}", error.message.orEmpty())
                )
            } catch (error: SecurityException) {
                PortalCommandResult(
                    text("terminal.nostar.failed").replace("{error}", error.message.orEmpty())
                )
            }
        }
        else -> when (val status = StarStorage.noStarStatus(context)) {
            is StarStorage.NoStarStatus.Enabled -> PortalCommandResult(text("terminal.nostar.status.enabled"))
            is StarStorage.NoStarStatus.Disabled -> PortalCommandResult(text("terminal.nostar.status.disabled"))
            is StarStorage.NoStarStatus.Unavailable -> PortalCommandResult(text("terminal.nostar.status.unavailable"))
        }
    }
}

private fun switchCommand(
    tokens: List<String>,
    selectedVersion: ContentConfig.CompilerVersion,
    onVersionChange: (ContentConfig.CompilerVersion) -> Unit,
    text: (String) -> String
): PortalCommandResult {
    val requested = when (tokens.getOrNull(1)?.removePrefix("3.10.")) {
        null -> selectedVersion.other()
        "7" -> ContentConfig.CompilerVersion.V3107
        "11" -> ContentConfig.CompilerVersion.V31011
        "12" -> ContentConfig.CompilerVersion.V31012
        else -> null
    }
    if (tokens.size > 2 || requested == null) return PortalCommandResult(text("terminal.error.switch"))
    if (!Compiler.isLibraryReady(requested)) {
        return PortalCommandResult("Compiler library lib${requested.libraryName}.so is missing")
    }
    onVersionChange(requested)
    // A portal `switch` pins the compiler too: the host binds the stored version
    // and turns Forced mode on, so the next compile from Settings, the main
    // screen, or this portal cannot be pulled back to another version by Auto
    // detection.
    Compiler.bindForcedContentVersion(requested)
    return PortalCommandResult(
        text("terminal.switch.success")
            .replace("{version}", requested.value)
            .replace("{restart}", if (Compiler.isRestartRequired(requested)) text("terminal.switch.restart") else "")
    )
}

private suspend fun pawnccCommand(
    tokens: List<String>,
    activeSource: File?,
    workspaceRoot: File?,
    selectedVersion: ContentConfig.CompilerVersion,
    onCompile: suspend (File, List<String>, ContentConfig.CompilerVersion) -> String,
    text: (String) -> String
): PortalCommandResult {
    if (tokens.size == 1) return PortalCommandResult(text("terminal.pawncc.usage"))
    val root = workspaceRoot ?: activeSource?.parentFile
    val invocation = root?.let { PortalCommandParser.pawnccInvocation(tokens.drop(1), it) }
        ?: return PortalCommandResult(text("terminal.error.source"))
    // In Forced mode the stored selection is the single source of truth, so the
    // portal compile follows it even if the caller handed an older snapshot.
    val version = Compiler.resolveCompileVersion(
        sourcePath = invocation.source.absolutePath,
        selectedVersion = selectedVersion,
        detectedVersion = null
    )
    if (Compiler.isRestartRequired(version)) return PortalCommandResult(text("terminal.error.restart"))
    val result = runCatching { onCompile(invocation.source, invocation.options, version) }
        .getOrElse { "${text("terminal.error.execution")} ${it.message.orEmpty()}" }
    // Pure auto-switch: 3.10.7 output mentioning __addressof moves the stored
    // selection to 3.10.11; output from 3.10.11 itself is left alone. Forced
    // mode (set by `switch` or Settings) is never rewritten.
    Compiler.bindAddressOfPolicy(result, version)
    return PortalCommandResult(result).withSource(invocation.source)
}

private fun listFilesCommand(activeSource: File?, workspaceRoot: File?): PortalCommandResult {
    val root = workspaceRoot ?: activeSource?.parentFile
    val files = root?.listFiles()?.map { if (it.isDirectory) "${it.name}/" else it.name }?.sorted()
    return PortalCommandResult(files?.takeIf { it.isNotEmpty() }?.joinToString("  ")
        ?: "gamemodes/  filterscripts/  include/  pawno/  scriptfiles/  server.cfg")
}

private fun whichCommand(
    tokens: List<String>,
    context: Context,
    selectedVersion: ContentConfig.CompilerVersion
): PortalCommandResult {
    val target = tokens.getOrNull(1)
    val output = when (target?.lowercase()) {
        null -> "usage: which <command>"
        "pawncc" -> "/system/bin/pawncc (${selectedVersion.value})"
        "mariadbd", "mariadb" -> "${context.filesDir.absolutePath}/mariadb/bin/mariadbd"
        "qemu-i386" -> "${context.applicationInfo.nativeLibraryDir}/libqemu-i386.so"
        "sh", "bash" -> "/system/bin/sh"
        "nostar" -> "built-in command: nostar (enable | disable | status) — controls the Star compile minigame marker Documents/PawnMC/._nostar. Run 'help' or 'docs' for details."
        else -> if (PortalCommandParser.isBuiltinCommand(target.orEmpty())) {
            "built-in command: $target"
        } else {
            "$target: command not found"
        }
    }
    return PortalCommandResult(output)
}

private fun deviceInfoCommand(): PortalCommandResult = PortalCommandResult(buildString {
    appendLine("Device: ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} (${android.os.Build.DEVICE})")
    appendLine("Android: ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT})")
    appendLine("ABIs: ${android.os.Build.SUPPORTED_ABIS.joinToString(", ")}")
    append("Board: ${android.os.Build.BOARD} | Hardware: ${android.os.Build.HARDWARE}")
})

private fun versionCommand(
    context: Context,
    selectedVersion: ContentConfig.CompilerVersion
): PortalCommandResult {
    val packageInfo = runCatching {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(context.packageName, android.content.pm.PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0)
        }
    }.getOrNull()
    return PortalCommandResult("PawnMC v${packageInfo?.versionName ?: "1.5.4"} (compiler: ${selectedVersion.value})")
}

private fun unknownCommand(command: String, text: (String) -> String): PortalCommandResult {
    val near = PortalCommandParser.nearMisses(command)
    val base = text("terminal.error.command")
        .replace("{commands}", PortalCommandParser.commandNames.joinToString(", ") { "`$it`" })
    val output = if (near.isEmpty()) base else base + "\n" +
        text("terminal.error.command.suggest").replace("{matches}", near.joinToString(", ") { "`$it`" })
    return PortalCommandResult(output)
}

private fun trimTranscript(entries: MutableList<PortalEntry>) {
    while (entries.size > 24) entries.removeAt(0)
}
