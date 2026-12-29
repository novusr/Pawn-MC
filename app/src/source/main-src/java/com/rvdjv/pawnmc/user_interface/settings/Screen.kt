package com.rvdjv.pawnmc.user_interface.settings
import com.rvdjv.pawnmc.apps_data.data_logging.PawnMcFault

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.rvdjv.pawnmc.apps_data.data_config.AppLocalization
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Webhook
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumTopAppBar
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.FabPosition
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Slider
import kotlin.math.roundToInt
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.rvdjv.pawnmc.apps_data.data_config.ContentConfig
import com.rvdjv.pawnmc.apps_data.data_update.UpdateManager
import com.rvdjv.pawnmc.apps_data.data_update.UpdateStatus
import com.rvdjv.pawnmc.user_interface.main.SettingsTarget
import com.rvdjv.pawnmc.user_interface.editor.workspace.BuiltInFolderBrowser
import com.rvdjv.pawnmc.user_interface.editor.workspace.FolderPickerSourceDialog
import com.rvdjv.pawnmc.user_interface.editor.workspace.IncludePathInfoDialog
import com.rvdjv.pawnmc.user_interface.editor.workspace.buildFolderPickerIntentAt
import com.rvdjv.pawnmc.user_interface.editor.workspace.resolveTreeToFile
import com.rvdjv.pawnmc.user_interface.common.ScrollStateVerticalScrollbar
import com.rvdjv.pawnmc.user_interface.common.floatingDrag
import com.rvdjv.pawnmc.user_interface.common.lineCountOf
import com.rvdjv.pawnmc.user_interface.common.Button.buttonInfoAction
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val UPDATE_STATUS_FALLBACKS = mapOf(
    "settings.updates.checking" to "Checking for updates...",
    "settings.updates.checking.short" to "Checking...",
    "settings.updates.latest" to "You're on the latest version",
    "settings.updates.unable" to "Unable to check for updates",
    "settings.updates.no_package" to "Update available, but no compatible package is attached",
    "settings.updates.prepare_failed" to "Unable to prepare update",
    "settings.updates.prepare_reinstall_failed" to "Unable to prepare reinstall",
    "settings.updates.failed" to "Update failed: {error}",
    "settings.updates.reinstall_failed" to "Reinstall failed: {error}",
    "settings.updates.available" to "Update available: {version} ({package})",
    "settings.updates.force_ready" to "Force reinstall ready: {version} ({package})",
)

private const val FAB_SCROLL_STEP_PX = 900
private const val FAB_SCROLL_STEP_DURATION_MS = 260

private val THANK_YOU_ID_LINES = listOf(
    "Selamat datang di repositori resmi PawnMC.",
    "Di sini adalah tempat di mana PawnMC beroperasi, dan kami sangat menyambut kedatangan Anda dengan penuh rasa syukur.",
    "PawnMC adalah aplikasi Android yang secara khusus dibuat untuk mempermudah dan mempercepat proses pengembangan Anda sebagai developer Android.",
    "Kami juga ingin mengucapkan terima kasih yang sebesar-besarnya kepada para tester yang telah meluangkan waktu, tenaga, dan masukan berharga untuk membantu meningkatkan kualitas aplikasi ini.",
    "Apresiasi kami juga ditujukan kepada seluruh pengguna PawnMC yang telah mempercayai, menggunakan, dan mendukung perkembangan aplikasi ini dari waktu ke waktu.",
    "Semoga PawnMC terus bermanfaat, berkembang, dan menjadi tools yang membantu Anda dalam membuat proyek Pawn dengan lebih efisien.",
    "Discord Kami: https://discord.gg/2YqkmDvTch"
)

private val THANK_YOU_EN_LINES = listOf(
    "Welcome to the official PawnMC repository.",
    "This is the place where PawnMC operates, and we warmly welcome you with great appreciation.",
    "PawnMC is an Android application specifically designed to make your work as an Android developer easier, faster, and more efficient.",
    "We would also like to express our sincere gratitude to all testers who have given their time, feedback, and support to help improve the quality of this app.",
    "Our appreciation also goes to all PawnMC users who have trusted, used, and supported this application throughout its development.",
    "We hope PawnMC will continue to be useful, grow further, and become a valuable tool for your Pawn development workflow.",
    "Official Community: https://discord.gg/2YqkmDvTch"
)

private val URL_REGEX = Regex("https?://\\S+")

