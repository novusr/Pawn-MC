package com.pocketsamp.server

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Monitor
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storage
import com.pocketsamp.server.user_interface._Icons
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.offset

import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalDensity
import androidx.core.view.WindowCompat
import androidx.core.content.ContextCompat
import com.pocketsamp.server.configuration._DirectoryManager
import com.pocketsamp.server.database_handler.DatabaseManager
import com.pocketsamp.server.engine_handler.ThirdExtractor
import com.pocketsamp.server.engine_handler.ThirdRuntime
import com.pocketsamp.server.service_handler.RuntimeService
import com.pocketsamp.server.service_handler.Status
import com.pocketsamp.server.user_interface.screens._Configuration
import com.pocketsamp.server.user_interface.screens._Console
import com.pocketsamp.server.user_interface.screens._CrashInfo
import com.pocketsamp.server.user_interface.screens._Dashboard
import com.pocketsamp.server.user_interface.screens._FileManager
import com.pocketsamp.server.user_interface.screens._Help
import com.pocketsamp.server.user_interface.screens._Database
import com.pocketsamp.server.user_interface.screens._phpMyAdmin
import com.pocketsamp.server.user_interface.theme.*

enum class AppTab(val label: String, val icon: ImageVector) {
    // The help entry sits first so the rail reads as "learn, then use".
    HELP("Help", _Icons.CircledI),
    DASHBOARD("Dashboard", Icons.Default.Home),
    CONSOLE("Console", Icons.Default.Monitor),
    FILES("Files", _Icons.FolderRectOpen),
    DATABASE("Database", Icons.Default.Storage),
    CRASHES("Crash Logs", _Icons.CircledBigI),
    CONFIG("Config", Icons.Default.Settings)
}

class MainActivity : ComponentActivity() {

    companion object {
        const val EXTRA_RETURN_TO_FILES = "com.pocketsamp.server.extra.RETURN_TO_FILES"
        private const val EXTRA_XED_OPEN_FAILED = "com.pocketsamp.server.extra.XED_OPEN_FAILED"
    }

    /** Host hook invoked when the user leaves while no server is running. */
    var onNavigateBack: (() -> Unit)? = null

    private val dbManager by lazy { DatabaseManager() }
    private val assetExtractor by lazy { ThirdExtractor(this) }
    private val openFilesManager = mutableStateOf(false)

    /** Storage access state, pushed into Compose; the gate reads it on every resume. */
    private val hasAllFilesAccess = mutableStateOf(false)

