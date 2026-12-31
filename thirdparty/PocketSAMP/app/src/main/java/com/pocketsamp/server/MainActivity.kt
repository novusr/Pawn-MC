package com.pocketsamp.server

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Process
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
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.shape.RoundedCornerShape
import com.pocketsamp.server.components.FloatingRail.isRailTabVisible
import com.pocketsamp.server.components.FloatingRail.FloatingRailDragUpdate
import com.pocketsamp.server.components.FloatingRail.FloatingRailItemBounds
import com.pocketsamp.server.components.FloatingRail.clampFloatingRailOffset
import com.pocketsamp.server.components.FloatingRail.dragFloatingRailItem
import com.pocketsamp.server.components.FloatingRail.isFloatingRailItemTouch
import com.pocketsamp.server.user_interface._Icons
import com.pocketsamp.server.user_interface.PocketButtonInfoHost
import com.pocketsamp.server.user_interface.pocketButtonInfoAction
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
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.offset

import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalDensity
import androidx.core.view.WindowCompat
import androidx.core.content.ContextCompat
import com.pocketsamp.server.configuration._DirectoryManager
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
import com.pocketsamp.server.user_interface.theme.*

enum class AppTab(val label: String, val icon: ImageVector) {
    // Every rail button is a plain circle: the circular controls keep their
    // positions, sizes, colours and clicks, but carry no letters or numbers.
    HELP("Help", _Icons.CirclePlain),
    DASHBOARD("Dashboard", _Icons.CirclePlain),
    CONSOLE("Console", _Icons.CirclePlain),
    FILES("Files", _Icons.CirclePlain),
    CRASHES("Crash Logs", _Icons.CirclePlain),
    CONFIG("Config", _Icons.CirclePlain)
}

private const val RAIL_BACK_KEY = "rail.back"
private const val RAIL_COLLAPSE_KEY = "rail.collapse"
private const val RAIL_TAB_PREFIX = "rail.tab."

class MainActivity : ComponentActivity() {

    companion object {
        const val EXTRA_RETURN_TO_FILES = "com.pocketsamp.server.extra.RETURN_TO_FILES"
        private const val EXTRA_XED_OPEN_FAILED = "com.pocketsamp.server.extra.XED_OPEN_FAILED"

        /**
         * Serialises preparation between this activity and [RuntimeService].
         *
         * The activity prepares the runtime as soon as it is opened, and the service
         * prepares it again when the user presses start; each side only knew about
         * its own flag, so a start pressed seconds after launch re-ran the whole
         * unpack and printed a second "Persiapan beres!". A shared flag makes the
         * second caller a no-op.
         */
        @Volatile
        private var preparing = false
    }

    /** Host hook invoked when the user leaves while no server is running. */
    var onNavigateBack: (() -> Unit)? = null

    /** Guards against accidental rapid back-and-forth navigation from the main interface. */
    private var lastBackPressTime = 0L
    private val BACK_DEBOUNCE_MS = 2000L

    /**
     * Handles a back press from the main interface: shows a toast and cancels the
     * navigation unless the previous back press was less than [BACK_DEBOUNCE_MS] ago.
     * Returns `true` when the navigation should proceed.
     */
    private fun handleBackPress(): Boolean {
        val now = System.currentTimeMillis()
        if (now - lastBackPressTime < BACK_DEBOUNCE_MS) {
            lastBackPressTime = 0L
            return true
        }
        lastBackPressTime = now
        android.widget.Toast.makeText(
            this,
            Locales.text(Locales.current, "back.again"),
            android.widget.Toast.LENGTH_SHORT
        ).show()
        return false
    }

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

