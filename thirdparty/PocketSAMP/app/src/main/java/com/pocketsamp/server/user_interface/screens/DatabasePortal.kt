package com.pocketsamp.server.user_interface.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketsamp.server.Locales
import com.pocketsamp.server.database_handler.DatabaseManager
import com.pocketsamp.server.database_handler.DatabaseOperationEvent
import com.pocketsamp.server.database_handler.DatabasePortalParser
import com.pocketsamp.server.database_handler.QueryResult
import com.pocketsamp.server.database_handler.SqlExporter
import com.pocketsamp.server.service_handler.RuntimeService
import com.pocketsamp.server.user_interface._Icons
import com.pocketsamp.server.user_interface.pocketButtonInfoAction
import com.pocketsamp.server.user_interface.theme.ServerThemeColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.io.Writer

private data class PortalEntry(
    val command: String,
    val output: String,
    val isError: Boolean = false,
    val isDocs: Boolean = false,
    val showPrompt: Boolean = true,
    val table: QueryResult? = null
)

/**
 * Database Developer Portal — PocketSAMP's terminal-style MariaDB control
 * panel, opened from the Dashboard's `MySQL/Control` section.
 *
 * Shape follows PawnMC's editor Developer Portal (docs-first console, 3x3
 * suggestion grid, quoted-argument tokenizer, typo hints, copy / download
 * buttons), while every command runs against [DatabaseManager]: a small set
 * of built-ins, and everything else is forwarded verbatim as SQL.
 */
