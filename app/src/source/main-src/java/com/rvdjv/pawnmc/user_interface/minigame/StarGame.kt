package com.rvdjv.pawnmc.user_interface.minigame
import com.rvdjv.pawnmc.apps_data.data_logging.PawnMcFault

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.rvdjv.pawnmc.apps_data.data_config.AppLocalization
import com.rvdjv.pawnmc.apps_data.data_config.ContentConfig
import com.rvdjv.pawnmc.apps_data.data_config.StarStorage
import com.rvdjv.pawnmc.user_interface._Icons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Session state of the Star compile minigame, kept apart from the compilation itself.
 *
 * [persistedTotal] is the value read from `Documents/PawnMC/compiler/totalstar/` when the panel opened;
 * [sessionTotal] is the live UI value that grows with every tap. Taps never touch the filesystem;
 * `totalstar/` is rewritten when the panel closes (any route: close, session dismiss, UI removed),
 * when the app goes idle in the background, or when it is left (`flush`), so a burst of taps costs
 * one write and no force-stop loses the score silently.
 */
@android.annotation.SuppressLint("StaticFieldLeak") // hostContext is applicationContext
internal class StarHostViewModel : ViewModel() {

    var visible by mutableStateOf(false)
        private set

    var persistedTotal by mutableLongStateOf(0L)
        private set

    var sessionTotal by mutableLongStateOf(0L)
        private set

    /** One commit at a time; closing twice cannot write twice. */
    private val commitMutex = Mutex()

    /** Per-session guard so a second close of the same session cannot re-sync the same value. */
    private var committed = false

    /**
     * Session-scoped suppression set by the header's dismiss button: the panel stays hidden for the rest
     * of this process session (every later compile in the same app run) and only comes back after the
     * app is restarted, when a fresh ViewModel resets this to false.
     */
    private var dismissedForSession = false

    private var hostContext: Context? = null
    private var checkJob: Job? = null



    fun attach(context: Context) {
        hostContext = context.applicationContext
    }

    /**
     * Called whenever a compile request starts. Re-checks `._nostar` on every call so a marker change made
     * from the Developer Portal applies to the very next compile without restarting anything.
     */
    fun onCompileRequested() {
        val context = hostContext ?: return
        val previousJob = checkJob
        checkJob = viewModelScope.launch {
            previousJob?.join()
            // The session dismiss is checked first: it hides the panel for the rest of
            // this app run without writing anything to storage, so the next launch
            // shows it again.
            if (dismissedForSession) return@launch
            // Settings switch: the Star minigame is off by default and only
            // appears while the Settings switch is turned on.
            val enabledInSettings = runCatching {
                ContentConfig.getInstanceOrNull()?.n_star_minigame_enabled == true
            }.getOrDefault(false)
            if (!enabledInSettings) return@launch
            val hidden = withContext(Dispatchers.IO) { StarStorage.isNoStar(context) }
            if (hidden) return@launch
            // Only a fresh open reads the stored score; an already open session is never reset.
            // The read goes through the same mutex as close() so a recompile right after
            // Close waits for the pending sync instead of reading the previous total.
            commitMutex.withLock {
                if (!visible) {
                    committed = false
                    // Create the folder/file before the user can tap: a fresh install
                    // would otherwise have no totalstar/ yet, and closing the panel
                    // later could lose the score (or leave an invalid renamed file in
                    // place, which looked like the total was stuck at 0).
                    val stored = withContext(Dispatchers.IO) { StarStorage.ensureInitialized(context) }
                    persistedTotal = stored
                    sessionTotal = stored
                }
            }
            visible = true
        }
    }

    /** Adds one tap to the live total; never touches the filesystem. */
    fun onStarTapped() {
        if (!visible) return
        // Saturating increment: a theoretical Long overflow must not wrap the score negative.
        if (sessionTotal < Long.MAX_VALUE) sessionTotal = sessionTotal + 1L
    }

    /**
     * Writes the current [sessionTotal] to `totalstar/` if it differs from the last persisted value.
     *
     * Called when the panel closes, when the panel UI is removed, and when the app becomes idle
     * (background/onStop) so the score is saved without writing on every tap.
     */
    fun flush() {
        val context = hostContext ?: return
        val target = sessionTotal
        // Also saves the idle case (onStop with the panel already closed) so a
        // pending close() sync is not left half-done, but never touches the disk
        // when nothing changed.
        if (target == persistedTotal) return
        viewModelScope.launch {
            commitMutex.withLock {
                if (target == persistedTotal) return@withLock
                val written = withContext(Dispatchers.IO) { StarStorage.syncTotal(context, target) }
                if (written) persistedTotal = target
            }
        }
    }