    @Composable
    private fun floatingRailItemModifier(
        itemKey: String,
        itemOffsets: MutableMap<String, IntOffset>,
        itemBounds: MutableMap<String, FloatingRailItemBounds>,
        rootPosition: androidx.compose.runtime.State<Offset>,
        viewport: androidx.compose.runtime.State<IntSize>,
        clampToViewport: Boolean = true
    ): Modifier {
        DisposableEffect(itemKey) {
            onDispose { itemBounds.remove(itemKey) }
        }

        return Modifier
            .offset { itemOffsets[itemKey] ?: IntOffset.Zero }
            .onGloballyPositioned { coordinates ->
                val bounds = FloatingRailItemBounds(coordinates.positionInRoot(), coordinates.size)
                if (itemBounds[itemKey] != bounds) itemBounds[itemKey] = bounds

                // While the soft keyboard is open the viewport is shrunk to a
                // sliver; clamping against it scrambled the buttons. Skip the
                // correction until the keyboard is gone and the full bounds are back.
                if (!clampToViewport) return@onGloballyPositioned

                val viewportSize = viewport.value
                if (viewportSize.width <= 0 || viewportSize.height <= 0) return@onGloballyPositioned

                val positionInOverlay = bounds.topLeft - rootPosition.value
                val requested = IntOffset(
                    positionInOverlay.x.roundToInt(),
                    positionInOverlay.y.roundToInt()
                )
                val clamped = clampFloatingRailOffset(requested, bounds.size, viewportSize)
                val correction = IntOffset(clamped.x - requested.x, clamped.y - requested.y)
                if (correction != IntOffset.Zero) {
                    val current = itemOffsets[itemKey] ?: IntOffset.Zero
                    itemOffsets[itemKey] = IntOffset(
                        current.x + correction.x,
                        current.y + correction.y
                    )
                }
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
        // Same archive set, one worker: the service may already be unpacking it.
        if (preparing) return
        if (downloadStarted && assetExtractorInitialised) return
        downloadStarted = true
        preparing = true
        assetExtractorInitialised = false
        lifecycleScope.launch {
            /*
             * Release the shared flag on every exit path. Only a successful
             * installation keeps [downloadStarted] latched; a failed sync or unpack
             * clears it so the next entry into the screen retries.
             */
            try {
                prepareRuntime()
            } finally {
                preparing = false
            }
        }
    }

    private suspend fun prepareRuntime() {
        val runtime = ThirdRuntime(applicationContext)
        if (!ThirdRuntime.isComplete(applicationContext)) {
            RuntimeService.appendSystemLog("Prepare", "\$System [Prepare] Prepping the runtime archives...")
            runtime.sync { line ->
                android.util.Log.i("RuntimeDownload", line)
                RuntimeService.appendSystemLog("Prepare", line)
            }
            // A failed sync leaves the archives unusable; surface it and let
            // the next entry into the screen retry, instead of unpacking a
            // partial set.
            if (!ThirdRuntime.isComplete(applicationContext)) {
                RuntimeService.appendLog("\$System [Prepare] Runtime archives did not download — check the connection and retry.")
                downloadStarted = false
                assetExtractorInitialised = false
                return
            }
        }
        try {
            if (!assetExtractor.isExtracted()) {
                RuntimeService.appendSystemLog("Prepare", "\$System [Prepare] Unpacking the runtime archives...")
                assetExtractor.extractAll { progress ->
                    RuntimeService.appendSystemLog("Prepare", progress)
                }
                // A fresh install reports the old installed version (or none);
                // re-reading here flips assetExtractorInitialised without the
                // user having to restart the app to see the ready state.
                assetExtractorInitialised = assetExtractor.isExtracted()
            }
            if (assetExtractorInitialised) {
                downloadStarted = true
                if (announceReadyOnce()) {
                    RuntimeService.appendLog("\$System [Prepare] Setup wrapped up!")
                }
            } else {
                RuntimeService.appendLog("\$System [Prepare] Runtime is incomplete; missing archives retry on next start.")
                assetExtractor.reportMissingCriticalFiles { line -> RuntimeService.appendLog(line) }
                downloadStarted = false
            }
        } catch (error: Exception) {
            android.util.Log.e("RuntimeDownload", "Runtime initialization failed", error)
            assetExtractorInitialised = false
            downloadStarted = false
            RuntimeService.appendLog(
                "\$System [Server] Did not fire up: ${error.message ?: error.javaClass.simpleName}"
            )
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
                    RuntimeService.appendLog("\$System [Prepare] Setup wrapped up!")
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
                    if (callback != null) callback() else if (handleBackPress()) finish()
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
                PocketButtonInfoHost {
                    if (hasAllFilesAccess.value) {
                        MainAppLayout()
                    } else {
                        StorageGate(
                            onRequestAccess = pocketButtonInfoAction(
                                "storage.request_access",
                                Locales.text(Locales.current, "storage.gate.button")
                            ) {
                                startActivity(_DirectoryManager.getManageStorageIntent(this))
                            }
                        )
                    }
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
        fun selectTab(tab: AppTab) {
            android.widget.Toast.makeText(
                this@MainActivity,
                when (tab) {
                    AppTab.HELP -> "Guide"
                    AppTab.DASHBOARD -> "Home"
                    AppTab.CONSOLE -> "Console"
                    AppTab.FILES -> "File Manager"
                    AppTab.CRASHES -> "Crash Logs"
                    AppTab.CONFIG -> "Configuration"
                },
                android.widget.Toast.LENGTH_SHORT
            ).show()
            currentTab = tab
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
            val railOffsetState = remember { mutableStateOf(IntOffset.Zero) }
            val railBoundsState = remember { mutableStateOf(IntSize.Zero) }
            val railSizeState = remember { mutableStateOf(IntSize.Zero) }
            val rootPositionState = remember { mutableStateOf(Offset.Zero) }
            val railItemOffsets = remember { mutableStateMapOf<String, IntOffset>() }
            val railItemBounds = remember { mutableStateMapOf<String, FloatingRailItemBounds>() }
            var railOffset by railOffsetState
            var railBounds by railBoundsState
            var railSize by railSizeState
            var railPlaced by remember { mutableStateOf(false) }
            var railCollapsed by remember { mutableStateOf(false) }
            val density = LocalDensity.current
            // With the soft keyboard open the content area shrinks to a sliver;
            // clamping the rail into it would scramble the buttons and leave
            // them stacked after the keyboard closes. Hide the rail while the
            // IME is visible so it returns to its saved position afterwards.
            val imeVisible = WindowInsets.ime.getBottom(density) > 0
            val railMarginXPx = with(density) { 12.dp.toPx() }.roundToInt()
            val railMarginYPx = with(density) { 16.dp.toPx() }.roundToInt()

            // Whenever the soft keyboard finishes and disappears, reset every
            // floating button back to its default layout. Clamping while the IME
            // was visible (or during its closing animation) left individual items
            // stuck at scrambled offsets; clearing them restores the clean rail.
            // `imeWasVisible` remembers that the keyboard had opened, so the reset
            // only fires on a real hide transition rather than on first composition.
            var imeWasVisible by remember { mutableStateOf(false) }
            // Per-item clamping is only safe once the non-IME bounds have been
            // observed again after the keyboard closed; during the closing
            // transition the viewport is still shrunk and would scramble items.
            var railClampEnabled by remember { mutableStateOf(true) }
            LaunchedEffect(imeVisible) {
                if (imeVisible) {
                    imeWasVisible = true
                    railClampEnabled = false
                    return@LaunchedEffect
                }
                if (!imeWasVisible) return@LaunchedEffect
                imeWasVisible = false
                railItemOffsets.clear()
                railCollapsed = false
                railPlaced = false
                railOffset = IntOffset.Zero
            }
            val railItemClickHandler = rememberUpdatedState<(String) -> Unit> { key ->
                when {
                    key == RAIL_BACK_KEY -> {
                        val callback = onNavigateBack
                        if (callback != null) callback() else if (handleBackPress()) finish()
                    }
                    key == RAIL_COLLAPSE_KEY -> railCollapsed = !railCollapsed
                    key.startsWith(RAIL_TAB_PREFIX) -> {
                        AppTab.values()
                            .firstOrNull { "$RAIL_TAB_PREFIX${it.name}" == key }
                            ?.let(::selectTab)
                    }
                }
            }

            LaunchedEffect(railBounds, railSize, imeVisible) {
                if (imeVisible) return@LaunchedEffect
                if (railBounds.width <= 0 || railBounds.height <= 0 ||
                    railSize.width <= 0 || railSize.height <= 0
                ) {
                    return@LaunchedEffect
                }
                // The full (non-IME) bounds are back; per-item clamping can
                // resume and the rail can be positioned again.
                railClampEnabled = true

                if (!railPlaced) {
                    railPlaced = true
                    railOffset = clampFloatingRailOffset(
                        IntOffset(
                            railBounds.width - railSize.width - railMarginXPx,
                            railBounds.height - railSize.height - railMarginYPx
                        ),
                        railSize,
                        railBounds
                    )
                } else {
                    railOffset = clampFloatingRailOffset(railOffset, railSize, railBounds)
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    // Keep the whole PocketSAMP surface (content and floating rail)
                    // above the soft keyboard so the rail buttons never stack over
                    // the portal input when the keyboard opens.
                    .imePadding()
                    .background(ServerThemeColors.bg)
                    .onGloballyPositioned { rootCoords ->
                        railBoundsState.value = rootCoords.size
                        rootPositionState.value = rootCoords.positionInRoot()
                    }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(
                                requireUnconsumed = false,
                                pass = PointerEventPass.Initial
                            )
                            val downPosition = rootPositionState.value + down.position
                            val hitItem = railItemBounds.entries
                                .toList()
                                .lastOrNull { (_, bounds) ->
                                    isFloatingRailItemTouch(downPosition, bounds.topLeft, bounds.size)
                                }
                                ?: return@awaitEachGesture
                            val itemKey = hitItem.key
                            val itemSize = hitItem.value.size
                            var itemTopLeft = hitItem.value.topLeft - rootPositionState.value

                            var accumulatedDrag = Offset.Zero
                            var dragDelta = Offset.Zero
                            var dragging = false
                            var released = false
                            down.consume()
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id }
                                    ?: break
                                val delta = change.positionChangeIgnoreConsumed()
                                if (!dragging) {
                                    accumulatedDrag += delta
                                    val distance = accumulatedDrag.getDistance()
                                    if (distance > viewConfiguration.touchSlop) {
                                        dragDelta = accumulatedDrag *
                                            ((distance - viewConfiguration.touchSlop) / distance)
                                        dragging = true
                                    }
                                } else {
                                    dragDelta += delta
                                }
                                if (dragging) {
                                    val update = dragFloatingRailItem(
                                        currentOffset = railItemOffsets[itemKey] ?: IntOffset.Zero,
                                        currentTopLeft = itemTopLeft,
                                        delta = dragDelta,
                                        itemSize = itemSize,
                                        viewportSize = railBoundsState.value
                                    )
                                    railItemOffsets[itemKey] = update.itemOffset
                                    itemTopLeft = update.topLeft
                                    dragDelta = update.remainder
                                    change.consume()
                                }
                                if (!change.pressed) {
                                    released = true
                                    break
                                }
                            }
                            if (!dragging && released) {
                                railItemClickHandler.value(itemKey)
                            }
                        }
                    }
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
 color = ServerThemeColors.bg
                ) {
                    when (currentTab) {
                        AppTab.DASHBOARD -> _Dashboard(
                            status = serverStatus,
                            isDbRunning = isDbRunning,
                            lanIp = lanIp,
                            onStartServer = { startServerService() },
                            onStopServer = { stopServerService() },
                            lang = lang,
                            onNavigateBack = {
                                val callback = onNavigateBack
                                if (callback != null) callback() else if (handleBackPress()) finish()
                            }
                        )
                        AppTab.CONSOLE -> _Console(
                            logs = logs,
                            onClearLogs = { RuntimeService.clearLogs() }
                        )
                        AppTab.FILES -> _FileManager(status = serverStatus, lang = lang)
                        AppTab.CRASHES -> _CrashInfo(
                            onRestartApp = { restartAppFromMain() }
                        )
                        AppTab.CONFIG -> _Configuration()
                        AppTab.HELP -> _Help(lang = lang)
                    }
                }

                // Keep the original rail arrangement, while each button can move
                // independently outside the rail without being clipped by it.
                if (!imeVisible) {
                val railEmptyOfCircleItems = railItemOffsets.isNotEmpty() &&
                    railItemOffsets.values.all { offset -> offset != IntOffset.Zero }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset { railOffset }
                        .onGloballyPositioned { railCoords ->
                            railSizeState.value = railCoords.size
                        }
                        .then(
                            if (railEmptyOfCircleItems) {
                                Modifier.pointerInput(railSize, railBounds) {
                                    detectDragGestures { change, dragAmount ->
                                        change.consume()
                                        val next = IntOffset(
                                            railOffset.x + dragAmount.x.roundToInt(),
                                            railOffset.y + dragAmount.y.roundToInt()
                                        )
                                        railOffset = clampFloatingRailOffset(next, railSize, railBounds)
                                    }
                                }
                            } else {
                                Modifier
                            }
                        )
                ) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .clip(RoundedCornerShape(14.dp))
                            .background(ServerThemeColors.surface)
                            .border(1.dp, ServerThemeColors.card, RoundedCornerShape(14.dp))
                    )
                    Column(
                        modifier = Modifier.padding(vertical = 4.dp, horizontal = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Leave-PocketSAMP button, parked at the very top of the
                        // rail above Help so the exit gesture is always reachable.
                        val onBackClick = pocketButtonInfoAction(
                            "rail.back",
                            "Return to PawnMC"
                        ) {
                            val callback = onNavigateBack
                            if (callback != null) callback() else if (handleBackPress()) finish()
                        }
                        Box(
                            modifier = floatingRailItemModifier(
                                RAIL_BACK_KEY, railItemOffsets, railItemBounds, rootPositionState, railBoundsState,
                                clampToViewport = railClampEnabled
                            )
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(onClick = onBackClick),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = _Icons.CirclePlain,
                                contentDescription = t("back.to.pawnmc"),
                                tint = ServerThemeColors.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        AppTab.values()
                            .filter { tab -> isRailTabVisible(tab, railCollapsed, currentTab) }
                            .forEach { tab ->
                                val selected = tab == currentTab
                                val itemKey = "$RAIL_TAB_PREFIX${tab.name}"
                                val onTabClick = pocketButtonInfoAction(
                                    "rail.tab.${tab.name.lowercase()}",
                                    tab.label
                                ) {
                                    selectTab(tab)
                                }
                                Box(
                                    modifier = floatingRailItemModifier(
                                        itemKey, railItemOffsets, railItemBounds, rootPositionState, railBoundsState,
                                        clampToViewport = railClampEnabled
                                    )
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (selected) ServerThemeColors.card else Color.Transparent)
                                        .clickable(onClick = onTabClick),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = tab.icon,
                                        contentDescription = t("tab.${tab.name.lowercase()}"),
                                        tint = if (selected) FloatingRailAccent else ServerThemeColors.textMuted,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        val onCollapseClick = pocketButtonInfoAction(
                            "rail.collapse",
                            if (railCollapsed) "Show all pages" else "Hide other pages"
                        ) {
                            railCollapsed = !railCollapsed
                        }
                        Box(
                            modifier = floatingRailItemModifier(
                                RAIL_COLLAPSE_KEY, railItemOffsets, railItemBounds, rootPositionState, railBoundsState,
                                clampToViewport = railClampEnabled
                            )
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (railCollapsed) FloatingRailAccent.copy(alpha = 0.16f)
                                    else Color.Transparent
                                )
                                .clickable(onClick = onCollapseClick),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = _Icons.CirclePlain,
                                contentDescription = t(
                                    if (railCollapsed) "rail.expand" else "rail.collapse"
                                ),
                                tint = if (railCollapsed) FloatingRailAccent else ServerThemeColors.textMuted,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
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

    /**
     * Restarts the whole app: clears crash state, relaunches the host's main interface
     * (PawnMC MainActivity), kills the process. The restart always lands on the main
     * interface, never on the editor or on PocketSAMP's own screen.
     */
    private fun restartAppFromMain() {
        try {
            com.pocketsamp.server.crash_handler.Manager.clearAllCrashes(this)
        } catch (ignored: Exception) {
            // Best effort: the relaunch still proceeds even if the cache cannot be cleared.
        }
        val mainIntent = Intent().apply {
            setClassName(packageName, "com.rvdjv.pawnmc.user_interface.main.MainActivity")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val launched = runCatching { startActivity(mainIntent) }.isSuccess
        if (!launched) {
            val fallback = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            startActivity(fallback)
        }
        finish()
        Process.killProcess(Process.myPid())
    }
}

/**
 * The one screen shown while "All files access" is missing.
 */
@Composable
private fun StorageGate(onRequestAccess: () -> Unit) {
    BackHandler(enabled = true) { /* deliberately ignored */ }

    Surface(modifier = Modifier.fillMaxSize(), color = ServerThemeColors.bg) {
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
                color = ServerThemeColors.textPrimary
            )
            Spacer12()
            Text(
                text = Locales.text("storage.gate.desc"),
                fontSize = 13.sp,
                color = ServerThemeColors.textSecondary
            )
            Spacer12()
            Button(
                onClick = onRequestAccess,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ServerThemeColors.accent,
                    contentColor = ServerThemeColors.accentOn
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