@Composable
fun DatabasePortal(
    isDbRunning: Boolean,
    onClose: () -> Unit,
    lang: Locales.Lang = Locales.current
) {
    fun t(key: String): String = Locales.text(lang, key)
    fun tr(key: String, vararg args: Pair<String, String>): String {
        var text = t(key)
        for ((name, value) in args) text = text.replace("{$name}", value)
        return text
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val scrollState = rememberScrollState()
    val dbManager = remember { DatabaseManager() }
    val entries = remember { mutableStateListOf<PortalEntry>() }

    var input by remember { mutableStateOf("") }
    var isRunning by remember { mutableStateOf(false) }
    var statusLine by remember { mutableStateOf("") }
    var activeDb by remember { mutableStateOf<String?>(null) }
    var tableCount by remember { mutableStateOf<Int?>(null) }
    var pendingDrop by remember { mutableStateOf<String?>(null) }
    var showExportDialog by remember { mutableStateOf(false) }
    var pendingExportOptions by remember { mutableStateOf(SqlExporter.Options.SCHEMA_AND_DATA) }
    var pendingExportDb by remember { mutableStateOf<String?>(null) }

    fun appendOutput(entry: PortalEntry) {
        entries.add(entry)
        while (entries.size > MAX_TRANSCRIPT_ENTRIES) entries.removeAt(0)
    }

    fun updateStatus(online: Boolean) {
        statusLine = t(if (online) "portal.status.connected" else "portal.status.offline")
        if (!online) {
            // Connection lost: never leave the active database stale.
            activeDb = null
            tableCount = null
        }
    }

    fun refreshState() {
        scope.launch {
            val online = dbManager.checkServerConnection().available
            updateStatus(online)
            if (online) {
                val dbs = dbManager.listDatabases()
                // Never leave a stale active database after a drop or reset.
                if (activeDb != null && activeDb !in dbs) activeDb = null
                if (activeDb == null && dbs.isNotEmpty()) activeDb = dbs.first()
                activeDb?.let { db ->
                    tableCount = dbManager.listTables(db).size
                } ?: run { tableCount = null }
            }
        }
    }

    // SAF import launcher: MIME types narrow to SQL where providers support it,
    // with `*/*` fallback because many document providers register no SQL MIME.
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val targetDb = activeDb
        if (uri == null) return@rememberLauncherForActivityResult // picker cancelled, not an error
        if (isRunning) return@rememberLauncherForActivityResult
        isRunning = true
        scope.launch {
            // File access on the SAF provider (query, open, read) runs on IO so
            // the UI thread is never blocked by slow document providers.
            val displayName = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val column = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                            if (column >= 0) cursor.getString(column) else null
                        } else null
                    }
                }.getOrNull()
            } ?: uri.lastPathSegment ?: "script.sql"
            appendOutput(PortalEntry("import", tr("portal.import.file", "name" to displayName), showPrompt = false))
            statusLine = t("portal.importing")
            // (ok, message, reachable) - reachable=false when MariaDB could not be reached,
            // which also updates the connection status.
            val outcome = withContext(Dispatchers.IO) {
                val stream = runCatching { context.contentResolver.openInputStream(uri) }.getOrNull()
                if (stream == null) {
                    Triple(false, t("portal.import.open.failed"), true)
                } else if (!dbManager.checkServerConnection().available) {
                    stream.close()
                    Triple(false, t("portal.error.offline"), false)
                } else {
                    stream.use { raw ->
                        val (ok, message) = dbManager.importSql(
                            targetDb,
                            InputStreamReader(raw, Charsets.UTF_8)
                        ) { event ->
                            when (event) {
                                is DatabaseOperationEvent.ImportStatement -> scope.launch(Dispatchers.Main) {
                                    statusLine = tr("portal.import.progress", "index" to event.index.toString())
                                }
                                // A `USE`/`CREATE DATABASE` inside the dump changes the
                                // import context; keep the portal's active database in
                                // sync so the UI never points at a stale database.
                                is DatabaseOperationEvent.ImportContext -> scope.launch(Dispatchers.Main) {
                                    activeDb = event.database
                                }
                                else -> Unit
                            }
                        }
                        Triple(ok, message, true)
                    }
                }
            }
            updateStatus(outcome.third)
            statusLine = t(if (outcome.third) "portal.status.connected" else "portal.status.offline")
            appendOutput(PortalEntry("", outcome.second, isError = !outcome.first, showPrompt = false))
            if (outcome.first) {
                activeDb?.let { db -> tableCount = runCatching { dbManager.listTables(db).size }.getOrNull() }
            }
            isRunning = false
        }
    }

    // SAF export launcher: the system "Save as" picker creates the `.sql` file;
    // the dump streams straight into the returned output stream.
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/sql")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult // cancelled
        if (isRunning) return@rememberLauncherForActivityResult
        val options = pendingExportOptions
        val targetDb = pendingExportDb
        isRunning = true
        appendOutput(
            PortalEntry(
                "export",
                tr("portal.export.start", "name" to (uri.lastPathSegment ?: SqlExporter.defaultFileName(targetDb))),
                showPrompt = false
            )
        )
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                val stream = runCatching { context.contentResolver.openOutputStream(uri) }.getOrNull()
                if (stream == null) {
                    false to t("portal.export.open.failed")
                } else {
                    stream.use { output ->
                        try {
                            val writer: Writer = BufferedWriter(OutputStreamWriter(output, Charsets.UTF_8))
                            dbManager.exportSql(targetDb, options, writer) { event ->
                                if (event is DatabaseOperationEvent.ExportTable) {
                                    scope.launch(Dispatchers.Main) {
                                        statusLine = tr(
                                            "portal.export.progress",
                                            "database" to event.database,
                                            "table" to event.table
                                        )
                                    }
                                }
                            }
                        } catch (e: Throwable) {
                            false to (e.message ?: t("db.error.export"))
                        }
                    }
                }
            }
            appendOutput(PortalEntry("", result.second, isError = !result.first, showPrompt = false))
            statusLine = t("portal.status.connected")
            isRunning = false
        }
    }

    // Opening the portal fills the console with the docs page so it never
    // starts empty; the docs entry hides the `% docs` prompt like the editor.
    LaunchedEffect(Unit) {
        refreshState()
        if (entries.isEmpty()) {
            appendOutput(
                PortalEntry(
                    command = "docs",
                    output = docsContent(lang),
                    isDocs = true,
                    showPrompt = false
                )
            )
        }
    }

    LaunchedEffect(entries.size, isRunning) {
        if (!isRunning) runCatching { scrollState.animateScrollTo(scrollState.maxValue) }
    }

    fun transcriptText(): String = entries.joinToString("\n\n") { entry ->
        val body = if (entry.table != null) renderTableText(entry.table) else entry.output
        if (entry.showPrompt) "% ${entry.command}\n$body" else body
    }.trim()

    fun runStatus(commandLine: String) {
        isRunning = true
        scope.launch {
            val connection = dbManager.checkServerConnection()
            updateStatus(connection.available)
            val dbs = if (connection.available) dbManager.listDatabases() else emptyList()
            if (connection.available) {
                if (activeDb != null && activeDb !in dbs) activeDb = null
                if (activeDb == null && dbs.isNotEmpty()) activeDb = dbs.first()
            }
            val lines = buildString {
                appendLine(t(if (connection.available) "portal.status.connected" else "portal.status.offline"))
                appendLine(
                    tr("portal.status.engine", "state" to (if (isDbRunning) t("db.running") else t("status.offline")))
                )
                if (connection.available) {
                    appendLine(tr("portal.status.active", "database" to (activeDb ?: t("portal.status.none"))))
                    append(tr("portal.status.databases", "list" to dbs.joinToString(", ")))
                }
            }.trim()
            appendOutput(PortalEntry(commandLine, lines, isError = !connection.available))
            isRunning = false
        }
    }

    fun runTables(commandLine: String) {
        val db = activeDb
        if (db == null) {
            appendOutput(PortalEntry(commandLine, t("portal.error.no.active"), isError = true))
            return
        }
        isRunning = true
        scope.launch {
            val online = dbManager.checkServerConnection().available
            updateStatus(online)
            if (!online) {
                appendOutput(PortalEntry(commandLine, t("portal.error.offline"), isError = true))
                isRunning = false
                return@launch
            }
            val tables = dbManager.listTables(db)
            tableCount = tables.size
            val output = if (tables.isEmpty()) t("portal.tables.empty") else tables.joinToString("\n")
            appendOutput(PortalEntry(commandLine, output))
            isRunning = false
        }
    }

    fun runUse(commandLine: String, tokens: List<String>) {
        val name = tokens.getOrNull(1)?.let { DatabasePortalParser.normalizeDatabaseName(it) }
        if (tokens.size != 2 || name.isNullOrBlank()) {
            appendOutput(PortalEntry(commandLine, t("portal.use.usage"), isError = true))
            return
        }
        isRunning = true
        scope.launch {
            val online = dbManager.checkServerConnection().available
            updateStatus(online)
            if (!online) {
                appendOutput(PortalEntry(commandLine, t("portal.error.offline"), isError = true))
                isRunning = false
                return@launch
            }
            val dbs = dbManager.listDatabases()
            if (name !in dbs) {
                appendOutput(
                    PortalEntry(commandLine, tr("portal.use.not.found", "name" to name), isError = true)
                )
                isRunning = false
                return@launch
            }
            activeDb = name
            tableCount = dbManager.listTables(name).size
            appendOutput(
                PortalEntry(
                    commandLine,
                    tr("portal.use.ok", "name" to name, "tables" to (tableCount ?: 0).toString())
                )
            )
            isRunning = false
        }
    }

    fun runCreate(commandLine: String, tokens: List<String>) {
        val name = tokens.getOrNull(1)?.let { DatabasePortalParser.normalizeDatabaseName(it) }
        if (tokens.size != 2 || name.isNullOrBlank()) {
            appendOutput(PortalEntry(commandLine, t("portal.create.usage"), isError = true))
            return
        }
        if (!DatabasePortalParser.isValidDatabaseName(name)) {
            appendOutput(PortalEntry(commandLine, t("portal.error.name"), isError = true))
            return
        }
        isRunning = true
        scope.launch {
            val online = dbManager.checkServerConnection().available
            updateStatus(online)
            if (!online) {
                appendOutput(PortalEntry(commandLine, t("portal.error.offline"), isError = true))
                isRunning = false
                return@launch
            }
            val (ok, message) = dbManager.createDatabase(name)
            if (ok) {
                activeDb = name
                tableCount = dbManager.listTables(name).size
            }
            appendOutput(PortalEntry(commandLine, message, isError = !ok))
            isRunning = false
        }
    }

    fun runDrop(commandLine: String, tokens: List<String>) {
        val name = tokens.getOrNull(1)?.let { DatabasePortalParser.normalizeDatabaseName(it) }
        if (tokens.size != 2 || name.isNullOrBlank()) {
            appendOutput(PortalEntry(commandLine, t("portal.drop.usage"), isError = true))
            return
        }
        if (!DatabasePortalParser.isValidDatabaseName(name)) {
            appendOutput(PortalEntry(commandLine, t("portal.error.name"), isError = true))
            return
        }
        // Destructive command: confirm before doing anything.
        pendingDrop = name
    }

    fun runSay(commandLine: String, tokens: List<String>) {
        val text = tokens.drop(1).joinToString(" ").trim()
        if (text.isEmpty()) {
            appendOutput(PortalEntry(commandLine, t("portal.say.usage"), isError = true))
            return
        }
        // Only appends to the PocketSAMP Console feed: no RCON, no server
        // process, no server_log.txt write.
        RuntimeService.appendLog(text)
        appendOutput(PortalEntry(commandLine, tr("portal.say.ok", "text" to text)))
    }

    fun launchImport(commandLine: String, tokens: List<String>) {
        if (tokens.size > 2) {
            appendOutput(PortalEntry(commandLine, t("portal.import.usage"), isError = true))
            return
        }
        val requestedDb = tokens.getOrNull(1)?.takeIf { it.isNotBlank() }
            ?.let { DatabasePortalParser.normalizeDatabaseName(it) }
        if (requestedDb != null && !DatabasePortalParser.isValidDatabaseName(requestedDb)) {
            appendOutput(PortalEntry(commandLine, t("portal.error.name"), isError = true))
            return
        }
        if (requestedDb != null) activeDb = requestedDb
        // A dump may create and select its own databases via CREATE DATABASE / USE,
        // so an import is still allowed when no database is active yet; the
        // portal target is then null and the script's own USE sets the context.
        // `import <name>` was validated above and switches the active database.
        runCatching {
            importLauncher.launch(arrayOf("application/sql", "text/plain", "*/*"))
        }.onFailure {
            appendOutput(PortalEntry(commandLine, t("portal.import.unavailable"), isError = true))
        }
    }

    fun launchExport(commandLine: String, tokens: List<String>) {
        if (tokens.size > 2) {
            appendOutput(PortalEntry(commandLine, t("portal.export.usage"), isError = true))
            return
        }
        val mode = tokens.getOrNull(1)?.lowercase()
        when (mode) {
            null -> {
                showExportDialog = true
                return
            }
            "schema" -> {
                if (activeDb == null) {
                    appendOutput(PortalEntry(commandLine, t("portal.error.no.active"), isError = true))
                    return
                }
                pendingExportOptions = SqlExporter.Options(includeData = false, allDatabases = false)
                pendingExportDb = activeDb
            }
            "data" -> {
                if (activeDb == null) {
                    appendOutput(PortalEntry(commandLine, t("portal.error.no.active"), isError = true))
                    return
                }
                pendingExportOptions = SqlExporter.Options(includeData = true, allDatabases = false)
                pendingExportDb = activeDb
            }
            "all" -> {
                pendingExportOptions = SqlExporter.Options(includeData = true, allDatabases = true)
                pendingExportDb = null
            }
            else -> {
                appendOutput(PortalEntry(commandLine, t("portal.export.usage"), isError = true))
                return
            }
        }
        runCatching {
            exportLauncher.launch(SqlExporter.defaultFileName(pendingExportDb))
        }.onFailure {
            appendOutput(PortalEntry(commandLine, t("portal.export.unavailable"), isError = true))
        }
    }

    fun runSql(commandLine: String) {
        isRunning = true
        val startedAt = System.nanoTime()
        scope.launch {
            val online = dbManager.checkServerConnection().available
            updateStatus(online)
            if (!online) {
                appendOutput(PortalEntry(commandLine, t("portal.error.offline"), isError = true))
                isRunning = false
                return@launch
            }
            val result = dbManager.executeQuery(activeDb, commandLine)
            isRunning = false
            if (result.error != null) {
                // Near-miss typo hint: when the whole line is one word close to a
                // built-in command, MariaDB fails because the word is not valid
                // SQL - point at the likely command without changing the query.
                val firstWord = commandLine.trim().substringBefore(' ')
                val hint = if (!commandLine.trim().contains(' ')) {
                    DatabasePortalParser.nearMisses(firstWord)
                        .filter { it != firstWord.lowercase() }
                        .takeIf { it.isNotEmpty() }
                } else null
                val message = buildString {
                    append(tr("portal.sql.error", "message" to result.error))
                    if (hint != null) {
                        append("\n")
                        append(tr("portal.sql.typo", "suggestions" to hint.joinToString(", ")))
                    }
                }
                appendOutput(PortalEntry(commandLine, message, isError = true))
                return@launch
            }
            val duration = result.durationMs.takeIf { it > 0 } ?: ((System.nanoTime() - startedAt) / 1_000_000L)
            if (result.isSelect) {
                val summary = buildString {
                    append(tr("portal.sql.rows", "count" to result.rows.size.toString()))
                    if (result.omittedRows > 0) {
                        append(" — ")
                        append(tr("portal.sql.omitted", "count" to result.omittedRows.toString()))
                    }
                    append(" · ")
                    append(tr("portal.sql.duration", "ms" to duration.toString()))
                }
                appendOutput(PortalEntry(commandLine, summary, table = result))
            } else {
                appendOutput(
                    PortalEntry(
                        commandLine,
                        tr("portal.sql.affected", "count" to result.affectedRows.toString(), "ms" to duration.toString())
                    )
                )
            }
        }
    }

    fun submit(commandLine: String = input.trim()) {
        if (commandLine.isEmpty() || isRunning) return
        input = ""
        focusManager.clearFocus()
        keyboard?.hide()

        val tokens = DatabasePortalParser.tokenize(commandLine)
        if (tokens == null) {
            appendOutput(PortalEntry(commandLine, t("portal.error.quote"), isError = true))
            return
        }
        val command = DatabasePortalParser.resolveCommand(commandLine)
        if (command == null) {
            // Unknown first word, or `CREATE TABLE`/`DROP TABLE`: forward the
            // whole line verbatim as SQL.
            runSql(commandLine)
            return
        }
        when (command) {
            "help" -> appendOutput(PortalEntry(commandLine, DatabasePortalParser.commandHelp(lang.name)))
            "docs" -> appendOutput(PortalEntry(commandLine, docsContent(lang), isDocs = true))
            "clear" -> entries.clear()
            "status" -> runStatus(commandLine)
            "tables" -> runTables(commandLine)
            "use" -> runUse(commandLine, tokens)
            "create" -> runCreate(commandLine, tokens)
            "drop" -> runDrop(commandLine, tokens)
            "say" -> runSay(commandLine, tokens)
            "import" -> launchImport(commandLine, tokens)
            "export" -> launchExport(commandLine, tokens)
            else -> runSql(commandLine)
        }
    }

    BackHandler(enabled = true) { onClose() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ServerThemeColors.bg)
            .imePadding()
    ) {
        // Header toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = pocketButtonInfoAction("dbportal.close", t("back.to.pawnmc"), onClose),
                modifier = Modifier.size(38.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = t("back.to.pawnmc"),
                    tint = ServerThemeColors.textPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = t("portal.title"),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ServerThemeColors.textPrimary,
                    maxLines = 1
                )
                Text(
                    text = buildString {
                        append(if (statusLine.isEmpty()) t("portal.status.checking") else statusLine)
                        append(" · ")
                        append(activeDb ?: t("portal.status.none"))
                        tableCount?.let { append(" · ${tr("db.tables", "count" to it.toString())}") }
                    },
                    fontSize = 10.sp,
                    color = ServerThemeColors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = pocketButtonInfoAction("dbportal.refresh", t("db.refresh")) { refreshState() },
                modifier = Modifier.size(38.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = t("db.refresh"),
                    tint = ServerThemeColors.accent
                )
            }
            IconButton(
                onClick = pocketButtonInfoAction("dbportal.download", t("portal.download")) {
                    if (activeDb == null) {
                        appendOutput(PortalEntry("", t("portal.error.no.active"), isError = true))
                    } else {
                        pendingExportOptions = SqlExporter.Options(includeData = true, allDatabases = false)
                        pendingExportDb = activeDb
                        runCatching {
                            exportLauncher.launch(SqlExporter.defaultFileName(activeDb))
                        }.onFailure {
                            appendOutput(PortalEntry("", t("portal.export.unavailable"), isError = true))
                        }
                    }
                },
                enabled = !isRunning,
                modifier = Modifier.size(38.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Download,
                    contentDescription = t("portal.download"),
                    tint = ServerThemeColors.accent
                )
            }
            IconButton(
                onClick = pocketButtonInfoAction("dbportal.copy", t("portal.copy")) {
                    val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                        as? android.content.ClipboardManager
                    clipboard?.setPrimaryClip(
                        android.content.ClipData.newPlainText("Database Developer Portal", transcriptText())
                    )
                    android.widget.Toast.makeText(
                        context, t("portal.copy.done"), android.widget.Toast.LENGTH_SHORT
                    ).show()
                },
                enabled = !isRunning && entries.isNotEmpty(),
                modifier = Modifier.size(38.dp)
            ) {
                Icon(
                    imageVector = _Icons.CopySlash,
                    contentDescription = t("portal.copy"),
                    tint = ServerThemeColors.accent
                )
            }
        }

        // Console output
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .verticalScroll(scrollState)
                .padding(vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            entries.forEachIndexed { index, entry ->
                if (entry.showPrompt) {
                    Text(
                        text = "% ${entry.command}",
                        color = ServerThemeColors.accent,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(top = if (index == 0) 0.dp else 6.dp)
                    )
                }
                when {
                    entry.isDocs -> DocsText(entry.output)
                    entry.table != null -> {
                        QueryResultView(entry.table)
                        if (entry.output.isNotEmpty()) {
                            Text(
                                text = entry.output,
                                color = ServerThemeColors.textMuted,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                    else -> Text(
                        text = entry.output,
                        color = if (entry.isError) ServerThemeColors.danger else ServerThemeColors.textPrimary,
                        fontSize = 11.sp,
                        fontFamily = if (entry.isError) FontFamily.Default else FontFamily.Monospace
                    )
                }
            }
            if (isRunning) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = statusLine.ifEmpty { t("portal.running") },
                        fontSize = 11.sp,
                        color = ServerThemeColors.textMuted
                    )
                }
            }
        }

        // Suggestion grid: the 3x3 command grid when empty, inline matches while typing.
        val suggestions = DatabasePortalParser.suggestions(input)
        val gridCells = if (input.isBlank()) DatabasePortalParser.commandGrid() else suggestions
        if (gridCells.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                gridCells.chunked(DatabasePortalParser.SUGGESTION_COLUMNS).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        row.forEach { cell ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(ServerThemeColors.card)
                                    .border(1.dp, ServerThemeColors.cardBorder, RoundedCornerShape(8.dp))
                                    .clickable(enabled = !isRunning) {
                                        if (cell.contains(' ')) {
                                            input = cell
                                        } else {
                                            submit(cell)
                                        }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = cell,
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = ServerThemeColors.textSecondary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "%",
                color = ServerThemeColors.accent,
                fontSize = 16.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(end = 8.dp)
            )
            OutlinedTextField(
                value = input,
                onValueChange = { input = it.take(4000) },
                modifier = Modifier.weight(1f),
                singleLine = true,
                enabled = !isRunning,
                shape = CircleShape,
                placeholder = {
                    Text(
                        t("portal.input.placeholder"),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { submit() }),
                textStyle = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = FontFamily.Monospace,
                    color = ServerThemeColors.textPrimary
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ServerThemeColors.accent,
                    unfocusedBorderColor = ServerThemeColors.cardBorder,
                    focusedContainerColor = ServerThemeColors.card,
                    unfocusedContainerColor = ServerThemeColors.card
                )
            )
            IconButton(
                onClick = pocketButtonInfoAction("dbportal.run", t("portal.run")) { submit() },
                enabled = !isRunning && input.isNotBlank()
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = t("portal.run"),
                    tint = ServerThemeColors.accent
                )
            }
        }
    }

    // Destructive `drop` confirmation dialog.
    pendingDrop?.let { name ->
        AlertDialog(
            onDismissRequest = { pendingDrop = null },
            containerColor = ServerThemeColors.card,
            titleContentColor = ServerThemeColors.textPrimary,
            textContentColor = ServerThemeColors.textSecondary,
            title = {
                Text(t("portal.drop.confirm.title"), fontSize = 16.sp, fontWeight = FontWeight.Bold)
            },
            text = {
                Text(text = tr("portal.drop.confirm.body", "name" to name), fontSize = 12.sp)
            },
            confirmButton = {
                TextButton(
                    onClick = pocketButtonInfoAction("dbportal.drop.confirm", t("portal.drop.confirm.yes")) {
                        val target = name
                        pendingDrop = null
                        isRunning = true
                        scope.launch {
                            val online = dbManager.checkServerConnection().available
                            updateStatus(online)
                            if (!online) {
                                appendOutput(PortalEntry("drop $target", t("portal.error.offline"), isError = true))
                                isRunning = false
                                return@launch
                            }
                            val (ok, message) = dbManager.dropDatabase(target)
                            if (ok && activeDb == target) {
                                activeDb = null
                                tableCount = null
                            }
                            appendOutput(PortalEntry("drop $target", message, isError = !ok))
                            isRunning = false
                        }
                    }
                ) {
                    Text(t("portal.drop.confirm.yes"), color = ServerThemeColors.danger)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = pocketButtonInfoAction("dbportal.drop.cancel", t("portal.drop.confirm.no")) {
                        pendingDrop = null
                    }
                ) {
                    Text(t("portal.drop.confirm.no"), color = ServerThemeColors.textSecondary)
                }
            }
        )
    }

    // Export options dialog: schema/data and current/all.
    if (showExportDialog) {
        val currentDb = activeDb
        var schemaOnly by remember { mutableStateOf(false) }
        var allDatabases by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            containerColor = ServerThemeColors.card,
            titleContentColor = ServerThemeColors.textPrimary,
            textContentColor = ServerThemeColors.textSecondary,
            title = {
                Text(t("portal.export.dialog.title"), fontSize = 16.sp, fontWeight = FontWeight.Bold)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(t("portal.export.dialog.body"), fontSize = 12.sp)
                    OptionRow(
                        label = t("portal.export.option.schema"),
                        selected = schemaOnly,
                        onClick = { schemaOnly = true }
                    )
                    OptionRow(
                        label = t("portal.export.option.schema.data"),
                        selected = !schemaOnly,
                        onClick = { schemaOnly = false }
                    )
                    OptionRow(
                        label = t("portal.export.option.current"),
                        selected = !allDatabases,
                        enabled = currentDb != null,
                        onClick = { allDatabases = false }
                    )
                    OptionRow(
                        label = t("portal.export.option.all"),
                        selected = allDatabases,
                        onClick = { allDatabases = true }
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = pocketButtonInfoAction("dbportal.export.confirm", t("portal.export.confirm")) {
                        showExportDialog = false
                        pendingExportOptions = SqlExporter.Options(
                            includeData = !schemaOnly,
                            allDatabases = allDatabases
                        )
                        pendingExportDb = if (allDatabases) null else currentDb
                        if (!allDatabases && currentDb == null) {
                            appendOutput(PortalEntry("export", t("portal.error.no.active"), isError = true))
                        } else {
                            runCatching {
                                exportLauncher.launch(SqlExporter.defaultFileName(pendingExportDb))
                            }.onFailure {
                                appendOutput(PortalEntry("export", t("portal.export.unavailable"), isError = true))
                            }
                        }
                    }
                ) {
                    Text(
                        t("portal.export.confirm"),
                        color = ServerThemeColors.accent,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = pocketButtonInfoAction("dbportal.export.cancel", t("perm.close")) {
                        showExportDialog = false
                    }
                ) {
                    Text(t("perm.close"), color = ServerThemeColors.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun OptionRow(
    label: String,
    selected: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) ServerThemeColors.accent.copy(alpha = 0.14f) else ServerThemeColors.bg)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(
                    when {
                        !enabled -> ServerThemeColors.textMuted.copy(alpha = 0.4f)
                        selected -> ServerThemeColors.accent
                        else -> ServerThemeColors.cardBorder
                    }
                )
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = label,
            fontSize = 12.sp,
            color = if (enabled) ServerThemeColors.textPrimary else ServerThemeColors.textMuted
        )
    }
}

/** Renders a portal table result: header row, up to 200 rows, then the summary. */
@Composable
private fun QueryResultView(result: QueryResult) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(ServerThemeColors.terminal)
            .horizontalScroll(rememberScrollState())
            .padding(8.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            result.columns.forEach { column ->
                Text(
                    text = column,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    color = ServerThemeColors.accent,
                    modifier = Modifier.widthIn(min = 60.dp),
                    maxLines = 1
                )
            }
        }
        Spacer(Modifier.size(4.dp))
        result.rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                row.forEach { cell ->
                    Text(
                        text = cell,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        color = ServerThemeColors.textSecondary,
                        modifier = Modifier.widthIn(min = 60.dp),
                        maxLines = 1
                    )
                }
            }
        }
        if (result.omittedRows > 0) {
            Spacer(Modifier.size(4.dp))
            Text(
                text = Locales.text(Locales.current, "portal.sql.omitted")
                    .replace("{count}", result.omittedRows.toString()),
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                color = ServerThemeColors.warn
            )
        }
    }
}

