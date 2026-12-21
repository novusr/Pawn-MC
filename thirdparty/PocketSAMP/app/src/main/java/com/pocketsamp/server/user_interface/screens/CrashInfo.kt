package com.pocketsamp.server.user_interface.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketsamp.server.Locales
import com.pocketsamp.server.crash_handler.Manager
import com.pocketsamp.server.crash_handler.Report
import com.pocketsamp.server.user_interface.pocketButtonInfoAction
import com.pocketsamp.server.user_interface.theme.*

//
// Loader for PawnMC's shared app-crash database.

/**
 * Reads PawnMC's own app-crash store (`Documents/PawnMC/logs/
 * app_crash_logging.db`) and folds the rows into [com.pocketsamp.server.crash_handler.Report]
 * objects the Crash Info page already knows how to render.
 *
 * The page therefore shows two kinds of history in one place:
 * - crashes intercepted by the embedded PocketSAMP process (its own .txt files), and
 * - crashes of the host app PawnMC itself, recorded in the shared SQLite db.
 *
 * Anything unreadable (no public storage, locked db, mid-write row) degrades to
 * an empty list, never an exception: a crash viewer that crashes is useless.
 */
private fun loadAppCrashReports(context: android.content.Context): List<com.pocketsamp.server.crash_handler.Report> =
    runCatching {
        com.rvdjv.pawnmc.apps_data.data_logging._app_crash_store
            .recentEntries(context, 200)
            .map { entry ->
                com.pocketsamp.server.crash_handler.Report(
                    id = "db_${entry.timestamp}",
                    timestamp = entry.timestamp,
                    formattedDate = java.text.SimpleDateFormat(
                        "yyyy-MM-dd HH:mm:ss", java.util.Locale.getDefault()
                    ).format(java.util.Date(entry.timestamp)),
                    exceptionClass = entry.exceptionClass,
                    message = entry.message.takeIf { it.isNotBlank() },
                    threadName = entry.threadName,
                    deviceInfo = entry.deviceInfo,
                    stackTrace = entry.stackTrace
                )
            }
    }.getOrDefault(emptyList())