@Composable
private fun ThankYouLine(line: String) {
    val uriHandler = LocalUriHandler.current
    val linkColor = MaterialTheme.colorScheme.primary

    // `ClickableText` is deprecated: a click on a URL is an interaction with the link
    // itself, not with a character offset. `LinkAnnotation.Url` carries both the target
    // and the click handler, so no offset-to-annotation lookup is needed any more.
    val annotated = remember(line, linkColor, uriHandler) {
        buildAnnotatedString {
            var last = 0
            URL_REGEX.findAll(line).forEach { match ->
                append(line.substring(last, match.range.first))
                withLink(
                    LinkAnnotation.Url(
                        url = match.value,
                        styles = TextLinkStyles(
                            style = SpanStyle(
                                color = linkColor,
                                textDecoration = TextDecoration.Underline,
                            ),
                        ),
                        linkInteractionListener = { link ->
                            val url = (link as? LinkAnnotation.Url)?.url
                            if (url != null) runCatching { uriHandler.openUri(url) }
                        },
                    ),
                ) {
                    append(match.value)
                }
                last = match.range.last + 1
            }
            if (last < line.length) append(line.substring(last))
        }
    }

    // A plain `Text` renders the annotated string and, because the span carries a
    // `LinkAnnotation`, taps reach the listener above without any extra plumbing.
    Text(
        text = annotated,
        style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
        modifier = Modifier.fillMaxWidth(),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onNavigateBack: () -> Unit,
    onRestartRequested: () -> Unit,
    /** Section the screen should scroll to on open, or `null` for the top. */
    focusTarget: SettingsTarget? = null
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val settingsScrollState = rememberScrollState()

    // Shared across screens so the localisation asset is read and parsed only once
    // per process; the main screen also warms it up in the background.
    val localizer = remember(context) { AppLocalization.shared(context) }
    val appLanguage = viewModel.n_app_language
    fun t(key: String, fallback: String): String = localizer.get(key, appLanguage, fallback)
    fun t(key: String, fallback: String, args: Map<String, String>): String =
        formatLocalized(t(key, fallback), args)

    // Section offsets, filled during layout; the deep link runs afterwards.
    val sectionOffsets = remember { mutableMapOf<SettingsTarget, Int>() }

    // Custom flags are debounced in the view model while typing; commit any pending value
    // when the screen leaves composition or the app is paused so it is never lost.
    DisposableEffect(Unit) {
        onDispose { viewModel.flushCustomFlags() }
    }

    LaunchedEffect(focusTarget, sectionOffsets.size) {
        val section = focusTarget?.sectionKey ?: return@LaunchedEffect
        val top = sectionOffsets[section] ?: return@LaunchedEffect
        val offset = (top - with(density) { 96.dp.roundToPx() }).coerceAtLeast(0)
        settingsScrollState.scrollTo(offset.coerceAtMost(settingsScrollState.maxValue))
    }
    val updateManager = remember { UpdateManager(context) }
    val lifecycleOwner = LocalLifecycleOwner.current
    var showVersionDialog by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    // Set when a new language is picked or a theme swap needs a safe recreate; a
    // LaunchedEffect performs the recreate so the composable call site stays
    // outside the click lambda.
    var recreateAfterLanguageChange by remember { mutableStateOf(false) }
    LaunchedEffect(recreateAfterLanguageChange) {
        if (recreateAfterLanguageChange) {
            recreateAfterLanguageChange = false
            (context as? Activity)?.recreate()
        }
    }
    var showEditorBackgroundDialog by remember { mutableStateOf(false) }
    var showAutoCloseDialog by remember { mutableStateOf(false) }
    var showRestartDialog by remember { mutableStateOf(false) }
    var showManualRestartDialog by remember { mutableStateOf(false) }
    var editingIncludePathIndex by remember { mutableStateOf<Int?>(null) }
    var addingIncludePath by remember { mutableStateOf(false) }
    // Include-path interaction: tapping a stored path opens the info dialog, which then
    // offers the picker; the picker itself is ACTION_OPEN_DOCUMENT_TREE wrapped in
    // Intent.createChooser, so installed managers answer it directly.
    var infoIncludePath by remember { mutableStateOf<String?>(null) }
    var pendingIncludeStartDirectory by remember { mutableStateOf<File?>(null) }
    var showBuiltInIncludeBrowser by remember { mutableStateOf(false) }
    var showIncludeSourceDialog by remember { mutableStateOf(false) }
    var pendingVersion by remember { mutableStateOf<ContentConfig.CompilerVersion?>(null) }
    // Set when the Forced/Auto toggle changed instead of the version; the same
    // restart dialog is shown so the user can pick Restart Now or Later rather than
    // the app restarting on its own.
    var pendingForcedMode by remember { mutableStateOf<Boolean?>(null) }
    val updateStatusKey = viewModel.n_update_status_key
    val updateStatusArgs = viewModel.n_update_status_args
    val updateStatus = formatLocalized(
        t(updateStatusKey, UPDATE_STATUS_FALLBACKS[updateStatusKey] ?: updateStatusKey),
        updateStatusArgs
    )
    var updateReady by remember { mutableStateOf(false) }
    var isCheckingUpdates by remember { mutableStateOf(false) }
    var downloadedApk by remember { mutableStateOf<java.io.File?>(null) }
    var lastReleaseInfo by remember { mutableStateOf<String?>(null) }
    var releaseNotesMarkdown by remember { mutableStateOf("") }
    var showReleaseNotesDialog by remember { mutableStateOf(false) }
    var pendingReleaseVersion by remember { mutableStateOf<String?>(null) }
    var pendingInstallAfterPermission by remember { mutableStateOf(false) }

    var appVersion by remember { mutableStateOf("") }
    val coroutineScope = rememberCoroutineScope()
    var updateCheckOnResume by remember { mutableStateOf(false) }
    // When set, the next update check ignores the version comparison entirely and
    // downloads whatever the latest release publishes - the force-reinstall path.
    var forceReinstall by remember { mutableStateOf(false) }
    val installLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        if (pendingInstallAfterPermission) {
            pendingInstallAfterPermission = false
            if (updateManager.canRequestUnknownSources()) {
                coroutineScope.launch {
                    runCatching {
                        val packageFile = downloadedApk ?: return@launch
                        val installedApk = withContext(Dispatchers.IO) {
                            updateManager.extractUpdateApk(packageFile)
                        }
                        installLauncher.launch(updateManager.buildInstallIntent(installedApk))
                    }.onFailure { error ->
                        if (error is kotlinx.coroutines.CancellationException) throw error
                        val detail = error.localizedMessage
                        if (detail != null) {
                            viewModel.setUpdateStatus(
                                "settings.updates.failed",
                                mapOf("error" to detail)
                            )
                        } else {
                            viewModel.setUpdateStatus("settings.updates.prepare_failed")
                        }
                        updateReady = false
                    }
                }
            } else {
                updateCheckOnResume = false
                Toast.makeText(
                    context,
                    t("settings.updates.permission_denied", "Install permission was not granted"),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    /*
     * Declared before the resume observer so the observer can call it directly:
     * the observer must never reference a variable that is not initialised yet, and
     * the update state itself (`State<T>`) cannot be written back to.
     */
    val refreshUpdateStatus: () -> Unit = refresh@{
        if (isCheckingUpdates) return@refresh

        coroutineScope.launch {
            isCheckingUpdates = true
            viewModel.setUpdateStatus("settings.updates.checking")

            try {
                val result = withContext(Dispatchers.IO) {
                    updateManager.checkForUpdate(forceDownload = forceReinstall)
                }
                val status = result.status

                if (status == UpdateStatus.UPDATE_AVAILABLE) {
                    val latestVersion = result.latestVersion
                    val release = result.release
                    val downloaded = if (release != null) {
                        withContext(Dispatchers.IO) { updateManager.downloadLatestApk(release) }
                    } else null

                    if (release != null && downloaded == null) {
                        throw PawnMcFault("No compatible Android package exists in the latest release.")
                    }
                    val hasValidApk = downloaded != null && downloaded.isFile && downloaded.length() > 0L
                    val packageKey = if (updateManager.isNougatBuild()) {
                        "settings.updates.package.nougat"
                    } else {
                        "settings.updates.package.newer"
                    }
                    val versionLabel = latestVersion ?: t("settings.updates.unknown_version", "unknown")
                    val packageLabel = t(
                        packageKey,
                        if (updateManager.isNougatBuild()) "Nougat (Android 7/8)" else "Newer (Android 8-15)"
                    )
                    if (hasValidApk) {
                        val statusKey = if (forceReinstall) {
                            "settings.updates.force_ready"
                        } else {
                            "settings.updates.available"
                        }
                        viewModel.setUpdateStatus(
                            statusKey,
                            mapOf("version" to versionLabel, "package" to packageLabel)
                        )
                    } else {
                        viewModel.setUpdateStatus("settings.updates.no_package")
                    }
                    lastReleaseInfo = release?.releaseUrl
                    releaseNotesMarkdown = release?.bodyMarkdown.orEmpty().ifBlank {
                        t("settings.updates.no_release_notes", "No release notes provided.")
                    }
                    pendingReleaseVersion = latestVersion
                    downloadedApk = downloaded
                    updateReady = hasValidApk
                    if (!hasValidApk) {
                        releaseNotesMarkdown = ""
                    }
                } else if (status == UpdateStatus.UP_TO_DATE && !forceReinstall) {
                    // Only the normal (non-forced) path reports "up to date"; a
                    // forced run can never land here because the comparison is
                    // skipped, but the guard keeps a stale flag honest anyway.
                    viewModel.setUpdateStatus("settings.updates.latest")
                    lastReleaseInfo = result.release?.releaseUrl
                    releaseNotesMarkdown = ""
                    pendingReleaseVersion = null
                    downloadedApk = null
                    updateReady = false
                } else {
                    viewModel.setUpdateStatus("settings.updates.unable")
                    releaseNotesMarkdown = ""
                    pendingReleaseVersion = null
                    downloadedApk = null
                    updateReady = false
                }
            } catch (error: Exception) {
                if (error is kotlinx.coroutines.CancellationException) throw error
                val detail = error.localizedMessage
                if (detail != null) {
                    viewModel.setUpdateStatus("settings.updates.failed", mapOf("error" to detail))
                } else {
                    viewModel.setUpdateStatus("settings.updates.unable")
                }
                downloadedApk = null
                pendingReleaseVersion = null
                updateReady = false
            } finally {
                isCheckingUpdates = false
                // The forced intent is one-shot: after this pass the flag is
                // cleared so the next ordinary check behaves like the primary
                // update button again.
                forceReinstall = false
            }
        }
        Unit
    }

    /*
     * Retry the update check when the screen comes back from the unknown-sources
     * setting; the flag is only set by the install path above.
     */
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && updateCheckOnResume) {
                updateCheckOnResume = false
                refreshUpdateStatus()
            }
            if (event == Lifecycle.Event.ON_STOP) {
                viewModel.flushCustomFlags()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // loadinfo version
    LaunchedEffect(Unit) {
        try {
            val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            appVersion = "v${packageInfo.versionName}"
        } catch (_: PackageManager.NameNotFoundException) {
            appVersion = "v1.0.0"
        }

        refreshUpdateStatus()
    }
    val includeFolderPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val pickedUri = result.data?.data
        val editingIndex = editingIncludePathIndex
        val isAdding = addingIncludePath
        editingIncludePathIndex = null
        addingIncludePath = false
        if (result.resultCode != Activity.RESULT_OK || pickedUri == null) return@rememberLauncherForActivityResult

        val resultFlags = result.data?.flags ?: 0
        if (resultFlags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    pickedUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }
        if (resultFlags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION != 0) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    pickedUri,
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
        }
        coroutineScope.launch {
            val folder = resolveTreeToFile(context, pickedUri)
            val accepted = when {
                folder == null -> false
                editingIndex != null -> viewModel.updateIncludePathAt(editingIndex, folder.absolutePath)
                isAdding -> viewModel.addIncludePath(folder.absolutePath)
                else -> false
            }
            if (!accepted) {
                Toast.makeText(
                    context,
                    localizer.get("settings.include.rejected", appLanguage, "Folder unavailable, already added, or not on local storage"),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    /**
     * Queues which include entry the next pick belongs to and opens [startDirectory].
     *
     * A picked folder only replaces an entry when [index] is given; otherwise it is a new
     * entry. [startDirectory] is the folder the picker should show first - for a stored
     * path that is the path itself, so the user lands where they expected.
     */
    fun launchIncludeFolderPicker(index: Int?, startDirectory: File?) {
        editingIncludePathIndex = index
        addingIncludePath = index == null
        pendingIncludeStartDirectory = startDirectory
        viewModel.clearIncludePathExtensionNotice()
        // Same source dialog as the workspace folder pick: a folder chooser has no
        // third-party entries on most devices, so the built-in browser is offered too.
        showIncludeSourceDialog = true
    }

    if (showIncludeSourceDialog) {
        FolderPickerSourceDialog(
            localizer = localizer,
            language = appLanguage,
            title = t("settings.include.add_source", "Add include folder with"),
            onSystemPicker = {
                includeFolderPickerLauncher.launch(
                    Intent.createChooser(
                        buildFolderPickerIntentAt(pendingIncludeStartDirectory),
                        null
                    )
                )
            },
            onBuiltInPicker = { showBuiltInIncludeBrowser = true },
            onDismiss = { showIncludeSourceDialog = false }
        )
    }

    fun openIncludeFolderPicker(index: Int? = null, startDirectory: File? = null) {
        pendingIncludeStartDirectory = startDirectory
        launchIncludeFolderPicker(index, startDirectory)
    }

    // Safety net for paths that vanished while the app was running (e.g. the SD card was
    // ejected). MainActivity already prunes on startup; this keeps the visible list honest
    // if a removable volume disappears later.
    LaunchedEffect(Unit) {
        val removed = viewModel.pruneMissingIncludePaths()
        if (removed > 0) {
            Toast.makeText(
                context,
                localizer.get("settings.include.pruned", appLanguage, "Include paths that no longer exist were removed"),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val generalTitle = localizer.get("settings.general", appLanguage, "General")
    val languageTitle = localizer.get("settings.language", appLanguage, "Language")
    val themeTitle = localizer.get("settings.theme", appLanguage, "Theme")
    val compilerTitle = localizer.get("settings.compiler.version", appLanguage, "Compiler Version")

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())

    // scaffold
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        // Bottom-start, matching the main interface: keeps the affordance clear of the
        // trailing edge where the floating tool stacks live.
        floatingActionButtonPosition = FabPosition.Start,
        floatingActionButton = {
            // Same cursor the main interface has: one tap at the top of a settings list
            // several pages long carries the reader to the bottom, and once the bottom
            // is reached it turns around and carries them back to the top.
            val fabScope = rememberCoroutineScope()
            val atBottom = settingsScrollState.isScrollInProgress.not() &&
                settingsScrollState.canScrollForward.not()
            val fabLabel = if (atBottom) {
                t("settings.fab.top", "Back to the top")
            } else {
                t("settings.fab.bottom", "Go to the bottom")
            }
            SmallFloatingActionButton(
                onClick = buttonInfoAction(
                    "settings.scroll",
                    fabLabel
                ) {
                    fabScope.launch {
                        if (atBottom) {
                            // Already resting at the very bottom: the trip home is
                            // one smooth direct flight, no staged hops needed.
                            settingsScrollState.animateScrollTo(0)
                        } else {
                            while (settingsScrollState.value < settingsScrollState.maxValue) {
                                val next = (settingsScrollState.value + FAB_SCROLL_STEP_PX)
                                    .coerceAtMost(settingsScrollState.maxValue)
                                settingsScrollState.animateScrollTo(
                                    next,
                                    animationSpec = tween(durationMillis = FAB_SCROLL_STEP_DURATION_MS)
                                )
                                if (next == settingsScrollState.value) break
                            }
                        }
                    }
                },
                // Movable by press-and-hold: the same gesture the main screen's fast
                // scroll FAB carries, copied from the editor's floating buttons.
                modifier = Modifier.floatingDrag(),
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            ) {
                if (atBottom) {
                    Icon(
                        imageVector = Icons.Filled.ArrowUpward,
                        contentDescription = fabLabel,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(24.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.ArrowDownward,
                        contentDescription = fabLabel,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        },
        topBar = {
            MediumTopAppBar(
                title = { Text(localizer.get("settings.title", appLanguage, "Settings")) },
                navigationIcon = {
                    IconButton(
                        onClick = buttonInfoAction("navigation.back", localizer.get("settings.back", appLanguage, "Back"), onNavigateBack)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = localizer.get("settings.back", appLanguage, "Back")
                        )
                    }
                },
                colors = TopAppBarDefaults.mediumTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                    navigationIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                scrollBehavior = scrollBehavior
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        // The content stays in the Scaffold body; the scrollbar overlays its trailing edge,
        // so the list keeps its full width and the bar still has a lane of its own (the
        // extra end padding above reserves that lane). The bar is the *last* child so it
        // paints on top of the scrolling column instead of under it.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(settingsScrollState)
                .padding(start = 16.dp, end = 30.dp, bottom = 32.dp)
        ) {
            SectionIntro(
                text = localizer.get(
                    "settings.general.desc",
                    appLanguage,
                    "Core preferences applied across the whole app: interface language, colour theme, and which compiler is used to build your scripts."
                )
            )

            CategoryHeader(
                text = generalTitle,
                modifier = Modifier.sectionOffset(sectionOffsets, SettingsTarget.General)
            )
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column {
                    NavigationRow(
                        title = languageTitle,
                        helpId = "settings.language",
                        subtitle = localizer.get(
                            "settings.language.option.${viewModel.n_app_language.value}.label",
                            appLanguage,
                            viewModel.n_app_language.label
                        ),
                        description = localizer.get(
                            "settings.language.desc",
                            appLanguage,
                            "Language used for every piece of interface text, including compiler messages and settings descriptions."
                        ),
                        onClick = { showLanguageDialog = true },
                        language = appLanguage
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        thickness = 1.2.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )

                    CompilerVersionRow(
                        title = compilerTitle,
                        helpId = "settings.compiler.version",
                        version = localizer.get(
                            "settings.compiler.version.${viewModel.n_compiler_version.value.filter(Char::isDigit)}.label",
                            appLanguage,
                            viewModel.n_compiler_version.label
                        ),
                        forced = viewModel.n_forced_compiler_mode,
                        description = localizer.get(
                            "settings.compiler.version.desc",
                            appLanguage,
                            "Chooses which pawncc release performs the compilation. Switching versions reloads the compiler library, so the app has to restart once the change is applied."
                        ),
                        forcedDescription = localizer.get(
                            "settings.compiler.forced.desc",
                            appLanguage,
                            "When forced, the version picked above is always used. When automatic, a compiler sitting next to the file you are editing is preferred whenever its version matches."
                        ),
                        onToggleForced = {
                            viewModel.updateForcedCompilerMode(it)
                            // Forced/Auto changes how the next compile picks its
                            // version. Ask first with the same Restart/Later dialog
                            // used for a version switch instead of restarting the
                            // app behind the user's back.
                            pendingVersion = null
                            pendingForcedMode = it
                            showRestartDialog = true
                        },
                        onClick = { showVersionDialog = true },
                        language = appLanguage,
                        localizer = localizer
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        thickness = 1.2.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )

                    NavigationRow(
                        title = themeTitle,
                        helpId = "settings.theme",
                        subtitle = localizer.get(
                            "settings.theme.option.${viewModel.n_app_theme.value}.label",
                            appLanguage,
                            viewModel.n_app_theme.label
                        ),
                        description = localizer.get(
                            "settings.theme.desc",
                            appLanguage,
                            "Controls whether the app follows the system theme, or is pinned to light or dark. This choice also drives the Xed editor background."
                        ),
                        onClick = { showThemeDialog = true },
                        language = appLanguage
                    )
                }
            }

            CategoryHeader(
                text = localizer.get("settings.editor", appLanguage, "PawnMC Editor"),
                modifier = Modifier.sectionOffset(sectionOffsets, SettingsTarget.EditorAppearance)
            )
            SectionIntro(
                text = localizer.get(
                    "settings.editor.desc",
                    appLanguage,
                    "Appearance preferences for the built-in code editor. Changes apply to the open editor immediately."
                )
            )
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column {
                    NavigationRow(
                        title = localizer.get("settings.editor.background", appLanguage, "Editor Background"),
                        helpId = "settings.editor.background",
                        subtitle = viewModel.n_editor_background_color
                            ?: localizer.get("settings.editor.background.default", appLanguage, "Default"),
                        description = localizer.get(
                            "settings.editor.background.desc",
                            appLanguage,
                            "Pick the editor canvas colour. The default follows the app theme, while a custom pick replaces it completely."
                        ),
                        onClick = { showEditorBackgroundDialog = true },
                        language = appLanguage
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        thickness = 1.2.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
                    ActionRow(
                        text = localizer.get("settings.editor.background.reset", appLanguage, "Reset to default"),
                        helpId = "settings.editor.background.reset",
                        icon = Icons.Default.Refresh,
                        onClick = { viewModel.updateEditorBackgroundColor(null) }
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        thickness = 1.2.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
                    NavigationRow(
                        title = localizer.get("settings.editor.autoclose", appLanguage, "Bracket Auto-Close"),
                        helpId = "settings.editor.autoclose",
                        subtitle = viewModel.n_editor_auto_close.label,
                        description = localizer.get(
                            "settings.editor.autoclose.desc",
                            appLanguage,
                            viewModel.n_editor_auto_close.description
                        ),
                        onClick = { showAutoCloseDialog = true },
                        language = appLanguage
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        thickness = 1.2.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
                }
            }

            CategoryHeader(
                text = localizer.get("settings.compiler.options", appLanguage, "Compiler Options"),
                modifier = Modifier.sectionOffset(sectionOffsets, SettingsTarget.CompilerOptions)
            )
            SectionIntro(
                text = localizer.get(
                    "settings.compiler.options.desc",
                    appLanguage,
                    "Flags passed straight through to pawncc when a script is built. Changes here take effect on the next compilation."
                )
            )
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column {
                    SwitchRow(
                        title = localizer.get("settings.option.semicolons", appLanguage, "Mandatory Semicolons"),
                        helpId = "settings.option.semicolons",
                        description = localizer.get("settings.option.semicolons.desc", appLanguage, "Require semicolons at the end of statements"),
                        checked = viewModel.n_mandatory_semicolons,
                        onCheckedChange = { viewModel.updateMandatorySemicolons(it) }
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        thickness = 1.2.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )

                    SwitchRow(
                        title = localizer.get("settings.option.parentheses", appLanguage, "Mandatory Parentheses"),
                        helpId = "settings.option.parentheses",
                        description = localizer.get("settings.option.parentheses.desc", appLanguage, "Require parentheses in control statements"),
                        checked = viewModel.n_mandatory_parentheses,
                        onCheckedChange = { viewModel.updateMandatoryParentheses(it) }
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        thickness = 1.2.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 16.dp)
                    ) {
                        val entries = ContentConfig.DebugLevel.entries
                        val maxIndex = (entries.size - 1).coerceAtLeast(1)
                        val currentIndex = entries.indexOf(viewModel.n_debug_level).coerceIn(0, maxIndex)

                        val debugTitle = localizer.get("settings.option.debug", appLanguage, "Debug Level")
                        val debugHelp = buttonInfoAction("settings.option.debug", debugTitle) {}
                        Text(
                            text = debugTitle + ": " +
                                localizer.get(
                                    "settings.option.debug.level.${viewModel.n_debug_level.value}.label",
                                    appLanguage,
                                    viewModel.n_debug_level.label
                                ),
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = localizer.get(
                                "settings.option.debug.desc",
                                appLanguage,
                                "Controls how much debug information and runtime checking the compiler generates."
                            ) + " " + localizer.get(
                                "settings.option.debug.level.${viewModel.n_debug_level.value}.desc",
                                appLanguage,
                                viewModel.n_debug_level.description
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.clickable(onClick = debugHelp)
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Slider(
                            value = currentIndex.toFloat(),
                            onValueChange = { floatValue: Float ->
                                val selectedLevel = entries[floatValue.roundToInt()]
                                viewModel.updateDebugLevel(selectedLevel)
                            },
                            valueRange = 0f..maxIndex.toFloat(),
                            steps = if (maxIndex > 1) maxIndex - 1 else 0
                        )
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        thickness = 1.2.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 16.dp)
                    ) {
                        val entries = ContentConfig.optimizationLevelsFor(viewModel.n_compiler_version)
                        val selectedOptimizationLevel = ContentConfig.effectiveOptimizationLevel(
                            viewModel.n_compiler_version,
                            viewModel.n_optimization_level
                        )
                        val maxIndex = (entries.size - 1).coerceAtLeast(1)
                        val currentIndex = entries.indexOf(selectedOptimizationLevel).coerceIn(0, maxIndex)

                        val optimizationTitle = localizer.get(
                            "settings.option.optimization",
                            appLanguage,
                            "Optimization Level"
                        )
                        val optimizationHelp = buttonInfoAction("settings.option.optimization", optimizationTitle) {}
                        Text(
                            text = optimizationTitle + ": " +
                                localizer.get(
                                    "settings.option.optimization.level.${selectedOptimizationLevel.value}.label",
                                    appLanguage,
                                    selectedOptimizationLevel.label
                                ),
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.clickable(onClick = optimizationHelp)
                        )
                        Text(
                            text = localizer.get(
                                "settings.option.optimization.desc",
                                appLanguage,
                                "Determines how aggressively the compiler simplifies the bytecode."
                            ) + " " + localizer.get(
                                "settings.option.optimization.level.${selectedOptimizationLevel.value}.desc",
                                appLanguage,
                                selectedOptimizationLevel.description
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.clickable(onClick = optimizationHelp)
                        )
                        if (viewModel.n_compiler_version == ContentConfig.CompilerVersion.V3107) {
                            Text(
                                text = localizer.get(
                                    "settings.option.optimization.v3107.notice",
                                    appLanguage,
                                    "Aggressive optimization (-O2) is available with Pawn 3.10.11."
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Slider(
                            value = currentIndex.toFloat(),
                            onValueChange = { floatValue: Float ->
                                val selectedLevel = entries[floatValue.roundToInt()]
                                viewModel.updateOptimizationLevel(selectedLevel)
                            },
                            valueRange = 0f..maxIndex.toFloat(),
                            steps = if (maxIndex > 1) maxIndex - 1 else 0
                        )
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        thickness = 1.2.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )

                    SwitchRow(
                        title = localizer.get("settings.option.starminigame", appLanguage, "Star Minigame"),
                        helpId = "settings.option.starminigame",
                        description = localizer.get("settings.option.starminigame.desc", appLanguage, "Show the Star minigame panel after each compilation. Off by default."),
                        checked = viewModel.n_star_minigame_enabled,
                        onCheckedChange = { viewModel.updateStarMinigame(it) }
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        thickness = 1.2.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )

                    SwitchRow(
                        modifier = Modifier.sectionOffset(sectionOffsets, SettingsTarget.Filesystem),
                        title = localizer.get("settings.option.ignorecase", appLanguage, "Filesystem"),
                        helpId = "settings.option.ignorecase",
                        description = localizer.get("settings.option.ignorecase.desc", appLanguage, "Toggle manually to enable. This option is never activated automatically by the system. Attempts to fix the root cause of 'cannot read from file: ...' errors caused by differences between Android and Windows filesystem formats."),
                        checked = viewModel.n_ignore_case,
                        onCheckedChange = { viewModel.updateIgnoreCase(it) }
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        thickness = 1.2.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )

                    SwitchRow(
                        modifier = Modifier.sectionOffset(sectionOffsets, SettingsTarget.Explanations),
                        title = localizer.get("settings.option.explain", appLanguage, "Explain Output"),
                        helpId = "settings.option.explain",
                        description = localizer.get("settings.option.explain.desc", appLanguage, "Add human-readable explanations next to warnings, errors, and fatal messages extracted from the compiler log."),
                        checked = viewModel.n_explain_output,
                        onCheckedChange = { viewModel.updateExplainOutput(it) }
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        thickness = 1.2.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 16.dp)
                    ) {
                        Text(
                            text = localizer.get("settings.option.customflags", appLanguage, "Custom Flags"),
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = localizer.get("settings.option.customflags.desc", appLanguage, "Extra compiler parameters, space separated"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = viewModel.n_custom_flags,
                            onValueChange = { viewModel.updateCustomFlags(it) },
                            placeholder = { Text(t("settings.option.customflags.placeholder", "e.g. -C+ -O1 -w200 -w217")) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = false,
                            maxLines = 3
                        )
                    }
                }
            }

            CategoryHeader(
                text = localizer.get("settings.updates", appLanguage, "Updates"),
                modifier = Modifier.sectionOffset(sectionOffsets, SettingsTarget.Updates)
            )
            SectionIntro(
                text = localizer.get(
                    "settings.updates.desc",
                    appLanguage,
                    "Checks GitHub for a newer release and downloads the APK when one is attached. Updates are installed through the standard Android system dialog."
                )
            )
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Text(
                        text = updateStatus,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (updateReady) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (lastReleaseInfo != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = formatLocalized(
                                t("settings.updates.release", "Release: {url}"),
                                mapOf("url" to lastReleaseInfo.orEmpty())
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    val updateButtonText = if (updateReady) {
                        localizer.get("settings.updates.ready", appLanguage, "Update PawnMC")
                    } else {
                        localizer.get("settings.updates.check", appLanguage, "Check for updates")
                    }
                    TextButton(
                        onClick = buttonInfoAction("settings.update", updateButtonText) {
                            if (updateReady) {
                                if (releaseNotesMarkdown.isNotBlank()) {
                                    showReleaseNotesDialog = true
                                    return@buttonInfoAction
                                }

                                if (downloadedApk == null || downloadedApk?.isFile != true) {
                                    refreshUpdateStatus()
                                    return@buttonInfoAction
                                }
                                if (!updateManager.canRequestUnknownSources()) {
                                    pendingInstallAfterPermission = true
                                    updateCheckOnResume = true
                                    val unknownSources = updateManager.buildUnknownSourcesIntent()
                                    permissionLauncher.launch(unknownSources)
                                    return@buttonInfoAction
                                }

                                val packageFile = downloadedApk ?: return@buttonInfoAction
                                coroutineScope.launch {
                                    runCatching {
                                        val apkFile = withContext(Dispatchers.IO) {
                                            updateManager.extractUpdateApk(packageFile)
                                        }
                                        installLauncher.launch(updateManager.buildInstallIntent(apkFile))
                                    }.onFailure { error ->
                                        if (error is kotlinx.coroutines.CancellationException) throw error
                                        val detail = error.localizedMessage
                                        if (detail != null) {
                                            viewModel.setUpdateStatus(
                                                "settings.updates.failed",
                                                mapOf("error" to detail)
                                            )
                                        } else {
                                            viewModel.setUpdateStatus("settings.updates.prepare_failed")
                                        }
                                        updateReady = false
                                    }
                                }
                                return@buttonInfoAction
                            }

                            if (!isCheckingUpdates) {
                                refreshUpdateStatus()
                            }
                        },
                        enabled = !isCheckingUpdates,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            if (isCheckingUpdates) {
                                t("settings.updates.checking.short", "Checking...")
                            } else {
                                updateButtonText
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Force reinstall: ignores whether the app and the GitHub release
                    // are already in sync. Downloads the latest package again and
                    // offers the installer, so the user can refresh the installation
                    // or simulate a clean update at any time.
                    TextButton(
                        onClick = buttonInfoAction(
                            "settings.force_reinstall",
                            localizer.get("settings.updates.force", appLanguage, "Force reinstall from latest release")
                        ) {
                            if (isCheckingUpdates) return@buttonInfoAction
                            if (updateReady) {
                                // The forced download already landed: install it
                                // through the same permission-aware path as the
                                // primary update button.
                                if (releaseNotesMarkdown.isNotBlank()) {
                                    showReleaseNotesDialog = true
                                    return@buttonInfoAction
                                }
                                if (downloadedApk == null || downloadedApk?.isFile != true) {
                                    forceReinstall = true
                                    refreshUpdateStatus()
                                    return@buttonInfoAction
                                }
                                if (!updateManager.canRequestUnknownSources()) {
                                    pendingInstallAfterPermission = true
                                    updateCheckOnResume = true
                                    permissionLauncher.launch(updateManager.buildUnknownSourcesIntent())
                                    return@buttonInfoAction
                                }
                                val packageFile = downloadedApk ?: return@buttonInfoAction
                                coroutineScope.launch {
                                    runCatching {
                                        val apkFile = withContext(Dispatchers.IO) {
                                            updateManager.extractUpdateApk(packageFile)
                                        }
                                        installLauncher.launch(updateManager.buildInstallIntent(apkFile))
                                    }.onFailure { error ->
                                        if (error is kotlinx.coroutines.CancellationException) throw error
                                        val detail = error.localizedMessage
                                        if (detail != null) {
                                            viewModel.setUpdateStatus(
                                                "settings.updates.reinstall_failed",
                                                mapOf("error" to detail)
                                            )
                                        } else {
                                            viewModel.setUpdateStatus("settings.updates.prepare_reinstall_failed")
                                        }
                                        updateReady = false
                                    }
                                }
                                return@buttonInfoAction
                            }
                            forceReinstall = true
                            refreshUpdateStatus()
                        },
                        enabled = !isCheckingUpdates,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            localizer.get(
                                "settings.updates.force",
                                appLanguage,
                                "Force reinstall from latest release"
                            )
                        )
                    }
                }
            }

            CategoryHeader(
                text = localizer.get("settings.include.paths", appLanguage, "Include Paths"),
                modifier = Modifier.sectionOffset(sectionOffsets, SettingsTarget.IncludePaths)
            )
            SectionIntro(
                text = localizer.get(
                    "settings.include.paths.desc",
                    appLanguage,
                    "Folders the compiler searches when resolving #include. Paths that no longer exist are pruned automatically on app start."
                )
            )
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column {
                    CompilerVersionRow(
                        title = localizer.get("settings.include.paths", appLanguage, "Include Paths"),
                        helpId = "settings.include.paths",
                        version = if (viewModel.n_forced_include_path_auto) {
                            t("settings.compiler.mode.forced", "Forced")
                        } else {
                            t("settings.compiler.mode.auto", "Auto")
                        },
                        forced = viewModel.n_forced_include_path_auto,
                        onToggleForced = { viewModel.updateForcedIncludePathAuto(it) },
                        onClick = { viewModel.updateForcedIncludePathAuto(!viewModel.n_forced_include_path_auto) },
                        language = appLanguage,
                        localizer = localizer
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        thickness = 1.2.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )

                    if (viewModel.n_include_paths.isEmpty()) {
                        Text(
                            text = localizer.get("settings.include.empty", appLanguage, "No include paths configured"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    } else {
                        viewModel.n_include_paths.forEachIndexed { index, path ->
                            PathRow(
                                path = path,
                                onClick = {
                                    // Tap = inspect first: full path, parent folders and the
                                    // first folders/files it contains. The picker is only
                                    // offered from inside that dialog.
                                    infoIncludePath = path
                                    editingIncludePathIndex = index
                                },
                                onRemoveClick = { viewModel.removeIncludePathAt(index) },
                                language = appLanguage,
                                localizer = localizer
                            )
                            if (index < viewModel.n_include_paths.size - 1) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    thickness = 1.2.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                )
                            }
                        }
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        thickness = 1.2.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Text(
                            text = localizer.get("settings.include.paths.notice.title", appLanguage, "Note"),
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = localizer.get(
                                "settings.include.paths.notice.desc",
                                appLanguage,
                                "PawnMC v1.5.4 introduces a new system. " +
                                    "You no longer need to manually add an include path if you use 'pawno/include'. " +
                                    "The system will automatically apply 'pawno/include' and 'gamemodes' when you select or " +
                                    "browse a file for compilation. " +
                                    "Extensions .pawn, .pwn, .p and .inc are removed automatically from include paths. "
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    viewModel.includePathExtensionNotice?.let { strippedPath ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = localizer.get(
                                    "settings.include.extension.stripped",
                                    appLanguage,
                                    "The script extension was removed and the path was saved as: "
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = strippedPath,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        thickness = 1.2.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
                    ActionRow(
                        text = localizer.get("settings.include.add", appLanguage, "Add Include Path"),
                        helpId = "settings.include.add",
                        icon = Icons.Default.Add,
                        onClick = { editingIncludePathIndex = null; openIncludeFolderPicker() }
                    )
                }
            }

            CategoryHeader(
                text = localizer.get("settings.about", appLanguage, "About"),
                modifier = Modifier.sectionOffset(sectionOffsets, SettingsTarget.About)
            )
            SectionIntro(
                text = localizer.get(
                    "settings.about.desc",
                    appLanguage,
                    "Application version information and a link to the source repository."
                )
            )
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = localizer.get("settings.about.version", appLanguage, "App Version"),
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = appVersion,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = localizer.get(
                                    "settings.about.version.desc",
                                    appLanguage,
                                    "The PawnMC release currently installed on this device."
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        thickness = 1.2.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Text(
                            text = localizer.get(
                                "settings.about.github.desc",
                                appLanguage,
                                "Opens the official source repository for release history, issue reports, and building your own copy."
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    ActionRow(
                        text = localizer.get("settings.about.github", appLanguage, "View on GitHub"),
                        helpId = "settings.about.github",
                        icon = Icons.AutoMirrored.Filled.OpenInNew,
                        onClick = {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/novusr/Pawn-MC"))
                            ContextCompat.startActivity(context, intent, null)
                        }
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        thickness = 1.2.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Text(
                            text = localizer.get(
                                "settings.about.restart.desc",
                                appLanguage,
                                "Closes and reopens PawnMC so every setting is applied from scratch. A compilation that is currently running is cancelled."
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    ActionRow(
                        text = localizer.get("settings.about.restart", appLanguage, "Restart Application"),
                        helpId = "settings.about.restart",
                        icon = Icons.Default.Refresh,
                        onClick = { showManualRestartDialog = true }
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            CategoryHeader(text = localizer.get("settings.thanks", appLanguage, "Thank You"))
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Text(
                        text = t("settings.thanks.indonesian", "Indonesian | Notes"),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    THANK_YOU_ID_LINES.forEach { line ->
                        ThankYouLine(line = line)
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 12.dp),
                        thickness = 1.2.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
                    Text(
                        text = t("settings.thanks.english", "English | Notes"),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    THANK_YOU_EN_LINES.forEach { line ->
                        ThankYouLine(line = line)
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                }
            }
        }
    }

    if (showReleaseNotesDialog) {
        AlertDialog(
            onDismissRequest = { showReleaseNotesDialog = false },
            title = {
                Column {
                    Text(
                        formatLocalized(
                            t("settings.updates.notes.title", "Update {version}"),
                            mapOf(
                                "version" to (pendingReleaseVersion
                                    ?: t("settings.updates.notes.available", "available"))
                            )
                        )
                    )
                    com.rvdjv.pawnmc.user_interface.common.SectionRule()
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    MarkdownPreviewText(releaseNotesMarkdown, emptyText = t("settings.updates.no_release_notes", "No release notes provided."))
                }
            },
            confirmButton = {
                TextButton(
                    onClick = buttonInfoAction(
                        "settings.install_update",
                        t("settings.updates.install_action", "Install update")
                    ) {
                        showReleaseNotesDialog = false
                        // The dialog only closes here; the actual install runs from the
                        // update card, so the permission and download handling lives in
                        // exactly one place instead of being duplicated in the dialog.
                        refreshUpdateStatus()
                    }
                ) {
                    Text(t("settings.updates.install", "Install"))
                }
            },
            dismissButton = {
                TextButton(onClick = buttonInfoAction("settings.update_notes.close", t("settings.updates.notes_close_action", "Close update notes")) { showReleaseNotesDialog = false }) {
                    Text(localizer.get("settings.close", appLanguage, "Close"))
                }
            }
        )
    }

    if (showThemeDialog) {
        AlertDialog(
            onDismissRequest = { showThemeDialog = false },
            title = {
                Column {
                    Text(localizer.get("settings.theme.selector", appLanguage, "Select Theme"))
                    com.rvdjv.pawnmc.user_interface.common.SectionRule()
                }
            },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Compact list, same slim rows as the language dialog.
                    ContentConfig.AppTheme.entries.forEach { theme ->
                        RadioButtonRow(
                            text = localizer.get(
                                "settings.theme.option.${theme.value}.label",
                                appLanguage,
                                theme.label
                            ),
                            helpId = "settings.theme.option.${theme.value}",
                            selected = viewModel.n_app_theme == theme,
                            onClick = {
                                val changed = viewModel.n_app_theme != theme
                                viewModel.updateAppTheme(theme)
                                showThemeDialog = false
                                if (changed) {
                                    // A crash trace showed the Compose view-tree
                                    // registry racing an in-flight addLast when the
                                    // window tore down mid-traversal on API 28; the
                                    // recreate is deferred one frame so the current
                                    // traversal fully drains first.
                                    recreateAfterLanguageChange = true
                                }
                            }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = buttonInfoAction("settings.theme.close", t("settings.theme.close_action", "Close theme selection")) { showThemeDialog = false }) {
                    Text(localizer.get("settings.close", appLanguage, "Close"))
                }
            }
        )
    }

    if (showLanguageDialog) {
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            title = {
                Column {
                    Text(localizer.get("settings.language.selector", appLanguage, "Select Language"))
                    com.rvdjv.pawnmc.user_interface.common.SectionRule()
                }
            },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Compact list: each language is a single slim row (label + native
                    // name only, no descriptions or dividers) so the dialog stays
                    // small and scannable. Indonesian is part of the entries.
                    ContentConfig.AppLanguage.entries.forEach { language ->
                        RadioButtonRow(
                            text = localizer.get(
                                "settings.language.option.${language.value}.label",
                                appLanguage,
                                language.label
                            ),
                            helpId = "settings.language.option.${language.value}",
                            selected = viewModel.n_app_language == language,
                            onClick = {
                                viewModel.updateAppLanguage(language)
                                showLanguageDialog = false
                                recreateAfterLanguageChange = true
                            }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = buttonInfoAction("settings.language.close", t("settings.language.close_action", "Close language selection")) { showLanguageDialog = false }) {
                    Text(localizer.get("settings.close", appLanguage, "Close"))
                }
            }
        )
    }

    if (showEditorBackgroundDialog) {
        EditorBackgroundDialog(
            initialHex = viewModel.n_editor_background_color,
            language = appLanguage,
            context = context,
            onDismiss = { showEditorBackgroundDialog = false },
            onApply = { hex ->
                viewModel.updateEditorBackgroundColor(hex)
                showEditorBackgroundDialog = false
            }
        )
    }

    if (showAutoCloseDialog) {
        AlertDialog(
            onDismissRequest = { showAutoCloseDialog = false },
            title = {
                Column {
                    Text(localizer.get("settings.editor.autoclose", appLanguage, "Bracket Auto-Close"))
                    com.rvdjv.pawnmc.user_interface.common.SectionRule()
                }
            },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    ContentConfig.EditorAutoClose.entries.forEach { mode ->
                        RadioButtonRow(
                            text = mode.label,
                            helpId = "settings.editor.autoclose.option.${mode.value}",
                            selected = viewModel.n_editor_auto_close == mode,
                            onClick = {
                                viewModel.updateEditorAutoClose(mode)
                                showAutoCloseDialog = false
                            }
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = localizer.get(
                            "settings.editor.autoclose.desc",
                            appLanguage,
                            viewModel.n_editor_auto_close.description
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = buttonInfoAction("settings.autoclose.close", t("settings.autoclose.close_action", "Close auto-close settings")) { showAutoCloseDialog = false }) {
                    Text(localizer.get("settings.close", appLanguage, "Close"))
                }
            }
        )
    }

    // dialog restart
    if (showRestartDialog && (pendingVersion != null || pendingForcedMode != null)) {
        val currentVersion = viewModel.getLoadedVersion()
        AlertDialog(
            onDismissRequest = {
                showRestartDialog = false
                pendingVersion = null
                pendingForcedMode = null
            },
            title = {
                Column {
                    Text(t("settings.restart.required", "Restart Required"))
                    com.rvdjv.pawnmc.user_interface.common.SectionRule()
                }
            },
            text = {
                if (pendingVersion != null) {
                    val fromLabel = currentVersion?.let {
                        localizer.get(
                            "settings.compiler.version.${it.value.filter(Char::isDigit)}.label",
                            appLanguage,
                            it.label
                        )
                    } ?: t("settings.restart.unknown_version", "unknown")
                    val toLabel = pendingVersion?.let {
                        localizer.get(
                            "settings.compiler.version.${it.value.filter(Char::isDigit)}.label",
                            appLanguage,
                            it.label
                        )
                    } ?: t("settings.restart.unknown_version", "unknown")
                    Text(
                        formatLocalized(
                            t(
                                "settings.restart.version_changed",
                                "Compiler version has been changed from {from} to {to}.\n\n" +
                                    "Due to Android limitations, the change will take effect after restarting the app.\n\n" +
                                    "Would you like to restart now?"
                            ),
                            mapOf("from" to fromLabel, "to" to toLabel)
                        )
                    )
                } else {
                    val modeLabel = if (pendingForcedMode == true) {
                        t("settings.compiler.mode.forced", "Forced")
                    } else {
                        t("settings.compiler.mode.auto", "Auto")
                    }
                    Text(
                        formatLocalized(
                            t(
                                "settings.restart.mode_changed",
                                "Compiler mode has been changed to {mode}.\n\n" +
                                    "Due to Android limitations, the change will take effect after restarting the app.\n\n" +
                                    "Would you like to restart now?"
                            ),
                            mapOf("mode" to modeLabel)
                        )
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = buttonInfoAction("settings.restart", t("settings.restart.now", "Restart Now")) {
                        showRestartDialog = false
                        // `onRestartRequested` writes the pending compiler
                        // switch (version + forced/auto) to a temporary file,
                        // then relaunches the app with a fresh task; the next
                        // launch replays and verifies the switch before the
                        // first frame.
                        onRestartRequested()
                    }
                ) {
                    Text(t("settings.restart.now", "Restart Now"))
                }
            },
            dismissButton = {
                TextButton(onClick = buttonInfoAction("settings.restart.later", t("settings.restart.later", "Later")) {
                    showRestartDialog = false
                    pendingVersion = null
                    pendingForcedMode = null
                }) {
                    Text(t("settings.restart.later", "Later"))
                }
            }
        )
    }

    // dialog manual restart
    if (showManualRestartDialog) {
        AlertDialog(
            onDismissRequest = { showManualRestartDialog = false },
            title = {
                Column {
                    Text(localizer.get("settings.restart.confirm.title", appLanguage, "Restart Application"))
                    com.rvdjv.pawnmc.user_interface.common.SectionRule()
                }
            },
            text = {
                Text(
                    localizer.get(
                        "settings.restart.confirm.text",
                        appLanguage,
                        "PawnMC will close and reopen immediately. Save any open file in the Xed Editor first, " +
                            "because a compilation that is currently running is cancelled. " +
                            "Would you like to restart now?"
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = buttonInfoAction("settings.restart", t("settings.restart.now", "Restart Now")) {
                        showManualRestartDialog = false
                        onRestartRequested()
                    }
                ) {
                    Text(localizer.get("settings.restart.confirm.button", appLanguage, "Restart Now"))
                }
            },
            dismissButton = {
                TextButton(onClick = buttonInfoAction("settings.manual_restart.cancel", t("settings.manual_restart.cancel_action", "Cancel")) { showManualRestartDialog = false }) {
                    Text(localizer.get("settings.cancel", appLanguage, "Cancel"))
                }
            }
        )
    }

    //dialog version change
    if (showVersionDialog) {
        AlertDialog(
            onDismissRequest = { showVersionDialog = false },
            title = {
                Column {
                    Text(
                        text = t("settings.compiler.version.selector", "Select Compiler Version"),
                        style = MaterialTheme.typography.titleLarge
                    )
                    com.rvdjv.pawnmc.user_interface.common.SectionRule()
                }
            },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    ContentConfig.CompilerVersion.entries.forEach { version ->
                        RadioButtonRow(
                            text = localizer.get(
                                "settings.compiler.version.${version.value.filter(Char::isDigit)}.label",
                                appLanguage,
                                version.label
                            ),
                            helpId = "settings.compiler.version.option.${version.value.filter(Char::isDigit)}",
                            selected = viewModel.n_compiler_version == version,
                            onClick = {
                                viewModel.updateCompilerVersion(version)
                                showVersionDialog = false
                                // Picking the version that is already loaded changes
                                // nothing, so the restart prompt would only be noise.
                                if (version == viewModel.getLoadedVersion()) return@RadioButtonRow
                                // Every version is its own library in
                                // Documents/PawnMC/library/<abi>/, and the native bridge
                                // resolves it once per process. Restarting whenever the
                                // selection changes keeps the loaded engine, the settings
                                // JSON mirror and the UI consistent, instead of only
                                // restarting when the process refuses a swap.
                                pendingVersion = version
                                pendingForcedMode = null
                                showRestartDialog = true
                            }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = buttonInfoAction("settings.compiler.cancel", t("settings.compiler.cancel_action", "Cancel")) { showVersionDialog = false }) {
                    Text(localizer.get("settings.cancel", appLanguage, "Cancel"))
                }
            }
        )
    }

    // Include path: inspect the stored path first, then optionally hand it to a picker
    // that starts on that very folder.
    infoIncludePath?.let { path ->
        IncludePathInfoDialog(
            path = path,
            appLanguage = appLanguage,
            localizer = localizer,
            onBrowse = {
                val storedIndex = viewModel.n_include_paths.indexOf(path)
                infoIncludePath = null
                openIncludeFolderPicker(
                    index = storedIndex.takeIf { it >= 0 },
                    startDirectory = File(path).takeIf { it.isDirectory }
                )
            },
            onDismiss = {
                infoIncludePath = null
                editingIncludePathIndex = null
            }
        )
    }

    if (showBuiltInIncludeBrowser) {
        BuiltInFolderBrowser(
            startDirectory = pendingIncludeStartDirectory,
            onFolderSelected = { folder ->
                showBuiltInIncludeBrowser = false
                val targetIndex = editingIncludePathIndex
                val isAdding = addingIncludePath
                editingIncludePathIndex = null
                addingIncludePath = false
                val accepted = when {
                    targetIndex != null -> viewModel.updateIncludePathAt(targetIndex, folder.absolutePath)
                    isAdding -> viewModel.addIncludePath(folder.absolutePath)
                    else -> false
                }
                if (!accepted) {
                    Toast.makeText(
                        context,
                        localizer.get("settings.include.rejected", appLanguage, "Path already added or folder not found"),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            onDismiss = {
                showBuiltInIncludeBrowser = false
                editingIncludePathIndex = null
                addingIncludePath = false
            }
        )
    }

        // Settings scrollbar. It sits on the unpadded screen so its lane runs the full
        // height, but the top label still clears the app bar: the status bar inset is the
        // only part of `innerPadding` that must stay reserved, otherwise the collapsing
        // app bar slid over the "1" and the bar read as having a single number.
        //
        // It used to be a sibling declared *after* the Scaffold, in the SettingsScreen
        // Column, which laid it out below the visible area - half hidden under whatever
        // was composed before it.
        val statusBarPx = WindowInsets.statusBars.getTop(density)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(end = 2.dp)
        ) {
            ScrollStateVerticalScrollbar(
                state = settingsScrollState,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .padding(
                        top = with(density) { statusBarPx.toDp() } + 6.dp,
                        bottom = 6.dp
                    )
            )
        }
    }
}

private fun formatLocalized(template: String, args: Map<String, String>): String =
    AppLocalization.format(template, args)

@Composable
fun MarkdownPreviewText(
    markdown: String,
    modifier: Modifier = Modifier,
    emptyText: String = ""
) {
    val rendered = remember(markdown) {
        markdown
            .replace("\r\n", "\n")
            .split("\n")
            .joinToString("\n") { line ->
                when {
                    line.trimStart().startsWith("### ") -> line.trimStart().removePrefix("### ")
                    line.trimStart().startsWith("## ") -> line.trimStart().removePrefix("## ")
                    line.trimStart().startsWith("# ") -> line.trimStart().removePrefix("# ")
                    line.trimStart().startsWith("- ") -> "• ${line.trimStart().removePrefix("- ")}"
                    line.trimStart().startsWith("* ") -> "• ${line.trimStart().removePrefix("* ")}"
                    line.trimStart().startsWith("o ") -> "• ${line.trimStart().removePrefix("o ")}"
                    else -> line
                }
            }
            .replace("**", "")
            .replace("__", "")
            .replace("_", "")
    }

    Text(
        text = rendered.ifBlank { emptyText.ifBlank { "No release notes provided." } },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier
    )
}

@Composable
fun CompilerVersionRow(
    version: String,
    forced: Boolean,
    onToggleForced: (Boolean) -> Unit,
    onClick: () -> Unit,
    title: String = "Compiler Version",
    description: String? = null,
    forcedDescription: String? = null,
    /** Stable help id; the compiler row and the include-path row share this widget. */
    helpId: String = "settings.compiler_version",
    modifier: Modifier = Modifier,
    language: ContentConfig.AppLanguage? = null,
    localizer: AppLocalization? = null
) {
    val resolvedLocalizer = localizer ?: AppLocalization.shared(androidx.compose.ui.platform.LocalContext.current)
    val resolvedLanguage = language ?: ContentConfig.AppLanguage.EN
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(
                onClick = buttonInfoAction(
                    helpId,
                    title,
                    onClick
                )
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = version,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (description != null) {
                Spacer(modifier = Modifier.height(2.dp))
                com.rvdjv.pawnmc.user_interface.common.ListFormattedText(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        TextButton(
            onClick = buttonInfoAction(
                "settings.toggle_compiler_mode",
                resolvedLocalizer.get("settings.compiler.mode.toggle_action", resolvedLanguage, "Set compiler mode")
            ) {
                onToggleForced(!forced)
            },
            modifier = Modifier.padding(start = 8.dp)
        ) {
            Text(
                if (forced) {
                    resolvedLocalizer.get("settings.compiler.mode.set_auto", resolvedLanguage, "Set Auto")
                } else {
                    resolvedLocalizer.get("settings.compiler.mode.set_forced", resolvedLanguage, "Set Forced")
                }
            )
        }
    }

    if (forcedDescription != null) {
        com.rvdjv.pawnmc.user_interface.common.ListFormattedText(
            text = forcedDescription,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
        )
    }
}

@Composable
fun CategoryHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier
            .padding(start = 16.dp, top = 24.dp, bottom = 8.dp)
            .fillMaxWidth()
    )
}

/**
 * Records the vertical offset of a settings section so [SettingsScreen]'s deep link can
 * scroll to it, and hands the modifier back unchanged.
 *
 * A `Column` with `verticalScroll` has no item addressing - that is a `LazyColumn` feature -
 * so the target is found by measuring instead of by index. `positionInParent()` is used
 * rather than `positionInWindow()` because it is the offset inside the scrolling column,
 * which is exactly the value `ScrollState.animateScrollTo` expects.
 *
 * The map is written during layout, which is why the caller reads it in an effect keyed on
 * the map's size: the first pass fills the entries, the second observes them all.
 */
private fun Modifier.sectionOffset(
    offsets: MutableMap<SettingsTarget, Int>,
    target: SettingsTarget
): Modifier = this.onGloballyPositioned { coordinates ->
    offsets[target] = coordinates.positionInRoot().y.toInt()
}

/**
 * Explanatory paragraph rendered directly under a [CategoryHeader].
 *
 * Settings used to jump from a section title straight into its card, which left
 * every entry a bare title. This gives each section a short lead-in so the group
 * reads as a labelled area rather than a list of toggles.
 */
@Composable
fun SectionIntro(text: String, modifier: Modifier = Modifier) {
    com.rvdjv.pawnmc.user_interface.common.ListFormattedText(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
            .padding(start = 16.dp, end = 16.dp)
            .fillMaxWidth()
    )
}

@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(horizontal = 16.dp, vertical = 12.dp)
    )
}

@Composable
fun RadioButtonRow(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") description: String? = null,
    /** Stable help id; the option labels are localized, so they cannot name an entry. */
    helpId: String = "settings.option.$text"
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = buttonInfoAction(helpId, text, onClick))
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(
            selected = selected,
            onClick = buttonInfoAction(helpId, text, onClick)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun SwitchRow(
    title: String,
    description: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    /** Stable help id; the title is localisable, so it cannot name the entry itself. */
    helpId: String? = null
) {
    val toggleAction = buttonInfoAction(helpId ?: "settings.toggle.$title", title) {
        onCheckedChange(!checked)
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = toggleAction)
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            if (description != null) {
                com.rvdjv.pawnmc.user_interface.common.ListFormattedText(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(modifier = Modifier.width(16.dp))
        Switch(
            checked = checked,
            onCheckedChange = { toggleAction() }
        )
    }
}

@Composable
fun ActionRow(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** Stable help id; falls back to the label for a row without a dedicated entry. */
    helpId: String? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = buttonInfoAction(helpId ?: "settings.action.$text", text, onClick))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
fun PathRow(
    path: String,
    onClick: () -> Unit,
    onRemoveClick: () -> Unit,
    modifier: Modifier = Modifier,
    language: ContentConfig.AppLanguage = ContentConfig.AppLanguage.EN,
    localizer: AppLocalization? = null
) {
    val resolvedLocalizer = localizer ?: AppLocalization.shared(androidx.compose.ui.platform.LocalContext.current)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = buttonInfoAction("settings.include.path", resolvedLocalizer.get("settings.include.path.open_action", language, "Open include path"), onClick))
            .padding(horizontal = 16.dp, vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Default.Folder,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = path,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        IconButton(
            onClick = buttonInfoAction("settings.include.remove", resolvedLocalizer.get("settings.include.remove_action", language, "Remove include path"), onRemoveClick)
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = resolvedLocalizer.get("settings.include.remove", language, "Remove"),
                tint = MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
fun NavigationRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    /** Stable help id; every caller passes its own, so a localized title still hits. */
    helpId: String = "settings.navigation.$title",
    language: ContentConfig.AppLanguage = ContentConfig.AppLanguage.EN,
    localizer: AppLocalization? = null
) {
    val resolvedLocalizer = localizer ?: AppLocalization.shared(androidx.compose.ui.platform.LocalContext.current)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = buttonInfoAction(helpId, title, onClick))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (description != null) {
                Spacer(modifier = Modifier.height(2.dp))
                com.rvdjv.pawnmc.user_interface.common.ListFormattedText(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = resolvedLocalizer.get("settings.navigation.navigate", language, "Navigate"),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
        )
    }
}

/**
 * Picker for the Xed editor canvas colour.
 *
 * Free-form hex entry plus a swatch grid, rather than a fixed list, so any
 * colour the user wants is reachable. The typed value is only committed once it
 * parses, so an in-progress or malformed `#` never reaches the preference; the
 * `Default` action clears the override and hands the canvas back to the theme.
 */
@Composable
private fun EditorBackgroundDialog(
    initialHex: String?,
    language: ContentConfig.AppLanguage,
    context: Context,
    onDismiss: () -> Unit,
    onApply: (String?) -> Unit
) {
    // Shared across screens so the localisation asset is read and parsed only once
    // per process; the main screen also warms it up in the background.
    val localizer = remember(context) { AppLocalization.shared(context) }
    val presets = EditorBackgroundPresets

    // The typed text is the single source of truth for the dialog: an empty
    // field means "follow the app theme", so there is no separate selection
    // state that could drift away from what the user actually sees.
    var input by remember { mutableStateOf(initialHex?.removePrefix("#").orEmpty()) }
    val parsed = remember(input) { validateEditorBackgroundHex(input) }
    val invalid = input.isNotBlank() && parsed == null
    val previewArgb = remember(parsed) { parsed?.let(::hexToArgb) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(localizer.get("settings.editor.background", language, "Editor Background"))
                com.rvdjv.pawnmc.user_interface.common.SectionRule()
            }
        },
        text = {
            // Scrollable because the swatch grid plus the hex field can exceed
            // the dialog height on a compact screen or with a large font scale.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = localizer.get(
                        "settings.editor.background.desc",
                        language,
                        "Pick the editor canvas colour. The default follows the app theme, while a custom pick replaces it completely."
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Live preview of the canvas behind a short sample line.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            previewArgb?.let { Color(it) } ?: MaterialTheme.colorScheme.surfaceContainerLowest
                        )
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant,
                            shape = RoundedCornerShape(12.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "new Float:x = 1.0;",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        color = previewArgb?.let {
                            if (luminance(it) > 0.5f) Color.Black else Color.White
                        } ?: MaterialTheme.colorScheme.onSurface
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = input,
                    onValueChange = { raw ->
                        input = raw.filter { it.isDigit() || it.lowercaseChar() in 'a'..'f' }.take(6)
                    },
                    label = { Text(localizer.get("settings.editor.background.hex", language, "Hex colour code")) },
                    prefix = { Text("#") },
                    singleLine = true,
                    isError = invalid,
                    supportingText = if (invalid) {
                        {
                            Text(
                                localizer.get(
                                    "settings.editor.background.invalid",
                                    language,
                                    "Invalid colour code, expected the #RRGGBB format"
                                )
                            )
                        }
                    } else null,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Preset swatches, laid out as a fixed 5-column grid.
                presets.chunked(EDITOR_BACKGROUND_SWATCH_COLUMNS).forEach { rowColors ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowColors.forEach { preset ->
                            val isSelected = previewArgb == preset
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(32.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(preset))
                                    .border(
                                        width = if (isSelected) 2.dp else 1.dp,
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.outlineVariant
                                        },
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                    .clickable {
                                        input = String.format(java.util.Locale.US, "%06X", preset and 0xFFFFFF)
                                    }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }

                TextButton(onClick = { input = "" }) {
                    Text(localizer.get("settings.editor.background.default", language, "Default"))
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onApply(parsed) },
                enabled = !invalid
            ) {
                Text(localizer.get("settings.save", language, "Save"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(localizer.get("settings.cancel", language, "Cancel"))
            }
        }
    )
}

/** Columns in the editor-background swatch grid. */
private const val EDITOR_BACKGROUND_SWATCH_COLUMNS = 5

/**
 * Swatches offered by [EditorBackgroundDialog].
 *
 * Light and dark variants are balanced so the grid covers both ends of the
 * brightness range, which is what a user actually needs when matching a code
 * editor to a project or a screenshot. The count is a multiple of
 * [EDITOR_BACKGROUND_SWATCH_COLUMNS] so the grid has no ragged last row.
 */
private val EditorBackgroundPresets = listOf(
    0xFFFFFFFF.toInt(), 0xFFFBF7EF.toInt(), 0xFFF6F3FF.toInt(), 0xFFEAF2FF.toInt(), 0xFFE9F7EF.toInt(),
    0xFFFFF4E5.toInt(), 0xFFFDEBF0.toInt(), 0xFFE7F6F8.toInt(), 0xFFF1F5F9.toInt(), 0xFFD6DCE3.toInt(),
    0xFFCBD5E1.toInt(), 0xFF2B2B2B.toInt(), 0xFF1E1E1E.toInt(), 0xFF1B1B2F.toInt(), 0xFF232733.toInt(),
    0xFF0D1B2A.toInt(), 0xFF111D13.toInt(), 0xFF2A1F14.toInt(), 0xFF26171D.toInt(), 0xFF12242A.toInt()
)

/**
 * Validates a typed `#RRGGBB` value from the editor-background picker.
 *
 * Mirrors `ContentConfig.normalizeEditorBackgroundColor`, which lives on the config
 * instance rather than in the companion object, so it is not reachable from the UI
 * layer without a view model instance.
 *
 * @return the normalized value, or `null` when the input is blank or malformed
 */
private fun validateEditorBackgroundHex(raw: String): String? {
    val digits = raw.trim().removePrefix("#")
    if (digits.isEmpty()) return null
    if (digits.length != 6 || digits.any { !it.isDigit() && it.lowercaseChar() !in 'a'..'f' }) {
        return null
    }
    return "#" + digits.uppercase()
}

/** BT.601 luma of an ARGB colour, used to pick readable preview text. */
private fun luminance(argb: Int): Float {
    val r = (argb shr 16) and 0xFF
    val g = (argb shr 8) and 0xFF
    val b = argb and 0xFF
    return (0.299f * r + 0.587f * g + 0.114f * b) / 255f
}

/** Converts a validated `#RRGGBB` string to an opaque ARGB int. */
private fun hexToArgb(hex: String): Int =
    0xFF000000.toInt() or (hex.removePrefix("#").toIntOrNull(16) ?: 0)

/**
 * Section a [SettingsTarget] belongs to.
 *
 * Several guide-card entries point at the same section - language, theme and the compiler
 * version all live in the general card - so this is a many-to-one mapping rather than a
 * one-to-one enum, and the screen registers its offsets against the *section* keys that
 * appear here.
 */
private val SettingsTarget.sectionKey: SettingsTarget
    get() = when (this) {
        SettingsTarget.Language,
        SettingsTarget.Theme,
        SettingsTarget.CompilerVersion,
        SettingsTarget.General -> SettingsTarget.General

        SettingsTarget.CompilerOptions -> SettingsTarget.CompilerOptions
        SettingsTarget.Filesystem,
        SettingsTarget.Explanations -> SettingsTarget.CompilerOptions
        SettingsTarget.IncludePaths -> SettingsTarget.IncludePaths
        SettingsTarget.EditorAppearance -> SettingsTarget.EditorAppearance
        SettingsTarget.Updates -> SettingsTarget.Updates
        SettingsTarget.About -> SettingsTarget.About
    }