/** Plain-text rendering of a table result, used by the copy action. */
private fun renderTableText(result: QueryResult): String {
    if (result.columns.isEmpty()) return ""
    val builder = StringBuilder()
    builder.append(result.columns.joinToString(" | ")).append('\n')
    result.columns.forEach { builder.append("----").append(' ') }
    builder.append('\n')
    result.rows.forEach { row -> builder.append(row.joinToString(" | ")).append('\n') }
    if (result.omittedRows > 0) {
        builder.append("... ${result.omittedRows} rows omitted\n")
    }
    return builder.toString().trimEnd()
}

/** Renders the portal's `docs` page in a card, block by block. */
@Composable
private fun DocsText(markdown: String) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, ServerThemeColors.cardBorder, RoundedCornerShape(12.dp)),
        colors = CardDefaults.cardColors(containerColor = ServerThemeColors.card),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            markdown.split("\n\n").forEach { block ->
                val trimmed = block.trim()
                if (trimmed.isEmpty()) return@forEach
                when {
                    trimmed.startsWith("# ") -> Text(
                        text = trimmed.removePrefix("# "),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = ServerThemeColors.textPrimary
                    )
                    trimmed.startsWith("## ") -> Text(
                        text = trimmed.removePrefix("## "),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ServerThemeColors.accent,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    trimmed.startsWith("- ") -> {
                        trimmed.lines().filter { it.isNotBlank() }.forEach { line ->
                            val content = line.trimStart().removePrefix("- ")
                            Text(
                                text = "• $content",
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                color = ServerThemeColors.textSecondary
                            )
                        }
                    }
                    trimmed.startsWith("```") -> {
                        val code = trimmed.lines()
                            .drop(1)
                            .dropLastWhile { it.trim().isEmpty() || it.trim() == "```" || it.trim().startsWith("```") }
                            .joinToString("\n")
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(ServerThemeColors.terminal)
                                .padding(8.dp)
                        ) {
                            Text(
                                text = code,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                color = ServerThemeColors.textSecondary
                            )
                        }
                    }
                    else -> Text(
                        text = trimmed,
                        fontSize = 11.sp,
                        color = ServerThemeColors.textSecondary
                    )
                }
            }
        }
    }
}