    /** Keeps [hasAllFilesAccess] in sync while the user is in system settings. */
    private val permissionObserver = androidx.lifecycle.LifecycleEventObserver { _, event ->
        if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
            val granted = _DirectoryManager.hasStoragePermission(this)
            hasAllFilesAccess.value = granted
            if (granted) startRuntimeDownload()
        }
    }

    /** Only one background prepare run per process lifetime. */
    private var downloadStarted = false
    private var assetExtractorInitialised = false

    /*
     * `Setup wrapped up!` guard: after the preparation finishes, ON_RESUME fires
     * on every return to the app and re-entered `startRuntimeDownload` (the
     * completion branch sets nothing to stop it), appending the same wrapped-up
     * line again each time the console was opened. One latch keeps the success
     * announcement to a single line per install.
     */
    private var announcedReady = false

    /** Guards `log.x.complete` so the console sees it once per process. */
    private fun announceReadyOnce(): Boolean {
        if (announcedReady) return false
        announcedReady = true
        return true
    }

    /**
     * Fetches and unpacks runtime archives before the console is made available.
     *
     * Runs automatically the first time PocketSAMP is entered — the user never
     * has to press `action.start` just to see the archives being prepared.
     * Every archive download and unpack step emits a `$System [Prepare]` line so
     * the console narrates the whole sequence as it happens.
     */
    private fun startRuntimeDownload() {
        if (downloadStarted) return
        downloadStarted = true
        assetExtractorInitialised = false
        lifecycleScope.launch {
            val runtime = ThirdRuntime(applicationContext)
            if (!ThirdRuntime.isComplete(applicationContext)) {
                RuntimeService.appendSystemLog("Prepare", Locales.text(Locales.current, "log.archive.prepare"))
                runtime.sync { line ->
                    android.util.Log.i("RuntimeDownload", line)
                    RuntimeService.appendSystemLog("Prepare", line)
                }
                // A failed sync leaves the archives unusable; surface it and let
                // the next entry into the screen retry, instead of unpacking a
                // partial set.
                if (!ThirdRuntime.isComplete(applicationContext)) {
                    RuntimeService.appendLog(Locales.text(Locales.current, "log.archive.failed"))
                    downloadStarted = false
                    assetExtractorInitialised = false
                    return@launch
                }
            }
            try {
                if (!assetExtractor.isExtracted()) {
                    RuntimeService.appendSystemLog("Prepare", Locales.text(Locales.current, "log.archive.extract"))
                    assetExtractor.extractAll { progress ->
                        RuntimeService.appendSystemLog("Prepare", progress)
                    }
                    // A fresh install reports the old installed version (or none);
                    // re-reading here flips assetExtractorInitialised without the
                    // user having to restart the app to see the ready state.
                    assetExtractorInitialised = assetExtractor.isExtracted()
                    if (assetExtractorInitialised) {
                        downloadStarted = true
                    }
                }
                if (assetExtractorInitialised) {
                    downloadStarted = true
                    if (announceReadyOnce()) {
                        RuntimeService.appendLog(Locales.text(Locales.current, "log.x.complete"))
                    }
                } else {
                    RuntimeService.appendLog(Locales.text(Locales.current, "log.x.incomplete"))
                    downloadStarted = false
                }
            } catch (error: Exception) {
                android.util.Log.e("RuntimeDownload", "Runtime initialization failed", error)
                assetExtractorInitialised = false
                downloadStarted = false
                RuntimeService.appendLog(
                    Locales.text(Locales.current, "log.start.failed")
                        .replace("{error}", error.message ?: error.javaClass.simpleName)
                )
            }
        }
    }

    private val requestNotificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
            /*
             * Handled
             */
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleNavigationIntent(intent)
        lifecycle.addObserver(permissionObserver)
        hasAllFilesAccess.value = _DirectoryManager.hasStoragePermission(this)
        lifecycleScope.launch {
            assetExtractorInitialised = assetExtractor.isExtracted()
            if (assetExtractorInitialised) {
                downloadStarted = true
                if (announceReadyOnce()) {
                    RuntimeService.appendLog(Locales.text(Locales.current, "log.x.complete"))
                }
            } else {
                assetExtractorInitialised = false
                // Auto-prepare on entry: the archives download and unpack in the
                // background right away, so the console already shows `[Prepare]`
                // lines without the user having to press `action.start` first.
                if (hasAllFilesAccess.value) startRuntimeDownload()
            }
        }
        // No permission yet: the permissionObserver flips the state on ON_RESUME
        // and starts the runtime download from there.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestNotificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val isRunning = RuntimeService.serverStatus.value == Status.RUNNING ||
                                RuntimeService.serverStatus.value == Status.STARTING
                if (isRunning) {
                    moveTaskToBack(true)
                } else {
                    val callback = onNavigateBack
                    if (callback != null) callback() else finish()
                }
            }
        })

        setContent {
            PocketSAMPTheme {
                val view = LocalView.current
                androidx.compose.runtime.SideEffect {
                    val isDark = Locales.theme == Locales.Theme.DARK ||
                        (Locales.theme == Locales.Theme.SYSTEM &&
                            resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK ==
                            android.content.res.Configuration.UI_MODE_NIGHT_YES)
                    val statusBarBackground = if (isDark) BgDark else BgLight
                    @Suppress("DEPRECATION")
                    window.statusBarColor = statusBarBackground.toArgb()
                    WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !isDark
                }
                if (hasAllFilesAccess.value) {
                    MainAppLayout()
                } else {
                    StorageGate(
                        onRequestAccess = {
                            runCatching { startActivity(_DirectoryManager.getManageStorageIntent(this)) }
                        }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNavigationIntent(intent)
    }

    private fun handleNavigationIntent(intent: Intent) {
        if (intent.getBooleanExtra(EXTRA_RETURN_TO_FILES, false)) {
            openFilesManager.value = true
        }
        if (intent.getBooleanExtra(EXTRA_XED_OPEN_FAILED, false)) {
            android.widget.Toast.makeText(
                this,
                Locales.text(Locales.current, "files.open.failed"),
                android.widget.Toast.LENGTH_LONG
            ).show()
        }
    }

    @Composable
    private fun MainAppLayout() {
        var currentTab by remember {
            mutableStateOf(
                when {
                    openFilesManager.value -> AppTab.FILES
                    !assetExtractorInitialised -> AppTab.CONSOLE
                    else -> AppTab.DASHBOARD
                }
            )
        }
        LaunchedEffect(assetExtractorInitialised, openFilesManager.value) {
            if (!assetExtractorInitialised && !openFilesManager.value) currentTab = AppTab.CONSOLE
        }
        LaunchedEffect(openFilesManager.value) {
            if (openFilesManager.value) {
                currentTab = AppTab.FILES
                openFilesManager.value = false
            }
        }
        var isphpMyAdminVisible by remember { mutableStateOf(false) }
        val lang = Locales.current
        fun t(key: String): String = Locales.text(lang, key)

        val serverStatus by RuntimeService.serverStatus.collectAsState()
        val isDbRunning by RuntimeService.isDbRunning.collectAsState()
        // The streamed feed is the pace-limited view of the same lines; the
        // instant feed stays for anything that needs the full snapshot.
        val logs by RuntimeService.streamedFeed.collectAsState()
        val lanIp by RuntimeService.lanIp.collectAsState()

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.systemBars
        ) { paddingValues ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .background(SampThemeColors.bg)
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
 color = SampThemeColors.bg
                ) {
                    when (currentTab) {
                        AppTab.DASHBOARD -> _Dashboard(
                            status = serverStatus,
                            isDbRunning = isDbRunning,
                            lanIp = lanIp,
                            onStartServer = { startServerService() },
                            onStopServer = { stopServerService() },
                            lang = lang,
                            onOpenDatabase = { currentTab = AppTab.DATABASE },
                            onNavigateBack = {
                                val callback = onNavigateBack
                                if (callback != null) callback() else finish()
                            }
                        )
                        AppTab.CONSOLE -> _Console(
                            logs = logs,
                            onClearLogs = { RuntimeService.clearLogs() }
                        )
                        AppTab.FILES -> _FileManager(status = serverStatus, lang = lang)
                        AppTab.DATABASE -> _Database(
                            dbManager = dbManager,
                            isDbRunning = isDbRunning,
                            onOpenphpMyAdmin = { isphpMyAdminVisible = true },
                            lang = lang
                        )
                        AppTab.CRASHES -> _CrashInfo()
                        AppTab.CONFIG -> _Configuration()
                        AppTab.HELP -> _Help(lang = lang)
                    }
                }

                if (isphpMyAdminVisible) {
                    _phpMyAdmin(
                        isDbRunning = isDbRunning,
                        onClose = { isphpMyAdminVisible = false },
                        lang = lang
                    )
                }

                // Floating tab rail: fixed 36 dp squares, icons only.
                // The whole rail moves as one unit: drag it anywhere on screen
                // and the chosen spot sticks for the rest of the session, so it
                // stops covering whatever control happens to sit underneath.
                var railOffset by remember { mutableStateOf(IntOffset.Zero) }
                var railPlaced by remember { mutableStateOf(false) }
                var railBounds by remember { mutableStateOf(IntSize.Zero) }
                var railSize by remember { mutableStateOf(IntSize.Zero) }
                var railCollapsed by remember { mutableStateOf(false) }
                val density = LocalDensity.current
                val railMarginXPx = with(density) { 12.dp.toPx() }.roundToInt()
                val railMarginYPx = with(density) { 16.dp.toPx() }.roundToInt()
                Column(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset { railOffset }
                        .onGloballyPositioned { railCoords ->
                            val parent = railCoords.parentCoordinates ?: return@onGloballyPositioned
                            railBounds = IntSize(parent.size.width, parent.size.height)
                            railSize = railCoords.size
                            // First layout only: park it at the familiar
                            // bottom-end corner before the user drags it elsewhere.
                            if (!railPlaced && railCoords.size.width > 0) {
                                railPlaced = true
                                railOffset = clampFloatingRailOffset(
                                    IntOffset(
                                        parent.size.width - railCoords.size.width - railMarginXPx,
                                        parent.size.height - railCoords.size.height - railMarginYPx
                                    ),
                                    railCoords.size,
                                    IntSize(parent.size.width, parent.size.height)
                                )
                            } else {
                                railOffset = clampFloatingRailOffset(
                                    railOffset,
                                    railCoords.size,
                                    IntSize(parent.size.width, parent.size.height)
                                )
                            }
                        }
                        .pointerInput(railBounds, railSize) {
                            awaitEachGesture {
                                val down = awaitFirstDown(
                                    requireUnconsumed = false,
                                    pass = PointerEventPass.Initial
                                )
                                // Child click targets consume down events; retain their movement deltas.
                                var accumulatedDrag = Offset.Zero
                                var dragging = false
                                while (!dragging) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                        ?: break
                                    if (!change.pressed) break
                                    accumulatedDrag += change.positionChangeIgnoreConsumed()
                                    val distance = accumulatedDrag.getDistance()
                                    if (distance > viewConfiguration.touchSlop) {
                                        val overSlop = accumulatedDrag *
                                            ((distance - viewConfiguration.touchSlop) / distance)
                                        change.consume()
                                        railOffset = clampFloatingRailOffset(
                                            IntOffset(
                                                railOffset.x + overSlop.x.roundToInt(),
                                                railOffset.y + overSlop.y.roundToInt()
                                            ),
                                            railSize,
                                            railBounds
                                        )
                                        dragging = true
                                    }
                                }
                                if (dragging) {
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Initial)
                                        val change = event.changes.firstOrNull { it.id == down.id }
                                            ?: break
                                        if (!change.pressed) break
                                        val delta = change.positionChangeIgnoreConsumed()
                                        if (delta != Offset.Zero) {
                                            railOffset = clampFloatingRailOffset(
                                                IntOffset(
                                                    railOffset.x + delta.x.roundToInt(),
                                                    railOffset.y + delta.y.roundToInt()
                                                ),
                                                railSize,
                                                railBounds
                                            )
                                            change.consume()
                                        }
                                    }
                                }
                            }
                        }
                        .clip(RoundedCornerShape(14.dp))
                        .background(SampThemeColors.surface)
                        .border(1.dp, SampThemeColors.card, RoundedCornerShape(14.dp))
                        .padding(vertical = 4.dp, horizontal = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (!isphpMyAdminVisible) {
                        // Leave-PocketSAMP button, parked at the very top of the
                        // rail above Help so the exit gesture is always reachable.
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    val callback = onNavigateBack
                                    if (callback != null) callback() else finish()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = _Icons.CircledB,
                                contentDescription = t("back.to.pawnmc"),
                                tint = SampThemeColors.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        AppTab.values()
                            .filter { tab -> isRailTabVisible(tab, railCollapsed, currentTab) }
                            .forEach { tab ->
                                val selected = tab == currentTab
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (selected) SampThemeColors.card else Color.Transparent)
                                        .clickable { currentTab = tab },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = tab.icon,
                                        contentDescription = t("tab.${tab.name.lowercase()}"),
                                        tint = if (selected) FloatingRailAccent else SampThemeColors.textMuted,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                    }
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (railCollapsed) FloatingRailAccent.copy(alpha = 0.16f)
                                else Color.Transparent
                            )
                            .clickable { railCollapsed = !railCollapsed },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = t(
                                if (railCollapsed) "rail.expand" else "rail.collapse"
                            ),
                            tint = if (railCollapsed) FloatingRailAccent else SampThemeColors.textMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }

    private fun startServerService() {
        if (!_DirectoryManager.hasStoragePermission(this)) {
            android.widget.Toast.makeText(
                this,
                Locales.text(
                    Locales.current,
                    "perm.file.grant"
                ),
                android.widget.Toast.LENGTH_LONG
            ).show()
            try {
                startActivity(_DirectoryManager.getManageStorageIntent(this))
            } catch (ignored: Exception) {
            }
            return
        }

        // `action.start` also kicks the runtime download/extraction off when
        // the archives are not ready yet: the service repeats the same check, but
        // starting here means the progress log fills in while the user watches the
        // dashboard instead of after a silent first tick.
        startRuntimeDownload()

        // A stale "running" flag from a previous crashed session used to make the
        // service ignore the start request, so the button seemed dead. Reset the
        // flag when no engine is actually alive before asking for a start.
        val prefs = getSharedPreferences("pocketsamp_prefs", Context.MODE_PRIVATE)
        if (prefs.getBoolean("server_running_state", false) &&
            RuntimeService.serverStatus.value == com.pocketsamp.server.service_handler.Status.STOPPED
        ) {
            prefs.edit().putBoolean("server_running_state", false).apply()
        }

        val intent = Intent(this, RuntimeService::class.java).apply {
            action = RuntimeService.ACTION_START
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
    }

    private fun stopServerService() {
        val intent = Intent(this, RuntimeService::class.java).apply {
            action = RuntimeService.ACTION_STOP
        }
        startService(intent)
    }
}

/**
 * The one screen shown while "All files access" is missing.
 */
@Composable
private fun StorageGate(onRequestAccess: () -> Unit) {
    BackHandler(enabled = true) { /* deliberately ignored */ }

    Surface(modifier = Modifier.fillMaxSize(), color = SampThemeColors.bg) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = Locales.text("storage.gate.title"),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = SampThemeColors.textPrimary
            )
            Spacer12()
            Text(
                text = Locales.text("storage.gate.desc"),
                fontSize = 13.sp,
                color = SampThemeColors.textSecondary
            )
            Spacer12()
            Button(
                onClick = onRequestAccess,
                colors = ButtonDefaults.buttonColors(
                    containerColor = SampThemeColors.accent,
                    contentColor = SampThemeColors.accentOn
                ),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(
                    text = Locales.text("storage.gate.button"),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun Spacer12() {
    Spacer(modifier = Modifier.height(12.dp))
}