    /** Closes the panel and flushes the session total, on a background dispatcher. */
    fun close() {
        if (!visible) return
        visible = false
        val context = hostContext ?: return
        val target = sessionTotal
        val previous = persistedTotal
        if (target == previous) return
        viewModelScope.launch {
            commitMutex.withLock {
                if (committed) return@withLock
                committed = true
                if (target == persistedTotal) return@withLock
                val written = withContext(Dispatchers.IO) { StarStorage.syncTotal(context, target) }
                if (written) {
                    persistedTotal = target
                }
            }
        }
    }

    /**
     * Header dismiss button: hides the Star panel for the rest of this app session (no marker written,
     * nothing persisted) so later compiles in the same run stay clean. The current session total is
     * synced on close first so the taps made before dismissing are not lost, then the session flag is set.
     */
    fun dismissForSession() {
        if (!visible) return
        close()
        dismissedForSession = true
    }

    class Factory(private val context: Context) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (!modelClass.isAssignableFrom(StarHostViewModel::class.java)) {
                throw PawnMcFault("Unknown ViewModel class")
            }
            return modelClass.cast(StarHostViewModel().also { it.attach(context) })
                ?: throw PawnMcFault("Unknown ViewModel class")
        }
    }

}

/**
 * Host composable: draws the Star panel on top of the host screen while [visible], and nothing otherwise.
 *
 * Kept separate from the compilation flow on purpose: this panel only observes [StarHostViewModel], so a
 * compile that finishes (or fails) while the panel is open never closes or resets the session.
 */
@Composable
internal fun StarGameHost(
    host: StarHostViewModel,
    appLanguage: ContentConfig.AppLanguage,
    localizer: AppLocalization?,
    onExpandedChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (!host.visible) return
    StarGamePanel(
        host = host,
        appLanguage = appLanguage,
        localizer = localizer,
        onExpandedChange = onExpandedChange,
        modifier = modifier
    )
}

/**
 * The Star panel: rounded surface matching the Developer Portal and Workspace Editor, a large interactive
 * star in the middle, the running total right beneath it, and the same header controls (expand toggle and
 * close cross, 40.dp each). Geometry and colours follow [MaterialTheme]'s colorScheme, so Dark/Light themes
 * come for free.
 */