/**
 * The portal's `docs` content in the five PocketSAMP languages.
 *
 * Shown before the first command runs; describes only what the implementation
 * actually does (including the export/import limits and destructive SQL).
 */
private fun docsContent(lang: Locales.Lang): String = when (lang) {
    Locales.Lang.ID -> """
# Database Developer Portal

Portal ini adalah console administrasi MariaDB milik PocketSAMP. Gunakan untuk mengelola database, menjalankan SQL, impor/ekspor script SQL, dan menulis pesan ke Console PocketSAMP.

## Cara Menjalankan Perintah

Ketik perintah di kolom input lalu kirim. Perintah bawaan tidak case-sensitive dan mendukung argumen berspasi dengan tanda kutip.

## Perintah Bawaan

- `help` — menampilkan daftar perintah.
- `docs` — menampilkan dokumentasi ini.
- `clear` — membersihkan output console.
- `status` — status MariaDB, koneksi aktif, dan daftar database.
- `import [nama]` — membuka file picker Android untuk memilih file `.sql`; database tujuan adalah database aktif atau `nama`.
- `export [schema|data|all]` — mengekspor schema, data, atau seluruh database pengguna ke file `.sql`.
- `create <nama>` — membuat database baru.
- `drop <nama>` — menghapus database (meminta konfirmasi).
- `use <nama>` — memilih database aktif.
- `tables` — menampilkan tabel database aktif.
- `say "teks"` — menulis pesan ke feed Console PocketSAMP, tanpa RCON dan tanpa `server_log.txt`.

## SQL Passthrough

Semua input yang bukan perintah bawaan dikirim apa adanya sebagai SQL ke MariaDB dengan database aktif. SQL dieksekusi dengan privilege koneksi lokal (`root`, tanpa password). Statement seperti `DROP`, `TRUNCATE`, `DELETE`, `GRANT`, `REVOKE`, `KILL`, dan `RESET` langsung memengaruhi database; tidak ada sandbox atau rollback otomatis.

## Contoh

```text
status
create pawnmc
use pawnmc
CREATE TABLE users (id INT PRIMARY KEY, name VARCHAR(50))
INSERT INTO users (id, name) VALUES (1, 'Alice')
SELECT * FROM users
tables
say "Database berhasil diinisialisasi"
import pawnmc
export data
export
```

## Hasil Query

Query yang menghasilkan tabel menampilkan nama kolom, baris, jumlah baris, dan waktu eksekusi. Tampilan dibatasi 200 baris; baris sisanya ditulis sebagai `... N rows omitted`.

## Impor dan Ekspor

Impor memakai Android Storage Access Framework (`OpenDocument`) dan menjalankan script di background. Importer menangani semicolon dalam string, statement multi-line, komentar SQL, `DELIMITER`, procedure, trigger, `CREATE DATABASE`, dan `USE`. Ekspor memakai `CreateDocument`; schema tabel diambil dari `SHOW CREATE TABLE`/`SHOW CREATE VIEW`, tabel diurutkan berdasarkan foreign key, lalu view, trigger, dan event. Data ditulis sebagai `INSERT` bertahap. Database sistem (`mysql`, `information_schema`, `performance_schema`, `sys`) tidak ikut saat mengekspor semua database. Stored procedure/function, tablespace, sequence, dan definisi privilege user belum diekspor.

## Batasan

Tidak ada shell, pipe, atau perintah OS. Impor dan ekspor berjalan di thread background; UI tidak diblokir.
        """.trimIndent()
    Locales.Lang.TL -> """
# Database Developer Portal

Ang portal na ito ang MariaDB administration console ng PocketSAMP. Gamitin ito para pamahalaan ang mga database, magpatakbo ng SQL, mag-import at mag-export ng SQL script, at magdagdag ng mensahe sa Console ng PocketSAMP.

## Paano Magpatakbo ng Command

I-type ang command sa input field at ipadala. Hindi case-sensitive ang mga built-in na command at sinusuportahan ang quoted argument.

## Mga Built-in na Command

- `help` — ipinapakita ang listahan ng command.
- `docs` — ipinapakita ang dokumentasyong ito.
- `clear` — binubura ang output ng console.
- `status` — status ng MariaDB, aktibong koneksyon, at listahan ng database.
- `import [name]` — magbubukas ng Android file picker para pumili ng `.sql` file; ang target ay ang aktibong database o `name`.
- `export [schema|data|all]` — mag-export ng schema, data, o lahat ng user database sa `.sql` file.
- `create <name>` — gumawa ng bagong database.
- `drop <name>` — burahin ang database (may kumpirmasyon).
- `use <name>` — piliin ang aktibong database.
- `tables` — ipakita ang mga table ng aktibong database.
- `say "text"` — magdagdag ng mensahe sa Console feed ng PocketSAMP, walang RCON at walang `server_log.txt`.

## SQL Passthrough

Lahat ng input na hindi built-in ay ipinapasa bilang SQL sa MariaDB gamit ang aktibong database. Gumagamit ito ng lokal na koneksyon (`root`, walang password). Ang `DROP`, `TRUNCATE`, `DELETE`, `GRANT`, `REVOKE`, `KILL`, at `RESET` ay direktang nakakaapekto sa database; walang sandbox o automatic rollback.

## Mga halimbawa

```text
status
create pawnmc
use pawnmc
CREATE TABLE users (id INT PRIMARY KEY, name VARCHAR(50))
SELECT * FROM users
tables
say "Database ready"
import pawnmc
export data
export
```

## Query Result

Ang query na may table result ay nagpapakita ng column names, rows, bilang ng rows, at execution time. Hanggang 200 rows lang ang tinatanggap; ang natitira ay ipinapakita bilang `... N rows omitted`.

## Import at Export

Ang import ay gumagamit ng Android Storage Access Framework (`OpenDocument`) at tumatakbo sa background. Sinusuportahan ng importer ang semicolon sa loob ng string, multi-line statement, comment, `DELIMITER`, procedure, trigger, `CREATE DATABASE`, at `USE`. Ang export ay gumagamit ng `CreateDocument`; ang schema ay mula sa `SHOW CREATE TABLE`/`SHOW CREATE VIEW`, inaayos ang tables ayon sa foreign key, tapos ang views, triggers, at events. Ang data ay `INSERT` batches. Hindi kasama sa "all databases" ang system databases (`mysql`, `information_schema`, `performance_schema`, `sys`). Hindi pa naka-export ang stored procedures/functions, tablespaces, sequences, at user privileges.

## Mga Limitasyon

Walang shell, pipe, o OS command. Tumatakbo sa background thread ang import at export; hindi naka-block ang UI.
        """.trimIndent()
    Locales.Lang.ES -> """
# Database Developer Portal

Esta es la consola de administracion de MariaDB de PocketSAMP. Sirve para gestionar bases de datos, ejecutar SQL, importar y exportar scripts SQL, y escribir mensajes en la consola de PocketSAMP.

## Como ejecutar comandos

Escribe el comando en el campo de entrada y envialo. Los comandos integrados no distinguen mayusculas y aceptan argumentos con espacios entre comillas.

## Comandos integrados

- `help` — muestra la lista de comandos.
- `docs` — muestra esta documentacion.
- `clear` — limpia la salida de la consola.
- `status` — estado de MariaDB, conexion activa y lista de bases.
- `import [nombre]` — abre el selector de archivos Android para elegir un archivo `.sql`; el destino es la base activa o `nombre`.
- `export [schema|data|all]` — exporta esquema, datos o todas las bases de usuario a un archivo `.sql`.
- `create <nombre>` — crea una base de datos.
- `drop <nombre>` — elimina una base de datos (pide confirmacion).
- `use <nombre>` — selecciona la base de datos activa.
- `tables` — muestra las tablas de la base activa.
- `say "texto"` — agrega un mensaje al feed de Console de PocketSAMP, sin RCON y sin escribir en `server_log.txt`.

## SQL passthrough

Todo lo que no sea un comando integrado se envia tal cual como SQL a MariaDB usando la base activa. Se ejecuta con la conexion local (`root`, sin password). `DROP`, `TRUNCATE`, `DELETE`, `GRANT`, `REVOKE`, `KILL` y `RESET` afectan directamente la base; no hay sandbox ni rollback automatico.

## Ejemplos

```text
status
create pawnmc
use pawnmc
CREATE TABLE users (id INT PRIMARY KEY, name VARCHAR(50))
SELECT * FROM users
tables
say "Base de datos lista"
import pawnmc
export data
export
```

## Resultado de consultas

Las consultas de tabla muestran nombres de columna, filas, cantidad y tiempo de ejecucion. Se muestran hasta 200 filas; las demas aparecen como `... N rows omitted`.

## Importar y exportar

La importacion usa Android Storage Access Framework (`OpenDocument`) y corre en segundo plano. El importador maneja punto y coma dentro de strings, sentencias multilinea, comentarios, `DELIMITER`, procedimientos, triggers, `CREATE DATABASE` y `USE`. La exportacion usa `CreateDocument`; el esquema viene de `SHOW CREATE TABLE`/`SHOW CREATE VIEW`, las tablas se ordenan por foreign key, luego views, triggers y events. Los datos se escriben como `INSERT` por lotes. Las bases del sistema (`mysql`, `information_schema`, `performance_schema`, `sys`) no se incluyen al exportar todas. Todavia no se exportan stored procedures/functions, tablespaces, sequences ni privilegios de usuarios.

## Limitaciones

No hay shell, pipes ni comandos del sistema. Import y export corren en hilos de fondo; la UI no se bloquea.
        """.trimIndent()
    Locales.Lang.RU -> """
# Database Developer Portal

Eta konsol administrirovaniya MariaDB v PocketSAMP. Cherez neyo mozhno upravlyat bazami dannyh, vypolnyat SQL, importirovat i eksportirovat SQL-skripty i dobavlyat soobshcheniya v Console PocketSAMP.

## Zapusk komand

Vvedite komandu v pole vvoda i otpravte ee. Vstroennye komandy ne chuvstvitelny k registru i podderzhivayut argumenty v kavychkah.

## Vstroennye komandy

- `help` — spisok komand.
- `docs` — eta dokumentatsiya.
- `clear` — ochistka vyhoda konsoli.
- `status` — status MariaDB, aktivnoe soedinenie i spisok baz.
- `import [name]` — otkryt vybor fajlov Android dlya fajla `.sql`; tsel — aktivnaya baza ili `name`.
- `export [schema|data|all]` — eksport shemy, dannyh ili vseh polzovatelskih baz v fajl `.sql`.
- `create <name>` — sozdat bazu dannyh.
- `drop <name>` — udalit bazu dannyh (s podtverzhdeniem).
- `use <name>` — vybrat aktivnuyu bazu dannyh.
- `tables` — pokazat tablitsy aktivnoj bazy.
- `say "text"` — dobavit soobshchenie v Console PocketSAMP, bez RCON i bez `server_log.txt`.

## SQL passthrough

Lyuboj vvod, ne yavlyayushchijsya vstroennoj komandoj, peredayotsya v MariaDB kak SQL s aktivnoj bazoj. Ispolzuetsya lokalnoe soedinenie (`root`, bez parolya). `DROP`, `TRUNCATE`, `DELETE`, `GRANT`, `REVOKE`, `KILL` i `RESET` srazu vozdejstvuyut na bazu; pesochnitsy i avtomaticheskogo otkata net.

## Primery

```text
status
create pawnmc
use pawnmc
CREATE TABLE users (id INT PRIMARY KEY, name VARCHAR(50))
SELECT * FROM users
tables
say "Baza dannyh gotova"
import pawnmc
export data
export
```

## Rezultat zaprosov

Zaprosy s tablitsej pokazyvayut imena stolbtsov, stroki, kolichestvo i vremya vypolneniya. Pokazyvayutsya do 200 strok; ostalnye otobrazhayutsya kak `... N rows omitted`.

## Import i eksport

Import ispolzuet Android Storage Access Framework (`OpenDocument`) i rabotaet v fone. Importer obrabatyvaet tochku s zapyatoj vnutri strok, mnogostrochnye zaprosy, kommentarii, `DELIMITER`, procedury, triggery, `CREATE DATABASE` i `USE`. Eksport ispolzuet `CreateDocument`; shema beryotsya iz `SHOW CREATE TABLE`/`SHOW CREATE VIEW`, tablitsy uporyadochivayutsya po foreign key, zatem views, triggers i events. Dannye pishutsya kak `INSERT` paketami. Sistemnye bazy (`mysql`, `information_schema`, `performance_schema`, `sys`) ne vklyuchayutsya pri eksporte vseh baz. Stored procedures/functions, tablespaces, sequences i privilegii polzovatelej poka ne eksportiruyutsya.

## Ogranicheniya

Net shell, konvejerov i OS-komand. Import i eksport rabotayut v fonovyh potokah; UI ne blokiruetsya.
        """.trimIndent()
    else -> """
# Database Developer Portal

This is PocketSAMP's MariaDB administration console. Use it to manage databases, run SQL, import and export SQL scripts, and write messages to the PocketSAMP Console feed.

## Running Commands

Type a command into the input field and send it. Built-in commands are case-insensitive and accept quoted arguments containing spaces.

## Built-in Commands

- `help` — print the command list.
- `docs` — show this documentation.
- `clear` — clear the console output.
- `status` — MariaDB status, active connection, and database list.
- `import [name]` — open the Android file picker for a `.sql` file; the target is the active database or `name`.
- `export [schema|data|all]` — export schema, data, or every user database to a `.sql` file.
- `create <name>` — create a database.
- `drop <name>` — drop a database (asks for confirmation).
- `use <name>` — select the active database.
- `tables` — list tables in the active database.
- `say "text"` — append a message to the PocketSAMP Console feed, without RCON and without `server_log.txt`.

## SQL Passthrough

Everything that is not a built-in command is forwarded verbatim as SQL to MariaDB with the active database. Statements run with the local connection's privileges (`root`, no password). `DROP`, `TRUNCATE`, `DELETE`, `GRANT`, `REVOKE`, `KILL` and `RESET` take effect immediately; there is no sandbox and no automatic rollback.

## Examples

```text
status
create pawnmc
use pawnmc
CREATE TABLE users (id INT PRIMARY KEY, name VARCHAR(50))
INSERT INTO users (id, name) VALUES (1, 'Alice')
SELECT * FROM users
tables
say "Database ready"
import pawnmc
export data
export
```

## Query Results

Table-returning queries show column names, rows, row count, and execution time. At most 200 rows are rendered; the rest are reported as `... N rows omitted`.

## Import and Export

Import uses Android Storage Access Framework (`OpenDocument`) and runs in the background. The importer handles semicolons inside strings, multi-line statements, SQL comments, `DELIMITER`, procedures, triggers, `CREATE DATABASE`, and `USE`. Export uses `CreateDocument`; table schema comes from `SHOW CREATE TABLE`/`SHOW CREATE VIEW`, tables are ordered by foreign key, then views, triggers and events follow. Data is written as batched `INSERT`s. System databases (`mysql`, `information_schema`, `performance_schema`, `sys`) are excluded from an all-databases export. Stored procedures/functions, tablespaces, sequences, and user privilege grants are not exported yet.

## Limitations

No shell, pipes, or OS commands. Import and export run on background threads; the UI stays responsive.
        """.trimIndent()
}

private const val MAX_TRANSCRIPT_ENTRIES = 120
