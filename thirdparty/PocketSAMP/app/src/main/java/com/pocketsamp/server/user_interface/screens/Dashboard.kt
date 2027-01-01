package com.pocketsamp.server.user_interface.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.pocketsamp.server.Locales
import com.pocketsamp.server.database_handler.DatabaseManager
import com.pocketsamp.server.user_interface.pocketButtonInfoAction
import com.pocketsamp.server.user_interface._Icons
import com.pocketsamp.server.configuration.Reader
import com.pocketsamp.server.configuration._DirectoryManager
import com.pocketsamp.server.service_handler.Status
import com.pocketsamp.server.user_interface.theme.ServerThemeColors
import java.io.File

@Composable
fun _Dashboard(
    status: Status,
    isDbRunning: Boolean,
    lanIp: String,
    onStartServer: () -> Unit,
    onStopServer: () -> Unit,
    lang: Locales.Lang = Locales.Lang.EN,
    onNavigateBack: () -> Unit = {}
) {
    fun t(key: String): String = Locales.text(lang, key)

    val context = LocalContext.current
    var currentServerDir by remember { mutableStateOf(_DirectoryManager.getServerDirectory(context)) }
    var hasStoragePermission by remember { mutableStateOf(_DirectoryManager.hasStoragePermission(context)) }
    var configReloadToken by remember { mutableIntStateOf(0) }
    var showControlPanel by remember { mutableStateOf(false) }
    var dbNames by remember { mutableStateOf<List<String>>(emptyList()) }
    // Total tables (structures) across the databases, or null while MariaDB is not
    // running / the info has not been read yet - shown as "unknown", never as
    // "none", so "not checked" never reads as "checked and empty".
    var dbTableCount by remember { mutableStateOf<Int?>(null) }
    var dbRowCount by remember { mutableStateOf<Long?>(null) }
    var dbSizeBytes by remember { mutableStateOf<Long?>(null) }
    val lifecycleOwner = context as? LifecycleOwner
    val dbManager = remember { DatabaseManager() }

    LaunchedEffect(isDbRunning, configReloadToken) {
        if (!isDbRunning) {
            dbNames = emptyList()
            dbTableCount = null
            dbRowCount = null
            dbSizeBytes = null
            return@LaunchedEffect
        }
        val databases = runCatching { dbManager.listDatabases() }.getOrDefault(emptyList())
        dbNames = databases
        dbTableCount = if (databases.isEmpty()) {
            0
        } else {
            runCatching {
                var total = 0
                databases.forEach { name -> total += dbManager.listTables(name).size }
                total
            }.getOrNull()
        }
        dbRowCount = if (databases.isEmpty()) {
            0L
        } else {
            runCatching {
                databases.sumOf { name ->
                    dbManager.listTables(name).sumOf { table ->
                        dbManager.tableRowCount(name, table)
                    }
                }
            }.getOrNull()
        }
        dbSizeBytes = runCatching {
            databases.sumOf { name -> dbManager.databaseSizeBytes(name) }
        }.getOrNull()
    }

    if (lifecycleOwner != null) {
        DisposableEffect(lifecycleOwner) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    hasStoragePermission = _DirectoryManager.hasStoragePermission(context)
                    currentServerDir = _DirectoryManager.getServerDirectory(context)
                    configReloadToken++
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }
    }

    if (showControlPanel) {
        DatabasePortal(
            isDbRunning = isDbRunning,
            onClose = { showControlPanel = false }
        )
        return
    }

    val isBusy = status == Status.STARTING ||
        status == Status.INITIALIZING ||
        status == Status.STOPPING
    val isRunning = status == Status.RUNNING
    val hasCfg = File(currentServerDir, "server.cfg").isFile
    val serverConfig = remember(currentServerDir, hasCfg, configReloadToken) {
        // Without a file the screen still shows the runner defaults rather than an
        // empty card, and the Start button below stays enabled.
        runCatching { Reader.readOrDefault(currentServerDir) }
    }
    // Live from `server.cfg`; the runner default port is the fallback when the config
    // cannot be read, so the connection cards never show a placeholder dash.
    val serverPort = serverConfig.getOrNull()?.port?.toString()
        ?: com.pocketsamp.server.configuration.Configuration.DEFAULT_PORT.toString()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ServerThemeColors.bg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "PocketSAMP",
                    style = MaterialTheme.typography.titleLarge,
                    color = ServerThemeColors.textPrimary,
                    maxLines = 1
                )
                Text(
                    text = t("tagline"),
                    style = MaterialTheme.typography.bodySmall,
                    color = ServerThemeColors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            ServerStatus(status = status, label = statusLabel(status) { key -> t(key) }, isBusy = isBusy)
        }

        SectionLabel(t("section.server.connection"))
        CardSurface {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                ConnectionAddress(
                    title = t("dash.local.title"),
                    address = "127.0.0.1:$serverPort",
                    note = t("dash.local.note"),
                    copyLabel = t("dash.copy.local"),
                    context = context,
                    copiedMessage = t("copy.done")
                )
                SurfaceDivider()
                ConnectionAddress(
                    title = t("dash.lan.title"),
                    address = "$lanIp:$serverPort",
                    note = t("dash.lan.note"),
                    copyLabel = t("dash.copy.lan"),
                    context = context,
                    copiedMessage = t("copy.done")
                )
            }
        }

        SectionLabel("MySQL/Control Panel")
        CardSurface {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "127.0.0.1:3306",
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                            color = ServerThemeColors.textPrimary
                        )
                    }
                    Text(
                        text = if (isDbRunning) t("db.running") else t("status.offline"),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (isDbRunning) ServerThemeColors.success else ServerThemeColors.textMuted
                    )
                }
                Text(
                    text = t("db.stopped"),
                    style = MaterialTheme.typography.bodySmall,
                    color = ServerThemeColors.textSecondary
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Host: 127.0.0.1 · Port: 3306",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = ServerThemeColors.textSecondary
                    )
                    Text(
                        text = "User: root · Password: (empty)",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = ServerThemeColors.textSecondary
                    )
                    Text(
                        text = buildString {
                            append("Database: ")
                            append(if (!isDbRunning) "unknown" else if (dbNames.isEmpty()) "none" else dbNames.joinToString(", "))
                            append(" · Tables: ${dbTableCount?.toString() ?: "unknown"}")
                            append(" · Rows: ${dbRowCount?.toString() ?: "unknown"}")
                            append(" · Size: ${dbSizeBytes?.let(::formatDatabaseSize) ?: "unknown"}")
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = ServerThemeColors.textSecondary
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = pocketButtonInfoAction(
                            "dashboard.database_control",
                            "Upravlenie"
                        ) { showControlPanel = true },
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Upravlenie", maxLines = 1)
                    }
                }
            }
        }

        Spacer(Modifier.height(2.dp))
        // Simple notice right above the start button: when a start is refused
        // (busy, missing runtime, no folder) the user sees a short reason instead
        // of tapping a button that silently does nothing.
        if (!isBusy && !isRunning) {
            val startBlocker = when {
                !hasStoragePermission -> t("start.blocked.storage")
                !hasCfg -> t("start.blocked.cfg")
                else -> null
            }
            if (startBlocker != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(ServerThemeColors.warn.copy(alpha = 0.10f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(ServerThemeColors.warn)
                    )
                    Text(
                        text = startBlocker,
                        style = MaterialTheme.typography.bodySmall,
                        color = ServerThemeColors.textPrimary
                    )
                }
            }
        }
        Button(
            onClick = pocketButtonInfoAction(
                // The toast names the transition (MEMULAI / STARTING ...) rather than
                // repeating the button caption, so tapping Start reads as "starting".
                if (isRunning) "dashboard.stop" else "dashboard.start",
                if (isRunning) t("action.stop") else t("action.start")
            ) {
                if (isRunning) onStopServer() else onStartServer()
            },
            enabled = !isBusy,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (isRunning) ServerThemeColors.danger else ServerThemeColors.accent,
                contentColor = if (isRunning) Color.White else ServerThemeColors.accentOn
            )
        ) {
            if (isBusy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = ServerThemeColors.textPrimary,
                    strokeWidth = 2.dp
                )
            } else {
                Icon(
                    imageVector = if (isRunning) Icons.Default.Stop else Icons.Default.PlayArrow,
                    contentDescription = null
                )
                Spacer(Modifier.size(8.dp))
                Text(
                    text = if (isRunning) t("action.stop") else t("action.start"),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                )
            }
        }
    }
}

