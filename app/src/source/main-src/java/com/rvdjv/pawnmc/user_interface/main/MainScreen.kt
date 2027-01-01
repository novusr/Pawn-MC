package com.rvdjv.pawnmc.user_interface.main
import com.rvdjv.pawnmc.apps_data.data_logging.fault
import com.rvdjv.pawnmc.apps_data.data_logging.PawnMcFault

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Surface
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Pinch

import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FabPosition
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.rvdjv.pawnmc.apps_data.data_config.AppLocalization
import com.rvdjv.pawnmc.apps_data.data_config.AppStorage
import com.rvdjv.pawnmc.apps_data.data_config.ContentConfig
import com.rvdjv.pawnmc.user_interface.common.Button.buttonInfoAction
import com.rvdjv.pawnmc.apps_data.data_compiler.AmxToArchive
import com.rvdjv.pawnmc.apps_data.data_compiler.OutputDisplay
import com.rvdjv.pawnmc.apps_data.data_compiler.Explainer
import com.rvdjv.pawnmc.apps_data.data_runtime.PocketSampGateway
import com.rvdjv.pawnmc.BuildConfig

import com.rvdjv.pawnmc.user_interface._Icons
import com.rvdjv.pawnmc.user_interface.common.SvgAssetPainter
import com.rvdjv.pawnmc.user_interface.filebrowser.FileBrowserDialog
import com.rvdjv.pawnmc.user_interface.filebrowser.FileBrowserMode
import com.rvdjv.pawnmc.user_interface.editor.workspace.SourceStaging
import com.rvdjv.pawnmc.user_interface.editor.workspace.buildFilePickerIntent
import com.rvdjv.pawnmc.user_interface.theme.PawnMCTheme
import com.rvdjv.pawnmc.user_interface.theme.DarkSectionContainer
import com.rvdjv.pawnmc.user_interface.common.OverlayScrollbar
import com.rvdjv.pawnmc.user_interface.common.LazyListScrollbar
import com.rvdjv.pawnmc.user_interface.common.floatingDrag
import com.rvdjv.pawnmc.user_interface.common.lineCountOf
import com.rvdjv.pawnmc.user_interface.theme.status_error
import com.rvdjv.pawnmc.user_interface.theme.status_error_container
import com.rvdjv.pawnmc.user_interface.theme.status_idle
import com.rvdjv.pawnmc.user_interface.theme.status_success
import com.rvdjv.pawnmc.user_interface.theme.status_success_container
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.DecimalFormat

private const val VERSION_MARKER_TAG = "PawnMC-Version"

internal val SpaceXS = 4.dp
internal val SpaceS = 8.dp
internal val SpaceM = 16.dp
internal val SpaceL = 18.dp
internal val SpaceXL = 32.dp
internal val CardShape = RoundedCornerShape(20.dp)
internal val PillShape = RoundedCornerShape(28.dp)
internal val ActionButtonHeight = 48.dp
internal val OutputPanelHeight = 240.dp
internal fun shouldRestoreLastSelectedFile(workspaceAvailable: Boolean): Boolean = !workspaceAvailable

internal enum class CompileStatus(val label: String) {
    IDLE("IDLE :|"),
    COMPILING("COMPILING :?"),
    SUCCESS("SUCCESS :)"),
    ERROR("FAILED :(")
}

internal fun deriveStatus(isCompiling: Boolean, lastExitCode: Int?): CompileStatus = when {
    isCompiling -> CompileStatus.COMPILING
    lastExitCode == null -> CompileStatus.IDLE
    lastExitCode == 0 -> CompileStatus.SUCCESS
    else -> CompileStatus.ERROR
}

/** App version for the log header; blank when the package info cannot be read. */
internal fun appVersionText(context: Context): String? = runCatching {
    val info = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
        context.packageManager.getPackageInfo(context.packageName, 0)
    } else {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(context.packageName, 0)
    }
    info.versionName
}.getOrNull()

/**
 * Pulls the "Compilation time: ..." line out of the shown output, so the exported
 * header carries the same duration the user saw. `null` when no compile ran yet.
 */
internal fun latestCompilationTimeLabel(outputText: String): String? =
    Regex("(?i)compilation time:\\s*(.+)").find(outputText)?.groupValues?.get(1)?.trim()

/** Localisation keys of the rotating taglines, in the order the table lists them. */
internal val TAGLINE_KEYS = listOf(
    "app.tagline",
    "app.tagline.2",
    "app.tagline.3",
    "app.tagline.4",
)

/**
 * Picks one tagline for this app run.
 *
 * `remember { }` in the caller makes this once per process, not once per recomposition:
 * the phrase stays on screen all session and only changes on the next launch. The seed is
 * wall-clock milliseconds so launches differ, while a fixed tagline table keeps the
 * phrasing predictable for localisation.
 */