@Composable
internal fun StarGamePanel(
    host: StarHostViewModel,
    appLanguage: ContentConfig.AppLanguage,
    localizer: AppLocalization?,
    onExpandedChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    var isExpanded by rememberSaveable { mutableStateOf(false) }
    var dragOffset by remember { mutableStateOf(IntOffset.Zero) }
    var showInfoDialog by remember { mutableStateOf(false) }
    val currentDragOffset = rememberUpdatedState(dragOffset)
    val currentOnExpandedChange = rememberUpdatedState(onExpandedChange)

    fun infoText(key: String, defaultValue: String): String =
        localizer?.get(key, appLanguage, defaultValue) ?: defaultValue

    // The star body draws from the session total only; the persisted total is the
    // baseline that decides whether Close needs to touch storage at all.
    val sessionTotal = host.sessionTotal
    val bounce = remember { Animatable(1f) }

    LaunchedEffect(isExpanded) { currentOnExpandedChange.value(isExpanded) }

    BackHandler(enabled = true) { host.close() }

    // The tap sound motif is chosen once when the panel appears; taps replay it
    // instead of re-running the randomizer on every click.
    DisposableEffect(Unit) {
        StarTapSound.prepare()
        onDispose {
            currentOnExpandedChange.value(false)
            host.flush()
            StarTapSound.release()
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .zIndex(20f)
            .testTag("star_game_panel")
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
                    if (isExpanded) Modifier else Modifier.widthIn(max = 620.dp)
                )
                .fillMaxHeight(if (isExpanded) 1f else 0.78f)
                .heightIn(min = 220.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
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
                    // Info button: the leftmost element of the header. Opens a localized
                    // list explaining each of the other header buttons in order
                    // (1: ..., 2: ..., 3: ...) as plain text, without repeating their icons.
                    IconButton(
                        onClick = { showInfoDialog = true },
                        modifier = Modifier.size(40.dp).testTag("star_game_info")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Info,
                            contentDescription = infoText("star.info.button", "Star button help"),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = "Star",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    // Session dismiss: sits left of the expand toggle, matching the
                    // Developer Portal / Workspace Editor header icon button size. Once
                    // tapped the panel stays hidden for the rest of this app session and
                    // only returns after an app restart.
                    IconButton(
                        onClick = { host.dismissForSession() },
                        modifier = Modifier.size(40.dp).testTag("star_game_dismiss")
                    ) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "Hide Star minigame for this session",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = { isExpanded = !isExpanded },
                        modifier = Modifier.size(40.dp).testTag("star_game_expand")
                    ) {
                        Icon(
                            imageVector = _Icons.ExpandGlass,
                            contentDescription = if (isExpanded) "Collapse Star panel" else "Expand Star panel",
                            tint = if (isExpanded) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    IconButton(
                        onClick = { host.close() },
                        modifier = Modifier.size(40.dp).testTag("star_game_close")
                    ) {
                        Icon(imageVector = _Icons.Strip, contentDescription = "Close Star panel")
                    }
                }
                // Full-width rule under the "Star" title and above the star button, the
                // same style as the rule under a heading in the Developer Portal docs.
                com.rvdjv.pawnmc.user_interface.common.SectionRule()

                // The star is the only interactive element in the body: one tap adds one point and starts
                // the bounce on the panel's scope so the tap never waits for the animation to finish.
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("star_game_body"),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(if (isExpanded) 200.dp else 160.dp)
                                .graphicsLayer {
                                    scaleX = bounce.value
                                    scaleY = bounce.value
                                }
                                .pointerInput(Unit) {
                                    detectTapGestures(onTap = {
                                        host.onStarTapped()
                                        // Tap sound: replays the motif chosen once when
                                        // the panel appeared, off the main thread so the
                                        // bounce never waits for audio.
                                        scope.launch(Dispatchers.IO) { StarTapSound.play() }
                                        scope.launch {
                                            bounce.snapTo(0.86f)
                                            bounce.animateTo(
                                                1f,
                                                animationSpec = spring(
                                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                                    stiffness = Spring.StiffnessMediumLow
                                                )
                                            )
                                        }
                                    })
                                }
                                .testTag("star_game_star")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Star,
                                contentDescription = "Tap the star to score",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Text(
                            text = sessionTotal.toString(),
                            style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(top = 16.dp).testTag("star_game_total")
                        )
                    }
                }
            }
        }
    }

    // Localized explanation of the header buttons, in header order (1: dismiss,
    // 2: expand, 3: close). Plain text only: the button's icons are deliberately not
    // repeated here.
    if (showInfoDialog) {
        AlertDialog(
            onDismissRequest = { showInfoDialog = false },
            title = {
                Column {
                    Text(
                        text = infoText("star.info.title", "Star buttons"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    com.rvdjv.pawnmc.user_interface.common.SectionRule()
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    com.rvdjv.pawnmc.user_interface.common.ListFormattedText(
                        text = infoText(
                            "star.info.dismiss",
                            "1: Hide the Star minigame for the rest of this app session. Nothing is written to a file, so it returns after the app is restarted."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    com.rvdjv.pawnmc.user_interface.common.ListFormattedText(
                        text = infoText(
                            "star.info.expand",
                            "2: Expand the Star minigame to full screen, or restore it to the normal panel size."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    com.rvdjv.pawnmc.user_interface.common.ListFormattedText(
                        text = infoText(
                            "star.info.close",
                            "3: Close the Star minigame panel. The session score collected so far is saved when the panel closes."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    com.rvdjv.pawnmc.user_interface.common.ListFormattedText(
                        text = infoText(
                            "star.info.totalstar",
                            "4: The running total is stored as a single file in Documents/PawnMC/compiler/totalstar. Each star adds two to the number in the file name, so a total of 241 stars is stored as 482. Renaming the file does not count as fair; an invalid name resets the total to 0."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showInfoDialog = false }) {
                    Text(infoText("star.info.ok", "Close"))
                }
            }
        )
    }
}