private fun formatDatabaseSize(bytes: Long): String {
    if (bytes < 1_024L) return "$bytes B"
    val kb = bytes / 1_024.0
    if (kb < 1_024.0) return "${"%.1f".format(kb)} KB"
    val mb = kb / 1_024.0
    if (mb < 1_024.0) return "${"%.1f".format(mb)} MB"
    return "${"%.1f".format(mb / 1_024.0)} GB"
}

@Composable
private fun ServerStatus(status: Status, label: String, isBusy: Boolean) {
    val color = when {
        status == Status.RUNNING -> ServerThemeColors.success
        isBusy -> ServerThemeColors.warn
        else -> ServerThemeColors.textMuted
    }
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.12f))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = color,
            maxLines = 1
        )
    }
}

@Composable
private fun SectionLabel(label: String) {
    Text(
        text = label,
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
        color = ServerThemeColors.textPrimary
    )
}

@Composable
private fun CardSurface(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, ServerThemeColors.cardBorder, RoundedCornerShape(16.dp)),
        colors = CardDefaults.cardColors(containerColor = ServerThemeColors.card),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            content()
        }
    }
}

@Composable
private fun ConnectionAddress(
    title: String,
    address: String,
    note: String,
    copyLabel: String,
    context: Context,
    copiedMessage: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = ServerThemeColors.textSecondary
            )
            IconButton(
                onClick = pocketButtonInfoAction(
                    "dashboard.copy_address",
                    copyLabel
                ) {
                    copyToClipboard(context, "SA-MP Server IP", address, "$copiedMessage $address")
                }
            ) {
                Icon(
                    imageVector = _Icons.CopySlash,
                    contentDescription = copyLabel,
                    tint = ServerThemeColors.accent
                )
            }
        }
        Text(
            text = address,
            style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
            color = ServerThemeColors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = note,
            style = MaterialTheme.typography.bodySmall,
            color = ServerThemeColors.textSecondary
        )
    }
}

@Composable
private fun SurfaceDivider() {
    Spacer(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(ServerThemeColors.cardBorder)
    )
}

private fun statusLabel(status: Status, t: (String) -> String): String = when (status) {
    Status.RUNNING -> t("status.online")
    Status.STARTING, Status.INITIALIZING -> t("status.starting")
    Status.STOPPING -> t("status.stopping")
    Status.STOPPED -> t("status.offline")
}

private fun copyToClipboard(context: Context, label: String, value: String, message: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(label, value))
    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
}


