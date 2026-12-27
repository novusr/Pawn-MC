package com.pocketsamp.server.user_interface.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Environment
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward

import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import com.pocketsamp.server.Locales
import com.pocketsamp.server.user_interface.pocketButtonInfoAction
import com.pocketsamp.server.user_interface._Icons
import com.pocketsamp.server.user_interface.theme.*
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun _Console(
    logs: List<String>,
    onClearLogs: () -> Unit
) {
    val listState = rememberLazyListState()
    val lang = Locales.current
    fun t(key: String): String = Locales.text(lang, key)
    val context = LocalContext.current

    LaunchedEffect(listState) {
        snapshotFlow { listState.layoutInfo.totalItemsCount }
            .distinctUntilChanged()
            .collectLatest { count ->
                if (count > 0) listState.scrollToItem(count - 1)
            }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ServerThemeColors.bg)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                val byteCount = remember(logs) { logs.sumOf { it.toByteArray(Charsets.UTF_8).size } }
                val lastAt = remember(logs) { logs.lastOrNull()?.substringBefore(']')?.removePrefix("[") }
                Text(
                    text = buildString {
                        append("${logs.size} total")
                        append(" · ${formatBytes(byteCount)}")
                        lastAt?.takeIf { it.isNotBlank() }?.let { append(" · last $it") }
                    },
                    fontSize = 12.sp,
                    color = ServerThemeColors.textSecondary,
                    maxLines = 1
                )
                Text(
                    text = t("console.summary.hint"),
                    fontSize = 10.sp,
                    color = ServerThemeColors.textMuted,
                    maxLines = 1
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                ConsoleIconButton(_Icons.CopySlash, "Copy logs", "console.copy", ServerThemeColors.accent) {
                    val joined = logs.joinToString("\n")
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("PocketSAMP log", joined))
                    Toast.makeText(context, t("copy.done"), Toast.LENGTH_SHORT).show()
                }
                ConsoleIconButton(Icons.Filled.ArrowDownward, "Download logs", "console.download", ServerThemeColors.success) {
                    val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
                    val name = "pocketsamp-console-${SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(Date())}.txt"
                    runCatching {
                        val out = File(dir, name)
                        out.parentFile?.mkdirs()
                        out.writeText(logs.joinToString("\n"))
                    }.onSuccess {
                        Toast.makeText(context, name, Toast.LENGTH_LONG).show()
                    }.onFailure {
                        Toast.makeText(context, t("files.operation.failed"), Toast.LENGTH_SHORT).show()
                    }
                }
                ConsoleIconButton(Icons.Default.Close, "Clear logs", "console.clear", ServerThemeColors.danger) { onClearLogs() }
            }
        }

        /*
         * Log card: one flat semi-dark surface, no decorative chrome. A slim
         * scrollbar rides the right edge so long logs can be dragged through
         * without flinging blind.
         *
         * Every line keeps its own colour rule regardless of palette: danger,
         * warn, success and $System accents all resolve against
         * [ServerThemeColors], so the light theme gets dark-text variants instead
         * of plain text. Lines are keyed by index, which makes recomposition
         * deterministic — newly appended rows reuse exact slot colours instead
         * of items drifting into the wrong tint (the "only one or two rows
         * coloured" glitch when logs streamed in fast).
         */
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(12.dp))
                    .background(ServerThemeColors.terminal)
                    .padding(12.dp)
            ) {
                if (logs.isEmpty()) {
                    Text(
                        text = t("console.idle"),
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        color = ServerThemeColors.textMuted,
                        modifier = Modifier.align(Alignment.Center)
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        itemsIndexed(logs, key = { index, _ -> "log-$index" }) { _, line ->
                            /* Colour is decided per-composition from the whole
                             * line so light/dark palettes both always tint it;
                             * keys keep recomposition deterministic (see below). */
                            val lineColor = when {
                                line.contains("error", ignoreCase = true) || line.contains("failed", ignoreCase = true) -> ServerThemeColors.danger
                                line.contains("loaded", ignoreCase = true) || line.contains("success", ignoreCase = true) -> ServerThemeColors.success
                                line.contains("warning", ignoreCase = true) -> ServerThemeColors.warn
                                line.contains("\$System") -> ServerThemeColors.accent
                                else -> ServerThemeColors.textSecondary
                            }

                            Text(
                                text = line,
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                color = lineColor,
                                lineHeight = 17.sp
                            )
                        }
                    }
                }
            }

            /* Vertical scrollbar on the right of the log surface. The track takes a
             * full-height faint bar and the thumb sits on top of it; tapping the
             * track jumps the log to that spot and dragging scrolls continuously -
             * the old weighted-boxes build only painted the position, it could not
             * be used for scrolling. */
            val layoutInfo = listState.layoutInfo
            val totalCount = layoutInfo.totalItemsCount
            val visibleCount = layoutInfo.visibleItemsInfo.size
            var trackHeightPx by remember { mutableStateOf(0) }
            var dragFraction by remember { mutableStateOf(0f) }
            val coroutine = rememberCoroutineScope()
            val density = LocalDensity.current
            if (totalCount > 0 && visibleCount > 0) {
                val first = layoutInfo.visibleItemsInfo.first().index
                val scrollRange = (totalCount - visibleCount).coerceAtLeast(1)
                val progress = (first.toFloat() / scrollRange).coerceIn(0f, 1f)
                val thumbFraction = (visibleCount.toFloat() / totalCount).coerceIn(0.08f, 1f)
                fun fractionAt(y: Float): Float {
                    val span = (trackHeightPx - with(density) { (thumbFraction * trackHeightPx).coerceAtLeast(1f) }.toInt())
                        .coerceAtLeast(1)
                    return ((y - thumbFraction * trackHeightPx / 2f) / span).coerceIn(0f, 1f)
                }
                Box(
                    modifier = Modifier
                        .width(18.dp)
                        .fillMaxHeight()
                        .padding(start = 6.dp, top = 12.dp, bottom = 12.dp)
                        .onSizeChanged { trackHeightPx = it.height }
                        .clip(RoundedCornerShape(6.dp))
                        .background(ServerThemeColors.card)
                        .pointerInput(scrollRange, totalCount) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    dragFraction = fractionAt(offset.y)
                                    coroutine.launch { listState.scrollToItem((dragFraction * scrollRange).roundToInt().coerceAtLeast(0)) }
                                }
                            ) { change, _ ->
                                change.consume()
                            }
                        }
                        .pointerInput(scrollRange) {
                            detectTapGestures { offset ->
                                coroutine.launch { listState.scrollToItem((fractionAt(offset.y) * scrollRange).roundToInt().coerceAtLeast(0)) }
                            }
                        }
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillMaxHeight()
                            .offset(y = with(density) { (progress * (trackHeightPx - thumbFraction * trackHeightPx)).toDp() })
                            .fillMaxWidth(1f)
                            .height(with(density) { (thumbFraction * trackHeightPx).toDp() })
                            .clip(RoundedCornerShape(6.dp))
                            .background(ServerThemeColors.textMuted)
                    ) {}
                }
            }
        }

        /*
         * Passive info panel: a second, "dead" console at the bottom that just
         * reports what the app is running on — device model, Android version,
         * PawnMC/ version and the current timestamp. Nothing here is
         * interactive; it exists so support requests come with context attached.
         */
        DeviceInfoConsole()
    }
}