internal fun randomTagline(
    localizer: AppLocalization?,
    appLanguage: ContentConfig.AppLanguage,
    seed: Long = System.currentTimeMillis(),
): String {
    if (localizer == null) return "Compiling ideas on the go."
    val index = (seed % TAGLINE_KEYS.size.toLong()).toInt()
    return localizer.get(TAGLINE_KEYS[index], appLanguage, "Compiling ideas on the go.")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    viewModel: MainViewModel,
    onSettingsClick: () -> Unit,
    onEditorClick: () -> Unit,
    initialUri: Uri? = null,
    workspaceAvailable: Boolean = false,
    /**
     * Opens Settings focused on one section, used by the settings guide card.
     *
     * Kept separate from [onSettingsClick] so the caller can pass a target without the
     * screen having to know how Settings is launched. The default keeps the screen
     * previewable and testable on its own.
     */
    onOpenSettingsTarget: (SettingsTarget) -> Unit = { onSettingsClick() },
    editorOpen: Boolean = false,
) {
    val context = LocalContext.current
    val versionMarkerScope = rememberCoroutineScope()
    val outputScrollState = rememberScrollState()
    // Shared across screens so the localisation asset is read and parsed only once
    // per process; the main screen also warms it up in the background.
    val localizer = remember(context) { AppLocalization.shared(context) }
    val appLanguage = viewModel.n_app_language

    // state dialog
    var showFileBrowser by remember { mutableStateOf(false) }
    var showPermissionDialog by remember { mutableStateOf(false) }
    // Download-result dialog: when a compiled .amx exists the download button asks
    // which artefact to save (the .amx archive or the compile log); when the compile
    // failed there is no .amx, so the log save-as picker opens directly.
    var showDownloadChoiceDialog by remember { mutableStateOf(false) }
    // Header actions start collapsed, so the corner only shows the three-dot toggle until
    // the user asks for them.
    var headerActionsVisible by remember { mutableStateOf(false) }
    val onToggleActions = { headerActionsVisible = !headerActionsVisible }
    var headerActionLocked by remember { mutableStateOf(false) }
    fun performHeaderAction(action: () -> Unit) {
        if (headerActionLocked) return
        headerActionLocked = true
        action()
    }
    fun recordVersionMarker() {
        if (!hasStoragePermission(context)) return
        versionMarkerScope.launch(Dispatchers.IO) {
            try {
                val marker = AppStorage.recordPublicVersion(
                    context.applicationContext,
                    BuildConfig.VERSION_NAME
                )
                if (marker == null) {
                    Log.w(VERSION_MARKER_TAG, "Could not access Documents/PawnMC to record this app version.")
                }
            } catch (error: Exception) {
                Log.e(VERSION_MARKER_TAG, "Could not update the public version marker.", error)
            }
        }
    }
    var isStoragePermissionGranted by remember {
        mutableStateOf(hasStoragePermission(context))
    }
    val lifecycleOwner = LocalLifecycleOwner.current

    // The same system picker the workspace uses, wrapped in Intent.createChooser so
    // installed managers (ZArchiver and friends) answer the request directly.
    val filePickerScope = rememberCoroutineScope()
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val pickedUri = result.data?.data ?: return@rememberLauncherForActivityResult
        filePickerScope.launch {
            // The file is compiled in place, so only a document that maps back to a real
            // path on shared storage is accepted. Nothing is copied into a cache folder:
            // a staged copy used to leave the user's own file untouched on compile and
            // save. Only Pawn sources are valid compile targets.
            val file = runCatching {
                kotlinx.coroutines.withContext(Dispatchers.IO) {
                    SourceStaging.resolveRealFile(context, pickedUri)
                }
            }.getOrNull()
            if (file == null) {
                viewModel.reportSelectionError(
                    localizer?.get("main.file.browse.unresolved", appLanguage, "That document could not be read")
                        ?: "That document could not be read"
                )
                return@launch
            }
            val displayName = runCatching { SourceStaging.documentDisplayName(context, pickedUri) }
                .getOrNull() ?: file.name
            viewModel.openStagedFile(file.absolutePath, displayName)
        }
    }
    val archiveScope = rememberCoroutineScope()
    var pendingAmxToArchive by remember { mutableStateOf<File?>(null) }
    var isAmxToArchiveFlowActive by remember { mutableStateOf(false) }
    val archiveFolderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        val archive = pendingAmxToArchive
        pendingAmxToArchive = null
        if (archive == null) {
            isAmxToArchiveFlowActive = false
            return@rememberLauncherForActivityResult
        }
        if (treeUri == null) {
            archiveScope.launch(NonCancellable) {
                withContext(NonCancellable + Dispatchers.IO) {
                    runCatching { AmxToArchive.deleteTemporaryZip(archive) }
                        .onFailure {
                            Log.e("AmxToArchive", "Could not remove the cancelled temporary archive.", it)
                        }
                }
                isAmxToArchiveFlowActive = false
            }
            return@rememberLauncherForActivityResult
        }

        archiveScope.launch {
            var saveFailure: Exception? = null
            var cancellation: CancellationException? = null
            try {
                withContext(Dispatchers.IO) {
                    AmxToArchive.saveToFolder(context, archive, treeUri)
                }
            } catch (error: Exception) {
                if (error is CancellationException) cancellation = error else saveFailure = error
            }

            var cleanupFailure: Exception? = null
            try {
                withContext(NonCancellable + Dispatchers.IO) {
                    AmxToArchive.deleteTemporaryZip(archive)
                }
            } catch (error: Exception) {
                cleanupFailure = error
            }

            cancellation?.let { cancelled ->
                cleanupFailure?.let(cancelled::addSuppressed)
                isAmxToArchiveFlowActive = false
                throw cancelled
            }
            val savedFailure = saveFailure
            if (savedFailure != null) {
                Log.e("AmxToArchive", "Could not save the .amx archive.", savedFailure)
                Toast.makeText(
                    context,
                    localizer.format(
                        "main.archive.save_failed",
                        appLanguage,
                        "Failed to save .amx archive: {error}",
                        mapOf("error" to (savedFailure.message ?: localizer.get("main.error.unknown", appLanguage, "unknown error")))
                    ),
                    Toast.LENGTH_LONG
                ).show()
            } else {
                Toast.makeText(
                    context,
                    localizer.get("main.archive.saved", appLanguage, ".amx archive saved successfully"),
                    Toast.LENGTH_SHORT
                ).show()
            }
            if (cleanupFailure != null) {
                Log.e("AmxToArchive", "Could not remove the temporary .amx archive.", cleanupFailure)
            }
            isAmxToArchiveFlowActive = false
        }
    }

    fun archiveCompiledAmx() {
        val amxFile = viewModel.archiveableAmxOutput
        if (amxFile == null || viewModel.isCompiling || isAmxToArchiveFlowActive) {
            viewModel.refreshAmxToArchiveAvailability()
            return
        }
        isAmxToArchiveFlowActive = true
        archiveScope.launch {
            var createdArchive: File? = null
            try {
                val archive = withContext(Dispatchers.IO) {
                    AmxToArchive.createZip(amxFile, context.cacheDir)
                }
                createdArchive = archive
                pendingAmxToArchive = archive
                archiveFolderPicker.launch(null)
            } catch (error: Exception) {
                pendingAmxToArchive = null
                createdArchive?.let { archive ->
                    withContext(NonCancellable + Dispatchers.IO) {
                        runCatching { AmxToArchive.deleteTemporaryZip(archive) }
                            .onFailure {
                                Log.e("AmxToArchive", "Could not remove the failed temporary archive.", it)
                            }
                    }
                }
                isAmxToArchiveFlowActive = false
                if (error is CancellationException) throw error
                Log.e("AmxToArchive", "Could not create the .amx archive.", error)
                Toast.makeText(
                    context,
                    localizer.format(
                        "main.archive.create_failed",
                        appLanguage,
                        "Failed to create .amx archive: {error}",
                        mapOf("error" to (error.message ?: localizer.get("main.error.unknown", appLanguage, "unknown error")))
                    ),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    /** Opens the file picker, either the built-in browser or the system chooser. */
    fun browseCompileFile() {
        if (!isStoragePermissionGranted) {
            showPermissionDialog = true
            return
        }
        filePickerLauncher.launch(Intent.createChooser(buildFilePickerIntent(), null))
    }

    DisposableEffect(context, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val permissionGranted = hasStoragePermission(context)
                isStoragePermissionGranted = permissionGranted
                showPermissionDialog = !permissionGranted
                viewModel.refreshAmxToArchiveAvailability()
                if (!editorOpen) headerActionLocked = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(editorOpen) {
        headerActionLocked = editorOpen
    }

    LaunchedEffect(isStoragePermissionGranted) {
        if (isStoragePermissionGranted) recordVersionMarker()
    }

    LaunchedEffect(viewModel.archiveableAmxOutput) {
        while (viewModel.archiveableAmxOutput != null) {
            delay(1000)
            viewModel.refreshAmxToArchiveAvailability()
        }
    }

    // permission launchers
    val manageStorageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        isStoragePermissionGranted = hasStoragePermission(context)
        if (!isStoragePermissionGranted) {
            showPermissionDialog = true
        }
    }

    val legacyPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        isStoragePermissionGranted = permissions.entries.all { it.value }
        if (!isStoragePermissionGranted) {
            showPermissionDialog = true
        }
    }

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
            val message = if (saved) {
                localizer.get("main.output.download.success", appLanguage, "Log downloaded successfully")
            } else {
                localizer.get("main.output.download.failed", appLanguage, "Failed to download log")
            }
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    /** Builds the enriched log header and opens the system save-as picker for it. */
    fun startLogDownload() {
        val info = com.rvdjv.pawnmc.apps_data.data_logging._log_export.HeaderInfo(
            compilerVersion = viewModel.n_compiler_version.label,
            appVersion = appVersionText(context),
            sourcePath = viewModel.selectedFilePath,
            exitCode = viewModel.lastExitCode,
            durationLabel = latestCompilationTimeLabel(viewModel.outputText),
            lineCount = viewModel.outputText.lines().size
        )
        pendingLogText = com.rvdjv.pawnmc.apps_data.data_logging._log_export
            .buildHeader(info) + viewModel.outputText
        val baseName = viewModel.selectedFilePath?.let { File(it).nameWithoutExtension }
            ?.takeIf { it.isNotBlank() } ?: "pawnmc"
        downloadLogLauncher.launch("$baseName.log")
    }

    // A remembered Xed workspace owns startup selection. Do not revive the main
    // screen's stale single-file path (often TMP/normal.pwn) over an empty workspace.
    LaunchedEffect(Unit) {
        if (shouldRestoreLastSelectedFile(viewModel.workspaceAvailable)) viewModel.loadLastSelectedFile()

        if (!hasStoragePermission(context)) {
            showPermissionDialog = true
        }
    }

    // The startup console log is revealed one line per second while the main
    // screen is visible; leaving the screen cancels the reveal immediately and
    // keeps the lines already printed on screen. The `X`/`x` scramble that runs
    // before the real lines is cancelled the moment the user taps anywhere or
    // leaves the screen: the real info is printed at once instead.
    DisposableEffect(Unit) {
        viewModel.startConsoleStreaming()
        onDispose {
            viewModel.cancelStartupScramble()
            viewModel.stopConsoleStreaming()
        }
    }

    LaunchedEffect(viewModel.consoleStreamRevision) {
        viewModel.startConsoleStreaming()
    }

    // A file opened from the system ("Open with" / tapping a .pwn) is only consumed once
    // the permission dialog is out of the way. It is deliberately not part of the startup
    // path: resolving the intent used to scan the file system before the first frame and
    // pushed the window past the touch-feedback timeout, so the launch felt stuck.
    LaunchedEffect(initialUri, isStoragePermissionGranted) {
        if (isStoragePermissionGranted) {
            viewModel.handleInitialUri(initialUri)
        }
    }

    LaunchedEffect(viewModel.compileRequestId, isStoragePermissionGranted) {
        val pendingPath = viewModel.pendingCompilePath ?: return@LaunchedEffect
        if (!isStoragePermissionGranted) {
            showPermissionDialog = true
            return@LaunchedEffect
        }
        viewModel.consumePendingCompile() ?: return@LaunchedEffect
        var waited = 0
        while (viewModel.isPreparingFilesystem && waited < 100) {
            delay(200)
            waited++
        }
        viewModel.compileFile(
            path = pendingPath,
            isStoragePermissionGranted = true,
            onPermissionRequired = { showPermissionDialog = true }
        )
    }

    // autoscroll output
    LaunchedEffect(viewModel.outputText) {
        outputScrollState.animateScrollTo(outputScrollState.maxValue)
    }

    // permission dialog
    if (showPermissionDialog) {
        AlertDialog(
            onDismissRequest = { showPermissionDialog = false },
            title = {
                Column {
                    Text(localizer.get("main.perm.grand.title", appLanguage, "Grand Permissions Required!"))
                    com.rvdjv.pawnmc.user_interface.common.SectionRule()
                }
            },
            text = {
                Text(localizer.get("main.perm.grand.desc", appLanguage, "PawnMC needs Grand Permissions (All files access) so it can compile pawn files and write the amx output anywhere. This permission is also important because, if the application is uninstalled, your previous configurations can be restored when the application is reinstalled."))
            },
            confirmButton = {
                TextButton(
                    // No button-info popup here: this dialog is already an
                    // interruption, and stacking a second "Hey!" dialog about the
                    // Grant button on top of it reads as noise.
                    onClick = {
                        showPermissionDialog = false
                        requestStoragePermission(
                            context = context,
                            manageStorageLauncher = manageStorageLauncher,
                            legacyPermissionLauncher = legacyPermissionLauncher
                        )
                    }
                ) {
                    Text(localizer.get("main.perm.grand.grant", appLanguage, "Grant"))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showPermissionDialog = false
                    }
                ) {
                    Text(localizer.get("main.perm.grand.later", appLanguage, "Not now"))
                }
            }
        )
    }

    // The PocketSAMP action opens the embedded SA-MP server
    // runtime adopted from thirdparty/PocketSAMP. It runs as a separate activity on
    // top of this screen and returns here through its back handling, the same way
    // the Sora-based editor screen is hosted.
    fun openPocketSamp(): Boolean {
        // The embedded runtime speaks the language the PawnMC settings hold and
        // follows the same theme (light/dark/system); the dark look is the same
        // semi-violet ramp as this interface. The mapping onto PocketSAMP's own enums
        // lives in the flavor hook, because this source set is shared with the Nougat
        // flavor, which has no PocketSAMP module at all.
        val launched = PocketSampGateway.launch(context, appLanguage.value, viewModel.n_app_theme.value)
        if (!launched) {
            Toast.makeText(
                context,
                localizer.get(
                    "main.pocketsamp.launch_failed",
                    appLanguage,
                    "PocketSAMP could not be opened in this build."
                ),
                Toast.LENGTH_LONG
            ).show()
        }
        return launched
    }
    var showCompilingNotice by remember { mutableStateOf(false) }

    LaunchedEffect(viewModel.isCompiling) {
        if (viewModel.isCompiling) showCompilingNotice = true
    }
    // Compile result toast: fire once when a run finishes (compiling stops with an exit code).
    var compileResultShown by remember { mutableStateOf(false) }
    LaunchedEffect(viewModel.isCompiling) {
        if (viewModel.isCompiling) compileResultShown = false
    }
    LaunchedEffect(viewModel.isCompiling, viewModel.lastExitCode) {
        if (!viewModel.isCompiling && viewModel.lastExitCode != null && !compileResultShown) {
            compileResultShown = true
            val code = viewModel.lastExitCode
            if (code == 0) {
                Toast.makeText(
                    context,
                    localizer.get(
                        "main.compile.result.success",
                        appLanguage,
                        "Compilation successful | .amx generated"
                    ),
                    Toast.LENGTH_SHORT
                ).show()
            } else {
                Toast.makeText(
                    context,
                    localizer.get(
                        "main.compile.result.failed",
                        appLanguage,
                        "Compilation failed | check the output panel"
                    ),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    fun showCompilingBlockedToast() {
        Toast.makeText(
            context,
            localizer.get("main.busy.toast", appLanguage, "Settings, editor, and PocketSAMP are unavailable while compiling"),
            Toast.LENGTH_SHORT
        ).show()
    }

    val listState = rememberLazyListState()
    // "batalkan proses XXX tersebut seketika" while the user moves or clicks
    // anything: scrolling the page.
    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) viewModel.cancelStartupScramble()
    }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        /*
         * Bottom-start: this button belongs to the main screen, and the main screen's
         * panels live on the trailing edge.
         *
         * An earlier change removed it outright while chasing a floating button that
         * overlapped the Xed editor. That was the wrong control: the editor has its
         * own floating actions and never used this one, so deleting it here only took
         * the affordance away from the screen that does use it.
         */
        floatingActionButtonPosition = FabPosition.Start,
        floatingActionButton = {
            Column {
                val canArchiveAmx = !viewModel.isCompiling &&
                    viewModel.archiveableAmxOutput != null &&
                    !isAmxToArchiveFlowActive
                SmallFloatingActionButton(
                    onClick = buttonInfoAction("main.archive_amx", "Archive compiled .amx") {
                        if (canArchiveAmx) archiveCompiledAmx()
                    },
                    // Press-and-hold dragging: the three main-screen FABs follow the
                    // same movable gesture the editor's floating buttons use.
                    modifier = Modifier
                        .semantics {
                            contentDescription = "Archive compiled .amx"
                            if (!canArchiveAmx) disabled()
                        }
                        .floatingDrag(),
                    containerColor = if (canArchiveAmx) {
                        MaterialTheme.colorScheme.tertiaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    },
                    contentColor = if (canArchiveAmx) {
                        MaterialTheme.colorScheme.onTertiaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                ) {
                    Text(
                        text = "@",
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp
                    )
                }
                /**
                 * Cancel compilation: red while compiling, gray when idle.
                 * Tapping it aborts the running compile job and appends the
                 * detailed cancellation metadata to the output log.
                 */
                val isCompiling = viewModel.isCompiling
                val cancelCompileLabel = localizer.get(
                    "main.compile.cancel",
                    appLanguage,
                    "Cancel compilation"
                )
                SmallFloatingActionButton(
                    onClick = buttonInfoAction("main.cancel_compile", cancelCompileLabel) {
                        if (viewModel.cancelCompile()) {
                            Toast.makeText(
                                context,
                                localizer.get("main.compile.cancelled", appLanguage, "Compilation cancelled"),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    // Movable by press-and-hold, like the editor's floating buttons.
                    modifier = Modifier.floatingDrag(),
                    containerColor = if (isCompiling) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = if (isCompiling) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onSurfaceVariant
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = cancelCompileLabel,
                        tint = if (isCompiling) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp)
                    )
                }
                /**
                 * Two-way jump: from the top it carries the reader to the settings guide,
                 * from the bottom it turns around and comes back.
                 */
                val fabScope = rememberCoroutineScope()
                val atBottom = listState.isScrollInProgress.not() &&
                    listState.canScrollForward.not()
                val scrollFabLabel = if (atBottom) {
                    localizer.get("main.fab.top", appLanguage, "Back to the top")
                } else {
                    localizer.get("main.fab.bottom", appLanguage, "Go to the bottom")
                }
                SmallFloatingActionButton(
                    onClick = buttonInfoAction(
                        "main.scroll_to_guide",
                        scrollFabLabel
                    ) {
                        fabScope.launch {
                            if (atBottom) {
                                // At the very bottom already: fly straight home to the
                                // top in one smooth motion, no staged hops.
                                listState.animateScrollToItem(0)
                            } else {
                                val lastItem = (listState.layoutInfo.totalItemsCount - 1).coerceAtLeast(0)
                                var target = listState.firstVisibleItemIndex
                                while (target < lastItem && listState.canScrollForward) {
                                    val next = (target + 12).coerceAtMost(lastItem)
                                    listState.animateScrollToItem(next)
                                    if (next == target) break
                                    target = next
                                }
                            }
                        }
                    },
                    // Movable by press-and-hold, like the editor's floating buttons.
                    modifier = Modifier.floatingDrag(),
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ) {
                    Icon(
                        imageVector = if (atBottom) {
                            Icons.Filled.ArrowUpward
                        } else {
                            Icons.Filled.ArrowDownward
                        },
                        contentDescription = if (atBottom) {
                            localizer.get("main.fab.scroll_top", appLanguage, "Scroll to top")
                        } else {
                            localizer.get("main.fab.scroll_bottom", appLanguage, "Scroll to bottom")
                        },
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    ) { innerPadding ->
        // The bar is positioned against the *unpadded* screen, so its lane runs the full
        // height instead of stopping at the content padding. Positioned inside the padded
        // Box it ended at `innerPadding.bottom`, which read as "the thumb stops halfway
        // down the page".
        Box(
            modifier = Modifier
                .fillMaxSize()
                // Any tap anywhere on the main interface cancels the startup `X`/`x`
                // scramble at once (Initial pass so the observer never steals the tap).
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        viewModel.cancelStartupScramble()
                    }
                }
        ) {
        Box(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
        ) {
        LazyColumn(
            state = listState,
            // Trailing room for the scrollbar lane, so no card is covered by it.
            contentPadding = PaddingValues(end = 20.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = SpaceL)
        ) {
            item { Spacer(modifier = Modifier.height(SpaceM)) }

            item { ScreenHeader(
                isCompiling = viewModel.isCompiling,
                actionsVisible = headerActionsVisible,
                onToggleActions = onToggleActions,
                onEditorClick = {
                    if (headerActionLocked) return@ScreenHeader
                    if (viewModel.isCompiling) {
                        showCompilingBlockedToast()
                        return@ScreenHeader
                    }
                    if (!hasStoragePermission(context)) {
                        isStoragePermissionGranted = false
                        showPermissionDialog = true
                        return@ScreenHeader
                    }
                    val path = viewModel.selectedFilePath
                    when {
                        workspaceAvailable -> performHeaderAction(onEditorClick)
                        path.isNullOrBlank() || viewModel.isInternalTemporaryStarter(path.orEmpty()) -> {
                            if (viewModel.ensureAndOpenStarterTemplate()) {
                                Toast.makeText(
                                    context,
                                    localizer?.get(
                                        MainViewModel.TEMPORARY_FILE_NOTICE_KEY,
                                        appLanguage,
                                        MainViewModel.TEMPORARY_FILE_NOTICE
                                    ) ?: MainViewModel.TEMPORARY_FILE_NOTICE,
                                    Toast.LENGTH_LONG
                                ).show()
                                performHeaderAction(onEditorClick)
                            } else {
                                Toast.makeText(
                                    context,
                                    viewModel.selectionError
                                        ?: localizer.get("main.file.template_open_failed", appLanguage, "Could not open the blank Pawn template."),
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                        !File(path.orEmpty()).isFile -> {
                            Toast.makeText(
                                context,
                                localizer.get(
                                    "main.file.missing",
                                    appLanguage,
                                    "The selected Pawn file no longer exists. Browse and select it again."
                                ),
                                Toast.LENGTH_LONG
                            ).show()
                        }
                        else -> performHeaderAction(onEditorClick)
                    }
                },
                onSettingsClick = {
                    if (headerActionLocked) return@ScreenHeader
                    if (viewModel.isCompiling) {
                        showCompilingBlockedToast()
                    } else {
                        performHeaderAction(onSettingsClick)
                    }
                },
                onPocketSampClick = {
                    if (headerActionLocked) return@ScreenHeader
                    if (viewModel.isCompiling) {
                        showCompilingBlockedToast()
                    } else {
                        performHeaderAction {
                            if (!openPocketSamp()) headerActionLocked = false
                        }
                    }
                },
                localizer = localizer,
                appLanguage = appLanguage
            ) }

            if (showCompilingNotice) {
                item {
                    Spacer(modifier = Modifier.height(SpaceS))
                    CompilingBlockedNotice(
                        localizer = localizer,
                        appLanguage = appLanguage,
                        isCompiling = viewModel.isCompiling,
                        onDismiss = { showCompilingNotice = false }
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(SpaceL)) }

            item {
                DarkSectionContainer {
                    CompileActionCard(
                        selectedFileName = viewModel.selectedFilePath?.let { File(it).name },
                        selectedFileSize = viewModel.selectedFilePath?.let { formatFileSize(File(it).length()) },
                        isCompiling = viewModel.isCompiling || viewModel.isPreparingFilesystem,
                        onChangeFileClick = { browseCompileFile() },
                        onCompileClick = {
                            viewModel.selectedFilePath?.let { path ->
                                viewModel.compileFile(
                                    path = path,
                                    isStoragePermissionGranted = isStoragePermissionGranted,
                                    onPermissionRequired = { showPermissionDialog = true }
                                )
                            }
                        },
                        localizer = localizer,
                        appLanguage = appLanguage
                    )
                }
            }

            viewModel.selectionError?.let { error ->
                item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = SpaceS, start = SpaceXS)
                ) {
                    Icon(
                        imageVector = Icons.Filled.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(SpaceXS + 2.dp))
                    Text(
                        text = error,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                }
            }

            viewModel.temporaryFileNotice?.let { _ ->
                item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = SpaceS, start = SpaceXS)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(SpaceXS + 2.dp))
                    Text(
                        // Resolved at render time so a language switch re-renders it
                        // in the new language without an app restart.
                        text = localizer?.get(
                            MainViewModel.TEMPORARY_FILE_NOTICE_KEY,
                            appLanguage,
                            MainViewModel.TEMPORARY_FILE_NOTICE
                        ) ?: MainViewModel.TEMPORARY_FILE_NOTICE,
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                }
            }

            viewModel.filesystemNotice?.let { notice ->
                item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = SpaceS, start = SpaceXS)
                ) {
                    Icon(
                        imageVector = if (viewModel.isPreparingFilesystem) {
                            Icons.Filled.Info
                        } else {
                            Icons.Filled.CheckCircle
                        },
                        contentDescription = null,
                        tint = if (viewModel.isPreparingFilesystem) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(SpaceXS + 2.dp))
                    Text(
                        text = notice,
                        color = if (viewModel.isPreparingFilesystem) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                }
            }

            item { Spacer(modifier = Modifier.height(SpaceXL)) }

            item { CompilerLogsSection(
                outputText = viewModel.consoleVisibleText,
                isPlaceholder = viewModel.isShowingStartupBanner,
                status = deriveStatus(viewModel.isCompiling, viewModel.lastExitCode),
                scrollState = outputScrollState,
                canDownload = !viewModel.isCompiling && viewModel.lastExitCode != null,
                onDownloadClick = {
                    // A finished compile that produced a .amx offers both artefacts:
                    // the log and the compiled archive. A failed compile has no .amx,
                    // so the log save-as picker opens straight away with no dialog.
                    val amxAvailable = !viewModel.isCompiling &&
                        viewModel.archiveableAmxOutput != null &&
                        viewModel.lastExitCode == 0
                    if (amxAvailable) {
                        showDownloadChoiceDialog = true
                    } else {
                        startLogDownload()
                    }
                },
                onCopyClick = {
                    val isEmpty = viewModel.outputText.isEmpty() || viewModel.isShowingStartupBanner
                    if (isEmpty) {
                        Toast.makeText(
                            context,
                            localizer.get("main.output.empty", appLanguage, "Output is empty"),
                            Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        val info = com.rvdjv.pawnmc.apps_data.data_logging._log_export.HeaderInfo(
                            compilerVersion = viewModel.n_compiler_version.label,
                            appVersion = appVersionText(context),
                            sourcePath = viewModel.selectedFilePath,
                            exitCode = viewModel.lastExitCode,
                            durationLabel = latestCompilationTimeLabel(viewModel.outputText),
                            lineCount = viewModel.outputText.lines().size
                        )
                        com.rvdjv.pawnmc.apps_data.data_logging._log_export.copyChunked(
                            context,
                            com.rvdjv.pawnmc.apps_data.data_logging._log_export.buildHeader(info) + viewModel.outputText
                        )
                        Toast.makeText(
                            context,
                            localizer.get("main.output.copied", appLanguage, "Copied to clipboard"),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                },
                localizer = localizer,
                appLanguage = appLanguage
            ) }

            item { Spacer(modifier = Modifier.height(SpaceL)) }

            // The empty space under the compiler output used to be dead room. It now
            // carries the settings guide (SettingsPromo): one row per thing PawnMC can
            // be configured to do, each one opening Settings *at that section* rather
            // than at the top, so the card is a way in rather than an advertisement.
            item {
                DarkSectionContainer {
                    SettingsPromoCard(
                        onEntryClick = { target ->
                            if (!headerActionLocked) {
                                if (viewModel.isCompiling) {
                                    showCompilingBlockedToast()
                                } else {
                                    performHeaderAction { onOpenSettingsTarget(target) }
                                }
                            }
                        },
                        localizer = localizer,
                        appLanguage = appLanguage
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(SpaceL)) }
        }
        }
        // Main-interface scrollbar: floats on the trailing edge of the screen, beside the
        // list. The numbers above and below the thumb are the first and last item it
        // covers, so it reads the same way as the editor's gutter bar. It deliberately
        // clears the Scaffold's inner padding so its lane reaches the bottom edge.
        LazyListScrollbar(
            state = listState,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .padding(end = 2.dp)
        )
        }
    }

    // dialog file browser: no longer the default path - "Browse File" now opens the
    // system picker through Intent.createChooser (see browseCompileFile above). The
    // built-in browser stays available for anything the SAF picker cannot reach.
    if (showFileBrowser) {
        FileBrowserDialog(
            mode = FileBrowserMode.FILE,
            onFileSelected = { path ->
                viewModel.selectFile(path)
                showFileBrowser = false
            },
            onDismiss = { showFileBrowser = false }
        )
    }

    // Save-result picker: with a compiled .amx in hand the download button asks which
    // artefact to keep. "Compiled .amx" opens the folder picker (Save-as in folder
    // form) and reuses the existing archive flow; "Compile log (.log)" opens the
    // log save-as picker.
    if (showDownloadChoiceDialog) {
        AlertDialog(
            onDismissRequest = { showDownloadChoiceDialog = false },
            title = {
                Column {
                    Text(localizer.get("main.download.result.title", appLanguage, "Download compile result"))
                    com.rvdjv.pawnmc.user_interface.common.SectionRule()
                }
            },
            text = {
                Text(
                    localizer.get(
                        "main.download.result.message",
                        appLanguage,
                        "The compile produced a .amx. Choose what you want to save."
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showDownloadChoiceDialog = false
                    archiveCompiledAmx()
                }) { Text(localizer.get("main.download.result.amx", appLanguage, "Compiled .amx")) }
            },
            dismissButton = {
                TextButton(onClick = {
                    showDownloadChoiceDialog = false
                    startLogDownload()
                }) { Text(localizer.get("main.download.result.log", appLanguage, "Compile log (.log)")) }
            }
        )
    }
}

/**
 * Gray used for the temporary drop shadow of the header action buttons.
 *
 * The same value is applied in the light and the dark theme, so the revealed menu reads
 * the same way no matter which theme is active.
 */
private val HeaderActionShadowColor = Color(0xFF9E9E9E)

/** Elevation of the header action shadow while the temporary menu is revealed. */
private val HeaderActionShadowElevation = 4.dp
private val HeaderActionButtonSize = 48.dp
private val HeaderActionIconSize = 24.dp

@Composable
internal fun ScreenHeader(
    onEditorClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onPocketSampClick: () -> Unit,
    actionsVisible: Boolean = false,
    onToggleActions: () -> Unit = {},
    isCompiling: Boolean = false,
    localizer: AppLocalization? = null,
    appLanguage: ContentConfig.AppLanguage = ContentConfig.AppLanguage.EN
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val context = LocalContext.current
            val appIcon = remember(context) {
                SvgAssetPainter(context, "icons/pawnmc-launcher.svg")
            }
            Image(
                painter = appIcon,
                contentDescription = "PawnMC",
                modifier = Modifier.size(32.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text(
                    text = localizer?.get("app.name", appLanguage, "PawnMC") ?: "PawnMC",
                    style = MaterialTheme.typography.titleLarge,
                    color = if (MaterialTheme.colorScheme.background.luminance() < 0.5f) {
                        Color(0xFF81C784)
                    } else {
                        Color(0xFF2E7D32)
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = remember(appLanguage) { randomTagline(localizer, appLanguage) },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            HeaderActionsToggleButton(
                expanded = actionsVisible,
                localizer = localizer,
                appLanguage = appLanguage,
                onToggle = onToggleActions
            )

            if (actionsVisible) {
                Row(
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HeaderActionButton(
                        onClick = onPocketSampClick,
                        enabled = !isCompiling,
                        testTag = "pocketsamp_button",
                        helpId = "main.pocketsamp",
                        helpLabel = localizer?.get("main.header.pocketsamp", appLanguage, "PocketSAMP server") ?: "PocketSAMP server",
                        icon = {
                            Icon(
                                imageVector = _Icons.ShoppingBag,
                                contentDescription = localizer?.get("main.header.pocketsamp", appLanguage, "PocketSAMP server") ?: "PocketSAMP server",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    )

                    HeaderActionButton(
                        onClick = onEditorClick,
                        enabled = !isCompiling,
                        testTag = "xed_button",
                        helpId = "main.open_editor",
                        helpLabel = localizer?.get("main.header.editor", appLanguage, "Editor") ?: "Editor",
                        icon = {
                            Icon(
                                imageVector = Icons.Filled.ContentCut,
                                contentDescription = localizer?.get("main.header.editor", appLanguage, "Editor") ?: "Editor",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    )

                    HeaderActionButton(
                        onClick = onSettingsClick,
                        enabled = !isCompiling,
                        testTag = "settings_button",
                        helpId = "main.open_settings",
                        helpLabel = localizer?.get("main.header.settings", appLanguage, "Settings") ?: "Settings",
                        icon = {
                            Icon(
                                imageVector = Icons.Filled.HourglassTop,
                                contentDescription = localizer?.get("main.header.settings", appLanguage, "Settings") ?: "Settings",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    )
                }
            }
        }
    }
}

/**
 * One entry of the temporary header menu.
 *
 * The button is a plain rounded-rectangle surface, and while the menu is open a gray drop
 * shadow is cast to the left of it so the three buttons read as one band. The shadow is
 * layered in front of an opaque surface, because a transparent background casts nothing.
 */
@Composable
private fun HeaderActionButton(
    onClick: () -> Unit,
    enabled: Boolean,
    testTag: String,
    helpId: String,
    helpLabel: String,
    icon: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .padding(horizontal = 2.dp)
            // Extra room on the left so the gray shadow has somewhere to fall:
            // the band therefore extends from right to left across the three buttons.
            .padding(start = 6.dp)
            .shadow(
                elevation = HeaderActionShadowElevation,
                shape = RoundedCornerShape(14.dp),
                ambientColor = HeaderActionShadowColor,
                spotColor = HeaderActionShadowColor
            )
            .background(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(14.dp)
            )
    ) {
        IconButton(
            onClick = buttonInfoAction(helpId, helpLabel, onClick),
            enabled = enabled,
            modifier = Modifier
                .size(HeaderActionButtonSize)
                .testTag(testTag)
        ) {
            Box(
                modifier = Modifier.size(HeaderActionIconSize),
                contentAlignment = Alignment.Center
            ) {
                icon()
            }
        }
    }
}

/**
 * The three-dot control that shows and hides the header actions.
 *
 * Deliberately rendered without any shadow, so only the revealed menu carries the
 * temporary-state effect.
 */
@Composable
private fun HeaderActionsToggleButton(
    expanded: Boolean,
    localizer: AppLocalization?,
    appLanguage: ContentConfig.AppLanguage,
    onToggle: () -> Unit
) {
    IconButton(
        onClick = buttonInfoAction(
            "main.toggle_actions",
            if (expanded) "Hide menu" else "Show menu",
            onToggle
        ),
        modifier = Modifier
            .size(HeaderActionButtonSize)
            .testTag("header_actions_toggle_button")
    ) {
        Icon(
            imageVector = Icons.Filled.MoreHoriz,
            contentDescription = if (expanded) {
                localizer?.get("main.header.collapse", appLanguage, "Hide menu") ?: "Hide menu"
            } else {
                localizer?.get("main.header.expand", appLanguage, "Show menu") ?: "Show menu"
            },
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(HeaderActionIconSize)
        )
    }
}
@Composable
internal fun CompilingBlockedNotice(
    localizer: AppLocalization,
    appLanguage: ContentConfig.AppLanguage,
    isCompiling: Boolean,
    onDismiss: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SpaceXS)
            .testTag("compiling_blocked_notice"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Filled.Info,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(SpaceXS + 2.dp))
        Text(
            text = localizer.get(
                if (isCompiling) "main.busy.notice" else "main.busy.completed",
                appLanguage,
                if (isCompiling) {
                    "Settings, Xed Editor, and PocketSAMP are temporarily unavailable until compilation is complete."
                } else {
                    "Compilation finished. Settings, Xed Editor, and PocketSAMP are available again."
                }
            ),
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f)
        )
        IconButton(
            onClick = buttonInfoAction("main.dismiss_compile_notice", "Dismiss compilation notice", onDismiss),
            modifier = Modifier.size(32.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = localizer.get(
                    "main.busy.dismiss",
                    appLanguage,
                    "Dismiss compilation notice"
                ),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
@Composable
internal fun CompileActionCard(
    selectedFileName: String?,
    selectedFileSize: String?,
    isCompiling: Boolean,
    onChangeFileClick: () -> Unit,
    onCompileClick: () -> Unit,
    modifier: Modifier = Modifier,
    localizer: AppLocalization? = null,
    appLanguage: ContentConfig.AppLanguage = ContentConfig.AppLanguage.EN
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = CardShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            selectedFileName?.let { name ->
                Text(
                    text = name,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = selectedFileSize ?: (localizer?.get("main.file.unknown_size", appLanguage, "Unknown size") ?: "Unknown size"),
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(SpaceL))

            FilledTonalButton(
                onClick = buttonInfoAction("main.select_file", "Browse File", onChangeFileClick),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(ActionButtonHeight),
                shape = PillShape,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurface
                )
            ) {
                Icon(
                    imageVector = Icons.Filled.Pinch,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(SpaceS))
                Text(localizer?.get("main.file.browse", appLanguage, "Browse File") ?: "Browse File")
            }

            Spacer(modifier = Modifier.height(SpaceS))

            Button(
                onClick = buttonInfoAction("main.compile", "Compile", onCompileClick),
                enabled = selectedFileName != null && !isCompiling,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(ActionButtonHeight),
                shape = PillShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (selectedFileName == null) Color(0xFFFF9800) else MaterialTheme.colorScheme.primary,
                    contentColor = if (selectedFileName == null) Color(0xFF1B1B1B) else MaterialTheme.colorScheme.onPrimary,
                    disabledContainerColor = if (selectedFileName == null) Color(0xFFFF9800) else MaterialTheme.colorScheme.primary.copy(alpha = 0.38f),
                    disabledContentColor = if (selectedFileName == null) Color(0xFF1B1B1B) else MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.38f)
                )
            ) {
                AnimatedContent(targetState = isCompiling, label = "compile_button_state") { compiling ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (compiling) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Bolt,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(SpaceS))
                        Text(
                            text = if (compiling) {
                                localizer?.get("main.compile.compiling", appLanguage, "Compiling..") ?: "Compiling.."
                            } else {
                                localizer?.get("main.compile.action", appLanguage, "Compile") ?: "Compile"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun CompilerLogsSection(
    outputText: String,
    isPlaceholder: Boolean = false,
    status: CompileStatus,
    scrollState: androidx.compose.foundation.ScrollState,
    canDownload: Boolean = false,
    onDownloadClick: () -> Unit = {},
    onCopyClick: () -> Unit,
    localizer: AppLocalization? = null,
    appLanguage: ContentConfig.AppLanguage = ContentConfig.AppLanguage.EN
) {
    Column {
        // The header is overflow-safe on high-DPI screens: the title is capped at two
        // lines with ellipsis, so when the localized label grows too long (e.g. the
        // Russian label 'Rezultat kompilyatsii' at font scale 1.3+) it wraps or clips
        // instead of pushing the actions row and the status chip off screen.
        //
        // A second guard for the same DPI problem: the actions (download/copy chip) are
        // pinned to the end of the row with weight(1f, fill = false) on the title, which
        // means the title collapses BEFORE the actions do. Without that weight the long
        // label at font scale 1.3+ would measure its intrinsic width first and force the
        // actions off the right edge; with it the label always loses width first. The
        // `fill = false` variant keeps the label at its natural width while there is
        // room, so short strings like "Output:" stay one line wide instead of grabbing
        // the full row.
        Column(
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.DirectionsBike,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(SpaceXS + 2.dp))
                Text(
                    text = localizer?.get("main.output.title", appLanguage, "Here is the compiler output:") ?: "Here is the compiler output:",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(modifier = Modifier.width(SpaceXS))
                // All the leftover width is soaked up by the single weight spacer above,
                // so the actions and the status chip sit flush against the trailing edge
                // on wide screens instead of floating at the middle of the row.
                IconButton(
                    onClick = buttonInfoAction("main.download_output", "Download output log", onDownloadClick),
                    enabled = canDownload,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.ArrowDownward,
                        contentDescription = localizer?.get(
                            "main.output.download.action",
                            appLanguage,
                            "Download output log"
                        ) ?: "Download output log",
                        tint = if (canDownload) MaterialTheme.colorScheme.onSurfaceVariant
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
                        modifier = Modifier.size(16.dp)
                    )
                }
                IconButton(
                    onClick = buttonInfoAction("main.copy_output", "Copy output", onCopyClick),
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = _Icons.CopySlash,
                        contentDescription = localizer?.get("main.output.copy_action", appLanguage, "Copy output") ?: "Copy output",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
                // Compile status dot right next to the Copy output action, so status
                // and output share one row in the main interface. The chip is a 40dp
                // touch target with the 8dp dot centred; the negative offset tunes the
                // icon-to-dot gap to ~42-43 px (about 16dp at the 420 dpi emulator).
                StatusChip(
                    status = status,
                    modifier = Modifier
                        .align(Alignment.CenterVertically)
                        .offset(x = (-8).dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(SpaceS))

        DarkSectionContainer {
            OutputPanel(
                outputText = outputText,
                isPlaceholder = isPlaceholder,
                isCompiling = status == CompileStatus.COMPILING,
                scrollState = scrollState
            )
        }
    }
}

@Composable
internal fun StatusChip(
    status: CompileStatus,
    modifier: Modifier = Modifier
) {
    val dotColor = when (status) {
        CompileStatus.IDLE -> status_idle
        // Sky Blue 400 while the compiler is running; the colour swaps to the
        // state colour as soon as the run settles.
        CompileStatus.COMPILING -> Color(0xFF38BDF8)
        CompileStatus.SUCCESS -> status_success
        CompileStatus.ERROR -> status_error
    }
    val context = LocalContext.current

    // The dot is 8dp; wrap it in a 40dp clickable target so the tap is comfortable
    // and it carries a content description for screen readers. Tapping it shows
    // the compile status as a compact toast. The button-info title is the status
    // label itself, so the toast reads IDLE / SUCCESS / FAILED instead of the old
    // generic "Show compile status" (the info toast replaced the status toast).
    Box(
        modifier = modifier
            .size(40.dp)
            .clickable(onClick = buttonInfoAction("main.status_chip", status.label) {
                Toast.makeText(context, status.label, Toast.LENGTH_SHORT).show()
            })
            .semantics { contentDescription = status.label },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(color = dotColor, shape = CircleShape)
        )
    }
}

@Composable
internal fun OutputPanel(
    outputText: String,
    isPlaceholder: Boolean = false,
    isCompiling: Boolean,
    scrollState: androidx.compose.foundation.ScrollState
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = OutputPanelHeight, max = OutputPanelHeight),
        shape = CardShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            AnimatedVisibility(visible = isCompiling) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                )
            }

            // The output text and its scrollbar share a Box: the bar floats over the
            // trailing padding, so the log keeps the whole width and the thumb still has
            // a lane of its own. Its two numbers are the first and last line the thumb
            // covers, the same reading the Xed gutter bar gives.
            Box(modifier = Modifier.fillMaxSize()) {
                Text(
                    text = explainHighlightedText(outputText),
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall,
                    // Default log body text. The washed-grey variant colour barely
                    // registered on the light paper container; the console ink the
                    // PocketSAMP log uses keeps every line legible there.
                    color = outputLogColor(),
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                        .padding(SpaceM)
                        .padding(end = 24.dp)
                )
                OverlayScrollbar(
                    state = scrollState,
                    unitCount = lineCountOf(outputText)
                )
            }
        }
    }
}

/**
 * Colour of the `<<error>>` / `<<warning>>` / `<<fatal error>>` marker in compiler output.
 *
 * The `0xFFF0F070` value comes straight from the palette the workspace panel and the
 * main-screen output panel both reference, so the two interfaces agree on the exact
 * shade. The leading `FF` is required: Compose packs colours as ARGB, and an
 * `0xFFF070` literal carries a zero alpha, which rendered the marker invisible.
 */
val ExplainMarkerColor = Color(0xFFF0F070)

// The brackets are escaped so they are literals, not a character class - an
// unescaped `[...]` matched every single letter of the marker alphabet.
// `<<...>>` is the marker the compiler layer writes now; the `[...]` alternative still
// matches a hint printed by an older build, so an old log or a log pasted from an older
// version keeps its colour. Only the severity words count: an `<<` and `>>` that a
// message happens to print itself must never swallow the text between them.
private val EXPLAIN_MARKER_REGEX =
    Regex("""<<(?:fatal error|error|warning|cause)>>|\[[a-z]+\]""", RegexOption.IGNORE_CASE)

/**
 * Gold a filled `%d` / `%ld` / `%s` value of an explanation is painted with on [dark].
 *
 * One definition for every surface that prints a compiler hint, so the same value cannot
 * shift hue between the main-screen output, the workspace panel and the editor tips.
 */
internal fun explainPlaceholderColor(dark: Boolean): Color =
    Color(if (dark) Explainer.Gold.ON_DARK else Explainer.Gold.ON_LIGHT)

/**
 * Splits [outputText] into plain runs and `<<error>>` / `<<warning>>` / `<<fatal error>>`
 * markers (plus an older `[cause]`-style marker, still recognised).
 *
 * Returned pairs carry the text and whether that text is a marker; interfaces render
 * the marker runs in [ExplainMarkerColor] (bright and important), and everything else
 * in the panel's normal colour. A blank input collapses to one non-marker run so a
 * caller never has to special-case the placeholder.
 */
internal fun splitExplainMarkers(outputText: String): List<Pair<String, Boolean>> {
    if (outputText.isBlank()) return listOf(outputText to false)
    val matches = EXPLAIN_MARKER_REGEX.findAll(outputText).toList()
    if (matches.isEmpty()) return listOf(outputText to false)
    val runs = mutableListOf<Pair<String, Boolean>>()
    var cursor = 0
    for (match in matches) {
        if (match.range.first > cursor) {
            runs += outputText.substring(cursor, match.range.first) to false
        }
        runs += outputText.substring(match.range) to true
        cursor = match.range.last + 1
    }
    if (cursor < outputText.length) {
        runs += outputText.substring(cursor) to false
    }
    return runs
}

/**
 * Splits [text] into plain runs and the filled values [Explainer] wrapped in
 * [Explainer.PLACEHOLDER_OPEN_TEXT] / [Explainer.PLACEHOLDER_CLOSE_TEXT].
 *
 * A run marked `true` is the value between the brackets, not the text with them; the
 * caller paints it and puts the brackets back in its own style. An unterminated opening
 * bracket is kept as plain text rather than swallowing the rest of the line.
 */
internal fun splitPlaceholderValues(text: String): List<Pair<String, Boolean>> {
    val open = Explainer.PLACEHOLDER_OPEN_TEXT
    val close = Explainer.PLACEHOLDER_CLOSE_TEXT
    if (text.isEmpty() || !text.contains(open)) return listOf(text to false)
    val runs = mutableListOf<Pair<String, Boolean>>()
    var cursor = 0
    while (cursor < text.length) {
        val start = text.indexOf(open, cursor)
        if (start < 0) {
            runs += text.substring(cursor) to false
            break
        }
        val end = text.indexOf(close, start + open.length)
        if (end < 0) {
            runs += text.substring(cursor) to false
            break
        }
        if (start > cursor) runs += text.substring(cursor, start) to false
        runs += text.substring(start + open.length, end) to true
        cursor = end + close.length
    }
    return if (runs.isEmpty()) listOf(text to false) else runs
}

/**
 * `(12)` of a line origin, but never the `(...)` inside a file name: [splitLineNumber]
 * rejects a bracket whose tail still carries a path separator or whose own path part
 * already holds a bracket, so `foo(bar).pwn` and `mod(x)/a.pwn` stay untouched.
 */
private val LINE_NUMBER_REGEX = Regex("""\(\s*(\d{1,6})\s*\)""")

/**
 * Splits the origin of a compiler line - `/path/file.pwn(12) : error 017: ...` - into
 * plain runs and the `12`, which is painted gold like the filled placeholders.
 *
 * The number is what the user has to jump to, so it gets the same treatment as the
 * argument number of an explanation. Only a bracket that is not part of a path is
 * taken: `foo(bar).pwn` and the numeric tail of a folder name are file data, not a
 * line number, and an over-eager match would paint part of the file name gold.
 */
internal fun splitLineNumber(text: String): List<Pair<String, Boolean>> {
    val match = LINE_NUMBER_REGEX.find(text) ?: return listOf(text to false)
    val number = match.groups[1]!!
    val pathBefore = text.take(match.range.first)
    val after = text.drop(match.range.last + 1)
    if (after.any { it == '/' || it == '\\' }) return listOf(text to false)
    if (pathBefore.substringAfterLast('/').substringAfterLast('\\').contains('(')) {
        return listOf(text to false)
    }
    val runs = mutableListOf<Pair<String, Boolean>>()
    if (match.range.first > 0) runs += pathBefore to false
    runs += "(" to false
    runs += number.value to true
    runs += ")" to false
    if (after.isNotEmpty()) runs += after to false
    return runs
}

/**
 * Builds an [AnnotatedString] of [outputText] with every `<<error>>` / `<<warning>>` /
 * `<<fatal error>>` marker painted in [ExplainMarkerColor] and bold, every filled
 * `%d` / `%ld` / `%s` value in gold and bold, and the `(12)` line number of a log line
 * in the same gold, so the hint, the value and the line it points at all stand out from
 * the raw compiler output around them.
 *
 * [darkCanvas] picks the gold: the bright one reads on a dark surface, while the
 * deeper one is the only one that keeps its contrast on a white one. Both output panels
 * (main screen and workspace) paint the same way, so a line reads identically in either.
 */
@Composable
internal fun explainHighlightedText(
    outputText: String,
    darkCanvas: Boolean = isDarkSurface(),
): AnnotatedString {
    val markerColor = ExplainMarkerColor
    val gold = explainPlaceholderColor(darkCanvas)
    // Display layer only: hide the `/storage/emulated/0` prefix so compiler
    // paths read shorter (`/Download/...`). The raw output text the jump parser
    // and log export read keeps the full path untouched.
    val displayText = OutputDisplay.simplifyOutput(outputText)
    return buildAnnotatedString {
        // The Inspector's `@error:` / `@path:` / `@suggestion:` lines are painted orange so
        // their findings read apart from the raw compiler output around them. Every
        // output surface (main panel, Developer Portal, Workspace panel) goes through
        // this function, so the three panels agree on the colour.
        val lines = displayText.split('\n')
        lines.forEachIndexed { index, line ->
            if (isInspectorMarkerLine(line)) {
                pushStyle(SpanStyle(color = InspectorMarkerColor, fontWeight = FontWeight.Bold))
                append(line)
                pop()
                if (index < lines.lastIndex) append('\n')
                return@forEachIndexed
            }
            for ((chunk, isMarker) in splitExplainMarkers(line)) {
                if (isMarker) {
                    pushStyle(SpanStyle(color = markerColor, fontWeight = FontWeight.Bold))
                    append(chunk)
                    pop()
                    continue
                }
                for ((text, isValue) in splitPlaceholderValues(chunk)) {
                    if (isValue) {
                        // The brackets are re-inserted on purpose: while the value is bold and
                        // the sentence around it is not, the brackets land in the regular font
                        // and are drawn grey from the base colour. Those two thin grey tips are
                        // enough for the eye to find a gold value, and the text stays a plain
                        // `String` in every state - copy, download and the editor buffer included.
                        pushStyle(SpanStyle(color = gold, fontWeight = FontWeight.Bold))
                        append(Explainer.PLACEHOLDER_OPEN_TEXT)
                        append(text)
                        append(Explainer.PLACEHOLDER_CLOSE_TEXT)
                        pop()
                    } else {
                        for ((piece, isLineNumber) in splitLineNumber(text)) {
                            if (isLineNumber) {
                                pushStyle(SpanStyle(color = gold, fontWeight = FontWeight.Bold))
                                append(piece)
                                pop()
                            } else {
                                append(piece)
                            }
                        }
                    }
                }
            }
            if (index < lines.lastIndex) append('\n')
        }
    }
}

/** Orange used for the Inspector's `@error:` / `@path:` / `@suggestion:` lines. */
internal val InspectorMarkerColor = Color(0xFFFB923C)

/**
 * True when [line] is one of the Inspector's findings (see `Inspector.kt`).
 *
 * The prefix is matched after leading whitespace so an indented line still counts.
 * Pure text check, kept out of the composable so a unit test can pin it for every
 * surface that renders compiler output.
 */
internal fun isInspectorMarkerLine(line: String): Boolean {
    val trimmed = line.trimStart()
    return trimmed.startsWith("@error:") ||
        trimmed.startsWith("@path:") ||
        trimmed.startsWith("@suggestion:")
}

/** True when the current app surface is dark enough for the bright gold. */
@Composable
internal fun isDarkSurface(): Boolean =
    // The main-screen section containers are the one exception: in the light
    // theme they render on light paper (#E6E5E3) while keeping the dark scheme
    // object, so the gold tuned for dark canvases would wash out there. The
    // pairing is the giveaway: the container pairs a dark surface value with a
    // near-black ink, a combination no real dark theme has (dark themes pair a
    // dark surface with a light cream/grey ink).
    MaterialTheme.colorScheme.surface.luminance() < 0.5f &&
        MaterialTheme.colorScheme.onSurface.luminance() < 0.5f

/**
 * Colour of the default compiler-output body text.
 *
 * On a real dark canvas it stays the dark theme's variant grey, untouched. On
 * the light theme's paper container it switches to the near-black console ink
 * PocketSAMP's log uses, so the default log stops looking faint there.
 */
@Composable
internal fun outputLogColor(): Color =
    if (isDarkSurface()) MaterialTheme.colorScheme.onSurfaceVariant
    else MaterialTheme.colorScheme.onSurface