@Composable
fun _CrashInfo(
    initialCrashId: String? = null,
    isCrashDialog: Boolean = false,
    onRestartApp: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val lang = Locales.current
    fun t(key: String): String = Locales.text(lang, key)
    var crashes by remember { mutableStateOf<List<Report>>(emptyList()) }
    var selectedReport by remember { mutableStateOf<Report?>(null) }
    var activeSubTab by remember { mutableStateOf(if (initialCrashId != null) 0 else 1) }

    fun refresh() {
        // Two sources, one list: PocketSAMP's own .txt reports plus PawnMC's
        // shared app-crash SQLite store (`Documents/PawnMC/logs/
        // app_crash_logging.db`). The db is loaded best-effort — when it cannot
        // be opened (storage revoked, mid-write) the page still shows the .txt
        // reports instead of crashing.
        val own = Manager.getAllCrashes(context)
        val mirrored = loadAppCrashReports(context)
        // Newest first, and deduplicated by (class, timestamp) so a crash that
        // was both saved as a .txt and mirrored into the db shows once.
        crashes = (own + mirrored)
            .distinctBy { it.exceptionClass to it.timestamp }
            .sortedByDescending { it.timestamp }
        if (selectedReport == null || list.none { it.id == selectedReport?.id }) {
            selectedReport = if (initialCrashId != null) {
                list.find { it.id == initialCrashId } ?: list.firstOrNull()
            } else {
                list.firstOrNull()
            }
        }
    }

    LaunchedEffect(Unit) {
        refresh()
    }

    fun copyToClipboard(text: String, label: String = "Crash Log") {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText(label, text)
        clipboard.setPrimaryClip(clip)
        Toast.makeText(context, t("crash.copied"), Toast.LENGTH_SHORT).show()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ServerThemeColors.bg)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = if (isCrashDialog) ServerThemeColors.danger.copy(alpha = 0.15f) else ServerThemeColors.card),
            border = androidx.compose.foundation.BorderStroke(
                1.dp,
                if (isCrashDialog) ServerThemeColors.danger else ServerThemeColors.cardBorder
            ),
            shape = RoundedCornerShape(12.dp)
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    if (isCrashDialog) {
                        Text(
                            text = t("crash.title.dialog"),
                            color = ServerThemeColors.textPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2
                        )
                    }
                    Text(
                        text = if (isCrashDialog) t("crash.desc.dialog") else t("crash.desc"),
                        color = ServerThemeColors.textSecondary,
                        fontSize = 12.sp
                    )
                }
            }
        }

        TabRow(
            selectedTabIndex = activeSubTab,
            containerColor = ServerThemeColors.surface,
            contentColor = ServerThemeColors.accent,
            divider = {}
        ) {
            Tab(
                selected = activeSubTab == 0,
                onClick = pocketButtonInfoAction("crashes.details", t("crash.tab.detail")) {
                    activeSubTab = 0
                },
                text = { Text(t("crash.tab.detail"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
            )
            Tab(
                selected = activeSubTab == 1,
                onClick = pocketButtonInfoAction("crashes.history", t("crash.tab.history")) {
                    activeSubTab = 1
                },
                text = {
                    Text(
                        t("crash.tab.history").replace("{count}", crashes.size.toString()),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            )
        }

        Box(modifier = Modifier.weight(1f).padding(bottom = 52.dp)) {
            if (activeSubTab == 0) {
                if (selectedReport != null) {
                    CrashDetailView(
                        report = selectedReport!!,
                        isCrashDialog = isCrashDialog,
                        lang = lang,
                        onCopy = { copyToClipboard(Manager.formatForClipboard(selectedReport!!)) },
                        onRestart = onRestartApp,
                        onDelete = {
                            Manager.deleteCrash(context, selectedReport!!.id)
                            refresh()
                            activeSubTab = 1
                        }
                    )
                } else {
                    EmptyCrashState(message = t("crash.empty.detail"))
                }
            } else {
                if (crashes.isNotEmpty()) {
                    CrashHistoryList(
                        crashes = crashes,
                        lang = lang,
                        selectedId = selectedReport?.id,
                        onSelect = { report ->
                            selectedReport = report
                            activeSubTab = 0
                        },
                        onCopy = { report ->
                            copyToClipboard(Manager.formatForClipboard(report))
                        },
                        onDelete = { report ->
                            Manager.deleteCrash(context, report.id)
                            refresh()
                        },
                        onClearAll = {
                            Manager.clearAllCrashes(context)
                            refresh()
                        }
                    )
                } else {
                    EmptyCrashState(message = t("crash.empty.history"))
                }
            }
        }
    }
}

@Composable
private fun CrashDetailView(
    report: Report,
    isCrashDialog: Boolean,
    lang: Locales.Lang,
    onCopy: () -> Unit,
    onRestart: (() -> Unit)?,
    onDelete: () -> Unit
) {
    fun t(key: String): String = Locales.text(lang, key)
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = pocketButtonInfoAction("crashes.copy", t("crash.copy"), onCopy),
                colors = ButtonDefaults.buttonColors(containerColor = ServerThemeColors.accent, contentColor = ServerThemeColors.bg),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(t("crash.copy"), fontWeight = FontWeight.Bold)
            }

            if (onRestart != null) {
                Button(
                    onClick = pocketButtonInfoAction("crashes.restart", t("crash.restart"), onRestart),
                    colors = ButtonDefaults.buttonColors(containerColor = ServerThemeColors.success, contentColor = ServerThemeColors.bg),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(t("crash.restart"), fontWeight = FontWeight.Bold)
                }
            } else {
                OutlinedButton(
                    onClick = pocketButtonInfoAction("crashes.delete", t("crash.delete"), onDelete),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ServerThemeColors.danger),
                    border = androidx.compose.foundation.BorderStroke(1.dp, ServerThemeColors.danger.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(t("crash.delete"), color = ServerThemeColors.danger)
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = ServerThemeColors.card),
            shape = RoundedCornerShape(10.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = report.exceptionClass,
                    color = ServerThemeColors.danger,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                report.message?.let { msg ->
                    Text(
                        text = msg,
                        color = ServerThemeColors.textPrimary,
                        fontSize = 12.sp
                    )
                }
                HorizontalDivider(color = ServerThemeColors.cardBorder, modifier = Modifier.padding(vertical = 4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        t("crash.time").replace("{value}", report.formattedDate),
                        color = ServerThemeColors.textSecondary,
                        fontSize = 11.sp
                    )
                    Text(
                        t("crash.thread").replace("{value}", report.threadName),
                        color = ServerThemeColors.textSecondary,
                        fontSize = 11.sp
                    )
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = ServerThemeColors.surface),
            shape = RoundedCornerShape(10.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(t("crash.device"), color = ServerThemeColors.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = report.deviceInfo,
                    color = ServerThemeColors.textSecondary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        Text(t("crash.stack"), color = ServerThemeColors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(ServerThemeColors.terminal)
                .border(1.dp, ServerThemeColors.cardBorder, RoundedCornerShape(8.dp))
                .padding(12.dp)
                .horizontalScroll(rememberScrollState())
        ) {
            Text(
                text = report.stackTrace,
                color = ServerThemeColors.danger.copy(alpha = 0.85f),
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                lineHeight = 16.sp
            )
        }
    }
}

@Composable
private fun CrashHistoryList(
    crashes: List<Report>,
    selectedId: String?,
    lang: Locales.Lang,
    onSelect: (Report) -> Unit,
    onCopy: (Report) -> Unit,
    onDelete: (Report) -> Unit,
    onClearAll: () -> Unit
) {
    fun t(key: String): String = Locales.text(lang, key)
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = t("crash.total").replace("{count}", crashes.size.toString()),
                color = ServerThemeColors.textSecondary,
                fontSize = 14.sp
            )
            TextButton(
                onClick = pocketButtonInfoAction("crashes.delete_all", t("crash.delete.all"), onClearAll),
                colors = ButtonDefaults.textButtonColors(contentColor = ServerThemeColors.danger)
            ) {
                Text(t("crash.delete.all"), fontSize = 14.sp)
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(crashes) { report ->
                val isSelected = report.id == selectedId
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(
                            onClick = pocketButtonInfoAction(
                                "crashes.select",
                                report.exceptionClass.substringAfterLast('.')
                            ) { onSelect(report) }
                        ),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSelected) ServerThemeColors.card.copy(alpha = 0.9f) else ServerThemeColors.surface
                    ),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        if (isSelected) ServerThemeColors.accent else ServerThemeColors.cardBorder
                    ),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = report.formattedDate,
                            color = ServerThemeColors.warn,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Text(
                            text = report.exceptionClass.substringAfterLast('.'),
                            color = ServerThemeColors.danger,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Text(
                            text = report.message
                                ?: t("crash.thread").replace("{value}", report.threadName),
                            color = ServerThemeColors.textSecondary,
                            fontSize = 14.sp,
                            maxLines = 2
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyCrashState(message: String) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(32.dp)
        ) {
            Text(
                text = message,
                color = ServerThemeColors.textSecondary,
                fontSize = 14.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
    }
}