@Composable
private fun ConsoleIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    id: String,
    tint: Color,
    onClick: () -> Unit
) {
    // Workspace-style circular action: the glyph sits inside a soft circle tinted
    // by the action colour so Copy / Download / Clear read at a glance.
    IconButton(
        onClick = pocketButtonInfoAction(id, label, onClick),
        modifier = Modifier.size(48.dp)
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(androidx.compose.foundation.shape.CircleShape)
                .background(tint.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/** Human-readable byte count for the Console summary line. */
private fun formatBytes(bytes: Int): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "${bytes / 1024} KB"
    else -> String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024.0))
}

@Composable
private fun DeviceInfoConsole() {
    val lang = Locales.current
    fun t(key: String): String = Locales.text(lang, key)

    val details = listOf(
        "MODEL?" to "${Build.MANUFACTURER} ${Build.MODEL}",
        "ANDROID?" to "API ${Build.VERSION.SDK_INT} (${Build.VERSION.RELEASE})",
        "APP?" to "PocketSAMP module · PawnMC host",
        "ABI?" to Build.SUPPORTED_ABIS.joinToString("/"),
        "DATE?" to SimpleDateFormat("EEEE, dd MMMM yyyy — HH:mm:ss z", Locale.getDefault()).format(Date())
    )

    /*
     * Label and value both read against the same terminal surface, so they are
     * given contrast levels that work on both themes: the muted label is still
     * clearly darker than the background on light theme, and the value uses
     * the same textPrimary as the main log body so it never fades away.
     */
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ServerThemeColors.terminal.copy(alpha = 0.55f))
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .verticalScroll(rememberScrollState())
    ) {
        details.forEach { (label, value) ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = label,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    color = Color(0xFFF0F070)
                )
                Text(
                    text = value,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    color = ServerThemeColors.textPrimary,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
        }
    }
}
