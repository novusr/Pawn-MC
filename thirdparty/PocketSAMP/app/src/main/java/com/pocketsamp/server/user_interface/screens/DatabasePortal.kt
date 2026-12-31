package com.pocketsamp.server.user_interface.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketsamp.server.configuration._DirectoryManager
import com.pocketsamp.server.database_handler.DatabaseBackupStore
import com.pocketsamp.server.database_handler.DatabaseManager
import com.pocketsamp.server.database_handler.DatabaseOperationEvent
import com.pocketsamp.server.database_handler.DatabasePortalParser
import com.pocketsamp.server.database_handler.QueryResult
import com.pocketsamp.server.database_handler.SqlExporter
import com.pocketsamp.server.service_handler.RuntimeService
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

/** Result of one portal `import` run, computed off the main thread. */
private data class ImportOutcome(
    val ok: Boolean,
    val message: String,
    val reachable: Boolean,
    val activeDbChanged: String? = null,
    val backupNote: String? = null,
    val backupNoteIsError: Boolean = false
)

/**
 * Database Portal — PocketSAMP's terminal-style MariaDB control panel, opened
 * from the Dashboard's `MySQL/Control` section.
 *
 * The UI follows the PocketSAMP Console: English only (no localization), a
 * console card with a vertical scrollbar on the right, a row of large Copy /
 * Download / Refresh / Close buttons, and coloured highlights for important
 * words in the transcript. Commands run against [DatabaseManager]; anything
 * that is not a built-in is forwarded verbatim as SQL.
 */
@Composable
fun DatabasePortal(
    isDbRunning: Boolean,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val scrollState = rememberScrollState()
    val dbManager = remember { DatabaseManager() }
    val entries = remember { mutableStateListOf<PortalEntry>() }
    val prefs = remember {
        context.getSharedPreferences("pocketsamp_prefs", android.content.Context.MODE_PRIVATE)
    }
    fun savedActiveDb(): String? = prefs.getString(KEY_ACTIVE_DB, null)
        ?.let { DatabasePortalParser.normalizeDatabaseName(it) }
        ?.takeIf { it.isNotBlank() }
    fun saveActiveDb(name: String?) {
        prefs.edit().putString(KEY_ACTIVE_DB, name?.let { DatabasePortalParser.normalizeDatabaseName(it) }).apply()
    }

    var input by remember { mutableStateOf("") }
    var isRunning by remember { mutableStateOf(false) }
    var statusLine by remember { mutableStateOf("") }
    var activeDb by remember { mutableStateOf<String?>(null) }
    var tableCount by remember { mutableStateOf<Int?>(null) }
    var pendingDrop by remember { mutableStateOf<String?>(null) }
    var pendingWipe by remember { mutableStateOf<String?>(null) }
    var showExportDialog by remember { mutableStateOf(false) }
    var pendingExportOptions by remember { mutableStateOf(SqlExporter.Options.SCHEMA_AND_DATA) }
    var pendingExportDb by remember { mutableStateOf<String?>(null) }

    fun appendOutput(entry: PortalEntry) {
        entries.add(entry)
        while (entries.size > MAX_TRANSCRIPT_ENTRIES) entries.removeAt(0)
    }

    fun updateStatus(online: Boolean) {
        statusLine = if (online) STATUS_CONNECTED else STATUS_OFFLINE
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
                // Persisted last-used database wins; when nothing was ever used,
                // fall back to the built-in `test2` (then any other database).
                if (activeDb == null && dbs.isNotEmpty()) {
                    activeDb = DatabasePortalParser.resolveActiveDatabase(dbs, savedActiveDb())
                }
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
            appendOutput(PortalEntry("import", "Importing file: $displayName", showPrompt = false))
            statusLine = "Importing SQL..."
            // (ok, message, reachable) - reachable=false when MariaDB could not be reached,
            // which also updates the connection status.
            val outcome = withContext(Dispatchers.IO) {
                val stream = runCatching { context.contentResolver.openInputStream(uri) }.getOrNull()
                if (stream == null) {
                    ImportOutcome(false, "Could not open the selected file", true)
                } else if (!dbManager.checkServerConnection().available) {
                    stream.close()
                    ImportOutcome(false, OFFLINE_MESSAGE, false)
                } else {
                    val documentsDir = _DirectoryManager.getDocumentsPawnMcDir()
                    // Snapshot the existing databases before this import replaces them,
                    // so the previous state stays recoverable in storage/database/.
                    val (backedUp, backupMessage) = DatabaseBackupStore.backup(
                        documentsDir, dbManager, database = null
                    )
                    val staging = java.io.File(context.cacheDir, "import_${System.nanoTime()}.sql")
                    val copyFailed = runCatching {
                        stream.use { raw ->
                            staging.outputStream().use { out -> raw.copyTo(out) }
                        }
                    }.isFailure
                    if (copyFailed) {
                        runCatching { stream.close() }
                        ImportOutcome(false, "Could not read the selected file", true)
                    } else {
                        var contextChanged: String? = null
                        val imported = staging.inputStream().use { input ->
                            val (ok, message) = dbManager.importSql(
                                targetDb,
                                InputStreamReader(input, Charsets.UTF_8)
                            ) { event ->
                                when (event) {
                                    is DatabaseOperationEvent.ImportStatement -> scope.launch(Dispatchers.Main) {
                                        statusLine = "Statement ${event.index}..."
                                    }
                                    // A `USE`/`CREATE DATABASE` inside the dump changes the
                                    // import context; keep the portal's active database in
                                    // sync so the UI never points at a stale database.
                                    is DatabaseOperationEvent.ImportContext -> contextChanged = event.database
                                    else -> Unit
                                }
                            }
                            Triple(ok, message, true)
                        }
                        var backupNote: String? = null
                        var backupNoteIsError = false
                        if (imported.first) {
                            // The last imported script replaces the previous rolling backup.
                            val replaced = DatabaseBackupStore.replaceBackupFrom(documentsDir, staging)
                            if (replaced) {
                                backupNote = "Backup updated: ${DatabaseBackupStore.backupFile(documentsDir).absolutePath}"
                            } else {
                                backupNote = "Imported, but could not update the backup file."
                                backupNoteIsError = true
                            }
                        }
                        runCatching { staging.delete() }
                        val preImportNote = if (!backedUp) {
                            "Pre-import backup skipped: $backupMessage"
                        } else {
                            null
                        }
                        ImportOutcome(
                            ok = imported.first,
                            message = imported.second,
                            reachable = imported.third,
                            activeDbChanged = if (imported.first) contextChanged else null,
                            backupNote = listOfNotNull(preImportNote, backupNote).joinToString("\n")
                                .ifBlank { null },
                            backupNoteIsError = backupNoteIsError
                        )
                    }
                }
            }
            updateStatus(outcome.reachable)
            statusLine = if (outcome.reachable) STATUS_CONNECTED else STATUS_OFFLINE
            outcome.activeDbChanged?.let { changed ->
                activeDb = changed
                saveActiveDb(changed)
            }
            outcome.backupNote?.let { note ->
                appendOutput(
                    PortalEntry("", note, isError = outcome.backupNoteIsError, showPrompt = false)
                )
            }
            appendOutput(PortalEntry("", outcome.message, isError = !outcome.ok, showPrompt = false))
            if (outcome.ok) {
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
                "Exporting to: ${uri.lastPathSegment ?: SqlExporter.defaultFileName(targetDb)}",
                showPrompt = false
            )
        )
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                val stream = runCatching { context.contentResolver.openOutputStream(uri) }.getOrNull()
                if (stream == null) {
                    false to "Could not open the export destination"
                } else {
                    stream.use { output ->
                        try {
                            val writer: Writer = BufferedWriter(OutputStreamWriter(output, Charsets.UTF_8))
                            dbManager.exportSql(targetDb, options, writer) { event ->
                                if (event is DatabaseOperationEvent.ExportTable) {
                                    scope.launch(Dispatchers.Main) {
                                        statusLine = "Exporting ${event.database}.${event.table}..."
                                    }
                                }
                            }
                        } catch (e: Throwable) {
                            false to (e.message ?: "SQL export failed")
                        }
                    }
                }
            }
            appendOutput(PortalEntry("", result.second, isError = !result.first, showPrompt = false))
            statusLine = STATUS_CONNECTED
            isRunning = false
        }
    }

    // Opening the portal fills the console with the docs page so it never
    // starts empty; the docs entry hides the `% docs` prompt.
    LaunchedEffect(Unit) {
        // Check the rolling backup first so the portal can tell the user it is
        // ready and reload the database automatically when the app returns.
        val documentsDir = _DirectoryManager.getDocumentsPawnMcDir()
        if (DatabaseBackupStore.hasBackup(documentsDir)) {
            val backupFile = DatabaseBackupStore.backupFile(documentsDir)
            appendOutput(
                PortalEntry(
                    command = "",
                    output = "Backup ready to use again: ${backupFile.absolutePath}",
                    showPrompt = false
                )
            )
            isRunning = true
            scope.launch {
                if (dbManager.checkServerConnection().available) {
                    val (ok, message) = DatabaseBackupStore.restore(
                        documentsDir, dbManager, database = null
                    )
                    appendOutput(
                        PortalEntry(
                            command = "",
                            output = if (ok) {
                                "Database restored from backup automatically ($message)"
                            } else {
                                "Backup restore failed: $message"
                            },
                            isError = !ok,
                            showPrompt = false
                        )
                    )
                }
                refreshState()
                isRunning = false
            }
        } else {
            refreshState()
        }
        if (entries.isEmpty()) {
            appendOutput(
                PortalEntry(
                    command = "docs",
                    output = DOCS_CONTENT,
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
                if (activeDb == null && dbs.isNotEmpty()) {
                    activeDb = DatabasePortalParser.resolveActiveDatabase(dbs, savedActiveDb())
                }
            }
            val lines = buildString {
                appendLine(if (connection.available) STATUS_CONNECTED else STATUS_OFFLINE)
                appendLine("MariaDB engine: ${if (isDbRunning) "RUNNING" else "OFFLINE"}")
                if (connection.available) {
                    appendLine("Active database: ${activeDb ?: "none"}")
                    append("Databases: ${dbs.joinToString(", ")}")
                }
            }.trim()
            appendOutput(PortalEntry(commandLine, lines, isError = !connection.available))
            isRunning = false
        }
    }

    fun runTables(commandLine: String) {
        val db = activeDb
        if (db == null) {
            appendOutput(PortalEntry(commandLine, "No active database. Choose one with use <name>.", isError = true))
            return
        }
        isRunning = true
        scope.launch {
            val online = dbManager.checkServerConnection().available
            updateStatus(online)
            if (!online) {
                appendOutput(PortalEntry(commandLine, OFFLINE_MESSAGE, isError = true))
                isRunning = false
                return@launch
            }
            val tables = dbManager.listTables(db)
            if (tables.isEmpty() && runCatching { dbManager.listDatabases() }.getOrDefault(emptyList()).none { it == db }) {
                appendOutput(
                    PortalEntry(
                        commandLine,
                        missingDatabaseMessage(db),
                        isError = true
                    )
                )
                isRunning = false
                return@launch
            }
            tableCount = tables.size
            val output = if (tables.isEmpty()) "This database has no tables yet." else tables.joinToString("\n")
            appendOutput(PortalEntry(commandLine, output))
            isRunning = false
        }
    }

    fun runUse(commandLine: String, tokens: List<String>) {
        val name = tokens.getOrNull(1)?.let { DatabasePortalParser.normalizeDatabaseName(it) }
        if (tokens.size != 2 || name.isNullOrBlank()) {
            appendOutput(PortalEntry(commandLine, "Usage: use <name>", isError = true))
            return
        }
        isRunning = true
        scope.launch {
            val online = dbManager.checkServerConnection().available
            updateStatus(online)
            if (!online) {
                appendOutput(PortalEntry(commandLine, OFFLINE_MESSAGE, isError = true))
                isRunning = false
                return@launch
            }
            val dbs = dbManager.listDatabases()
            if (name !in dbs) {
                appendOutput(
                    PortalEntry(
                        commandLine,
                        missingDatabaseMessage(name),
                        isError = true
                    )
                )
                isRunning = false
                return@launch
            }
            activeDb = name
            saveActiveDb(name)
            tableCount = dbManager.listTables(name).size
            appendOutput(
                PortalEntry(commandLine, "Active database: $name (${tableCount ?: 0} tables)")
            )
            isRunning = false
        }
    }

    fun runCreate(commandLine: String, tokens: List<String>) {
        val name = tokens.getOrNull(1)?.let { DatabasePortalParser.normalizeDatabaseName(it) }
        if (tokens.size != 2 || name.isNullOrBlank()) {
            appendOutput(PortalEntry(commandLine, "Usage: create <name>", isError = true))
            return
        }
        if (!DatabasePortalParser.isValidDatabaseName(name)) {
            appendOutput(PortalEntry(commandLine, INVALID_NAME_MESSAGE, isError = true))
            return
        }
        isRunning = true
        scope.launch {
            val online = dbManager.checkServerConnection().available
            updateStatus(online)
            if (!online) {
                appendOutput(PortalEntry(commandLine, OFFLINE_MESSAGE, isError = true))
                isRunning = false
                return@launch
            }
            val (ok, message) = dbManager.createDatabase(name)
            if (ok) {
                activeDb = name
                saveActiveDb(name)
                tableCount = dbManager.listTables(name).size
            }
            appendOutput(PortalEntry(commandLine, message, isError = !ok))
            isRunning = false
        }
    }

    fun runDrop(commandLine: String, tokens: List<String>) {
        val name = tokens.getOrNull(1)?.let { DatabasePortalParser.normalizeDatabaseName(it) }
        if (tokens.size != 2 || name.isNullOrBlank()) {
            appendOutput(PortalEntry(commandLine, "Usage: drop <name>", isError = true))
            return
        }
        if (!DatabasePortalParser.isValidDatabaseName(name)) {
            appendOutput(PortalEntry(commandLine, INVALID_NAME_MESSAGE, isError = true))
            return
        }
        // Destructive command: confirm before doing anything.
        pendingDrop = name
    }

    fun runWipe(commandLine: String, tokens: List<String>) {
        val requested = tokens.getOrNull(1)?.let { DatabasePortalParser.normalizeDatabaseName(it) }
        if (tokens.size > 2) {
            appendOutput(PortalEntry(commandLine, "Usage: wipe [name]", isError = true))
            return
        }
        val name = requested ?: activeDb
        if (name.isNullOrBlank()) {
            appendOutput(PortalEntry(commandLine, NO_ACTIVE_MESSAGE, isError = true))
            return
        }
        if (!DatabasePortalParser.isValidDatabaseName(name)) {
            appendOutput(PortalEntry(commandLine, INVALID_NAME_MESSAGE, isError = true))
            return
        }
        // Destructive: confirm first, then back up before emptying.
        pendingWipe = name
    }

    fun runSay(commandLine: String, tokens: List<String>) {
        val message = tokens.drop(1).joinToString(" ").trim()
        if (message.isEmpty()) {
            appendOutput(PortalEntry(commandLine, "Usage: say \"text\"", isError = true))
            return
        }
        // Only appends to the PocketSAMP Console feed: no RCON, no server
        // process, no server_log.txt write.
        RuntimeService.appendLog(message)
        appendOutput(PortalEntry(commandLine, "Sent to the PocketSAMP Console: $message"))
    }

    fun launchImport(commandLine: String, tokens: List<String>) {
        if (tokens.size > 2) {
            appendOutput(PortalEntry(commandLine, "Usage: import [database]", isError = true))
            return
        }
        val requestedDb = tokens.getOrNull(1)?.takeIf { it.isNotBlank() }
            ?.let { DatabasePortalParser.normalizeDatabaseName(it) }
        if (requestedDb != null && !DatabasePortalParser.isValidDatabaseName(requestedDb)) {
            appendOutput(PortalEntry(commandLine, INVALID_NAME_MESSAGE, isError = true))
            return
        }
        if (requestedDb != null) activeDb = requestedDb
        // A dump may create and select its own databases via CREATE DATABASE / USE,
        // so an import is still allowed when no database is active yet; the
        // portal target is then null and the script's own USE sets the context.
        runCatching {
            importLauncher.launch(arrayOf("application/sql", "text/plain", "*/*"))
        }.onFailure {
            appendOutput(PortalEntry(commandLine, "File picker is unavailable", isError = true))
        }
    }

    fun launchExport(commandLine: String, tokens: List<String>) {
        if (tokens.size > 2) {
            appendOutput(PortalEntry(commandLine, "Usage: export [schema|data|all]", isError = true))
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
                    appendOutput(PortalEntry(commandLine, NO_ACTIVE_MESSAGE, isError = true))
                    return
                }
                pendingExportOptions = SqlExporter.Options(includeData = false, allDatabases = false)
                pendingExportDb = activeDb
            }
            "data" -> {
                if (activeDb == null) {
                    appendOutput(PortalEntry(commandLine, NO_ACTIVE_MESSAGE, isError = true))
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
                appendOutput(PortalEntry(commandLine, "Usage: export [schema|data|all]", isError = true))
                return
            }
        }
        runCatching {
            exportLauncher.launch(SqlExporter.defaultFileName(pendingExportDb))
        }.onFailure {
            appendOutput(PortalEntry(commandLine, "The save file picker is unavailable", isError = true))
        }
    }

    fun runRefresh(commandLine: String) {
        isRunning = true
        scope.launch {
            val online = dbManager.checkServerConnection().available
            updateStatus(online)
            if (online) {
                val dbs = dbManager.listDatabases()
                if (activeDb != null && activeDb !in dbs) activeDb = null
                if (activeDb == null && dbs.isNotEmpty()) {
                    activeDb = DatabasePortalParser.resolveActiveDatabase(dbs, savedActiveDb())
                }
                activeDb?.let { db ->
                    tableCount = dbManager.listTables(db).size
                } ?: run { tableCount = null }
            }
            val lines = buildString {
                append(if (online) STATUS_CONNECTED else OFFLINE_MESSAGE)
                append(" · "); append(activeDb ?: "no active database")
                tableCount?.let { append(" · $it tables") }
            }
            appendOutput(PortalEntry(commandLine, lines, isError = !online))
            isRunning = false
        }
    }

    fun runDownload(commandLine: String) {
        if (activeDb == null) {
            appendOutput(PortalEntry(commandLine, NO_ACTIVE_MESSAGE, isError = true))
            return
        }
        pendingExportOptions = SqlExporter.Options(includeData = true, allDatabases = false)
        pendingExportDb = activeDb
        runCatching {
            exportLauncher.launch(SqlExporter.defaultFileName(activeDb))
        }.onFailure {
            appendOutput(PortalEntry(commandLine, "The save file picker is unavailable", isError = true))
        }
    }

    fun runCopy(commandLine: String) {
        val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
            as? android.content.ClipboardManager
        clipboard?.setPrimaryClip(
            android.content.ClipData.newPlainText("Database Portal", transcriptText())
        )
        appendOutput(PortalEntry(commandLine, "Transcript copied"))
    }

    fun runSql(commandLine: String) {
        isRunning = true
        val startedAt = System.nanoTime()
        scope.launch {
            val online = dbManager.checkServerConnection().available
            updateStatus(online)
            if (!online) {
                appendOutput(PortalEntry(commandLine, OFFLINE_MESSAGE, isError = true))
                isRunning = false
                return@launch
            }
            val result = dbManager.executeQuery(activeDb, commandLine)
            isRunning = false
            if (result.error != null) {
                // An active database that vanished (or was never created) should read as a
                // plain, actionable note instead of the raw connector error.
                val active = activeDb
                if (active != null && result.error.contains("Unknown database", ignoreCase = true)) {
                    val existing = runCatching { dbManager.listDatabases() }.getOrDefault(emptyList())
                    if (active !in existing) {
                        appendOutput(
                            PortalEntry(
                                commandLine,
                                missingDatabaseMessage(active),
                                isError = true
                            )
                        )
                        return@launch
                    }
                }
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
                    append("Error: ${result.error}")
                    if (hint != null) {
                        append("\n")
                        append("Command not recognised. Did you mean: ${hint.joinToString(", ")}")
                    }
                }
                appendOutput(PortalEntry(commandLine, message, isError = true))
                return@launch
            }
            val duration = result.durationMs.takeIf { it > 0 } ?: ((System.nanoTime() - startedAt) / 1_000_000L)
            // A raw `USE dbname` typed as SQL also remembers the active database,
            // so the selection survives an app restart like the `use` built-in.
            val trimmedSql = commandLine.trim()
            if (trimmedSql.startsWith("USE ", ignoreCase = true)) {
                val usedName = DatabasePortalParser.normalizeDatabaseName(
                    trimmedSql.substringAfter(' ').trim()
                )
                if (DatabasePortalParser.isValidDatabaseName(usedName)) {
                    activeDb = usedName
                    saveActiveDb(usedName)
                    tableCount = runCatching { dbManager.listTables(usedName).size }.getOrNull()
                }
            }
            if (result.isSelect) {
                val summary = buildString {
                    append("${result.rows.size} rows")
                    if (result.omittedRows > 0) {
                        append(" — ... ${result.omittedRows} rows omitted")
                    }
                    append(" · ${duration} ms")
                }
                appendOutput(PortalEntry(commandLine, summary, table = result))
            } else {
                appendOutput(
                    PortalEntry(commandLine, "OK — ${result.affectedRows} rows affected ($duration ms)")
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
            appendOutput(PortalEntry(commandLine, "Unterminated quote in the command", isError = true))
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
            "help" -> appendOutput(PortalEntry(commandLine, DatabasePortalParser.commandHelp()))
            "docs" -> appendOutput(PortalEntry(commandLine, DOCS_CONTENT, isDocs = true))
            "clear" -> entries.clear()
            "status" -> runStatus(commandLine)
            "tables" -> runTables(commandLine)
            "use" -> runUse(commandLine, tokens)
            "create" -> runCreate(commandLine, tokens)
            "drop" -> runDrop(commandLine, tokens)
            "wipe" -> runWipe(commandLine, tokens)
            "say" -> runSay(commandLine, tokens)
            "import" -> launchImport(commandLine, tokens)
            "export" -> launchExport(commandLine, tokens)
            "refresh" -> runRefresh(commandLine)
            "download" -> runDownload(commandLine)
            "copy" -> runCopy(commandLine)
            else -> runSql(commandLine)
        }
    }

    BackHandler(enabled = true) { onClose() }

    // The IME inset is applied once at the MainActivity root so the floating
    // rail follows the keyboard instead of stacking under the portal output.
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ServerThemeColors.bg)
    ) {
        // Console card + vertical scrollbar on the right, mirroring the Console
        // screen: a flat terminal surface with a draggable thumb. The portal has
        // no top title bar; back exits through the system back gesture and the
        // console fills the extra room.
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(12.dp))
                    .background(ServerThemeColors.terminal)
                    .verticalScroll(scrollState)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                entries.forEachIndexed { index, entry ->
                    if (entry.showPrompt) {
                        Text(
                            text = highlightCommand(entry.command),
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
                                    text = highlightSummary(entry.output),
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                        else -> Text(
                            text = highlightOutput(entry.output, entry.isError),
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
                            text = statusLine.ifEmpty { "Running..." },
                            fontSize = 11.sp,
                            color = ServerThemeColors.textMuted
                        )
                    }
                }
            }

            PortalScrollbar(scrollState)
        }

        // Suggestion grid: three columns like the main Developer Portal, in
        // one compact area above the input. Tapping a plain command runs it;
        // commands with arguments (export, say…) drop into the input field.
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        row.forEach { cell ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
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
                                    .padding(horizontal = 6.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = cell,
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ServerThemeColors.accent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        repeat(DatabasePortalParser.SUGGESTION_COLUMNS - row.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            Text(
                text = "%",
                color = ServerThemeColors.accent,
                fontSize = 16.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(end = 8.dp, bottom = 10.dp)
            )
            OutlinedTextField(
                value = input,
                onValueChange = { input = it.take(4000) },
                modifier = Modifier.weight(1f),
                // Pressing Enter inserts a newline (like a PC text area) instead of
                // sending the command: the Send button stays the only way to run it,
                // so multi-line SQL can be typed without being submitted early.
                singleLine = false,
                maxLines = 6,
                enabled = !isRunning,
                shape = RoundedCornerShape(12.dp),
                placeholder = {
                    Text(
                        "Type a command or SQL query...",
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                // Default IME action: Enter inserts a newline instead of submitting.
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Default),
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
                onClick = pocketButtonInfoAction("dbportal.run", "Run") { submit() },
                enabled = !isRunning && input.isNotBlank()
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Run",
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
                Text("Drop database?", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    text = "Database '$name' and all its tables and data will be permanently removed.",
                    fontSize = 12.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = pocketButtonInfoAction("dbportal.drop.confirm", "Drop it") {
                        val target = name
                        pendingDrop = null
                        isRunning = true
                        scope.launch {
                            val online = dbManager.checkServerConnection().available
                            updateStatus(online)
                            if (!online) {
                                appendOutput(PortalEntry("drop $target", OFFLINE_MESSAGE, isError = true))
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
                    Text("Drop it", color = ServerThemeColors.danger)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = pocketButtonInfoAction("dbportal.drop.cancel", "Cancel") {
                        pendingDrop = null
                    }
                ) {
                    Text("Cancel", color = ServerThemeColors.textSecondary)
                }
            }
        )
    }

    // Destructive `wipe` confirmation dialog: backs up first, then empties the database.
    pendingWipe?.let { name ->
        AlertDialog(
            onDismissRequest = { pendingWipe = null },
            containerColor = ServerThemeColors.card,
            titleContentColor = ServerThemeColors.textPrimary,
            textContentColor = ServerThemeColors.textSecondary,
            title = {
                Text("Clean database?", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    text = "Every table and view in '$name' will be removed. A backup is saved to Documents/PawnMC/storage/database/ first.",
                    fontSize = 12.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = pocketButtonInfoAction("dbportal.wipe.confirm", "Clean it") {
                        val target = name
                        pendingWipe = null
                        isRunning = true
                        scope.launch {
                            val online = dbManager.checkServerConnection().available
                            updateStatus(online)
                            if (!online) {
                                appendOutput(PortalEntry("wipe $target", OFFLINE_MESSAGE, isError = true))
                                isRunning = false
                                return@launch
                            }
                            val documentsDir = _DirectoryManager.getDocumentsPawnMcDir()
                            val (backedUp, backupMessage) = DatabaseBackupStore.backup(
                                documentsDir, dbManager, target
                            )
                            if (!backedUp) {
                                appendOutput(
                                    PortalEntry(
                                        "wipe $target",
                                        "Backup failed, database left untouched: $backupMessage",
                                        isError = true
                                    )
                                )
                                isRunning = false
                                return@launch
                            }
                            appendOutput(
                                PortalEntry("", "Backup saved before cleaning: $backupMessage", showPrompt = false)
                            )
                            val (ok, message) = dbManager.wipeDatabase(target)
                            if (ok) {
                                tableCount = if (activeDb == target) dbManager.listTables(target).size else tableCount
                            }
                            appendOutput(PortalEntry("wipe $target", message, isError = !ok))
                            isRunning = false
                        }
                    }
                ) {
                    Text("Clean it", color = ServerThemeColors.danger)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = pocketButtonInfoAction("dbportal.wipe.cancel", "Cancel") {
                        pendingWipe = null
                    }
                ) {
                    Text("Cancel", color = ServerThemeColors.textSecondary)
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
                Text("Export SQL", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Pick what to include and the scope, then choose the .sql file.", fontSize = 12.sp)
                    OptionRow(
                        label = "Schema only",
                        selected = schemaOnly,
                        onClick = { schemaOnly = true }
                    )
                    OptionRow(
                        label = "Schema + Data",
                        selected = !schemaOnly,
                        onClick = { schemaOnly = false }
                    )
                    OptionRow(
                        label = "Current database",
                        selected = !allDatabases,
                        enabled = currentDb != null,
                        onClick = { allDatabases = false }
                    )
                    OptionRow(
                        label = "All databases",
                        selected = allDatabases,
                        onClick = { allDatabases = true }
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = pocketButtonInfoAction("dbportal.export.confirm", "Continue") {
                        showExportDialog = false
                        pendingExportOptions = SqlExporter.Options(
                            includeData = !schemaOnly,
                            allDatabases = allDatabases
                        )
                        pendingExportDb = if (allDatabases) null else currentDb
                        if (!allDatabases && currentDb == null) {
                            appendOutput(PortalEntry("export", NO_ACTIVE_MESSAGE, isError = true))
                        } else {
                            runCatching {
                                exportLauncher.launch(SqlExporter.defaultFileName(pendingExportDb))
                            }.onFailure {
                                appendOutput(PortalEntry("export", "The save file picker is unavailable", isError = true))
                            }
                        }
                    }
                ) {
                    Text("Continue", color = ServerThemeColors.accent, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = pocketButtonInfoAction("dbportal.export.cancel", "Close") {
                        showExportDialog = false
                    }
                ) {
                    Text("Close", color = ServerThemeColors.textSecondary)
                }
            }
        )
    }
}

/** Vertical scrollbar for the Database Portal transcript (same look as Console). */
@Composable
private fun PortalScrollbar(scrollState: androidx.compose.foundation.ScrollState) {
    val maxScroll = scrollState.maxValue
    val viewport = scrollState.viewportSize
    if (maxScroll <= 0 || viewport <= 0) return
    val visibleFraction = (viewport.toFloat() / (viewport + maxScroll)).coerceIn(0.08f, 1f)
    val progress = (scrollState.value.toFloat() / maxScroll).coerceIn(0f, 1f)
    val scope = rememberCoroutineScope()
    var trackHeightPx by remember { mutableStateOf(0) }
    Box(
        modifier = Modifier
            .width(18.dp)
            .fillMaxHeight()
            .padding(start = 6.dp, top = 12.dp, bottom = 12.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(ServerThemeColors.card)
            .onSizeChanged { trackHeightPx = it.height }
            .pointerInput(maxScroll, trackHeightPx) {
                detectTapGestures { offset ->
                    if (trackHeightPx <= 0) return@detectTapGestures
                    val fraction = (offset.y / trackHeightPx).coerceIn(0f, 1f)
                    scope.launch { scrollState.scrollTo((fraction * maxScroll).toInt()) }
                }
            }
            .pointerInput(maxScroll, trackHeightPx) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    if (trackHeightPx <= 0) return@detectDragGestures
                    val delta = (dragAmount.y / trackHeightPx * maxScroll).toInt()
                    scope.launch { scrollState.scrollTo((scrollState.value + delta).coerceIn(0, maxScroll)) }
                }
            }
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val thumbHeight = maxHeight * visibleFraction
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(thumbHeight)
                    .offset(y = (maxHeight - thumbHeight) * progress)
                    .clip(RoundedCornerShape(6.dp))
                    .background(ServerThemeColors.textMuted)
            )
        }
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
                text = "... ${result.omittedRows} rows omitted",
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

/** Renders the portal's `docs` page block by block on the console surface itself. */
@Composable
private fun DocsText(markdown: String) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        markdown.split("\n\n").forEach { block ->
                val trimmed = block.trim()
                if (trimmed.isEmpty()) return@forEach
                when {
                    trimmed.startsWith("# ") -> Column {
                        Text(
                            text = markdownInline(trimmed.removePrefix("# "), bold = true),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = ServerThemeColors.textPrimary
                        )
                        DocsRule()
                    }
                    trimmed.startsWith("## ") -> Column {
                        Text(
                            text = markdownInline(trimmed.removePrefix("## "), bold = true),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ServerThemeColors.accent,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                        DocsRule()
                    }
                    trimmed.startsWith("o ") || trimmed.startsWith("- ") -> {
                        trimmed.lines().filter { it.isNotBlank() }.forEach { line ->
                            val content = line.trimStart().removePrefix("o ").removePrefix("- ")
                            Row(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "o",
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    color = ServerThemeColors.accent,
                                    modifier = Modifier.width(14.dp)
                                )
                                Text(
                                    text = markdownInline(content),
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = ServerThemeColors.textSecondary,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                    trimmed.startsWith("```") -> {
                        val code = trimmed.lines()
                            .drop(1)
                            .dropLastWhile { it.trim().isEmpty() || it.trim().startsWith("```") }
                            .joinToString("\n")
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(ServerThemeColors.terminal)
                                .padding(8.dp)
                        ) {
                            Text(
                                text = highlightOutput(code, false),
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                    else -> Text(
                        text = markdownInline(trimmed),
                        fontSize = 11.sp,
                        color = ServerThemeColors.textSecondary
                    )
                }
        }
    }
}

/** Thin full-width rule under a docs heading, like the Developer Portal's SectionRule. */
@Composable
private fun DocsRule() {
    Spacer(Modifier.height(4.dp))
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .clip(RoundedCornerShape(1.dp))
            .background(ServerThemeColors.accent.copy(alpha = 0.35f))
    )
}

/**
 * Inline markdown subset for the portal docs: `**bold**` and `` `code` ``.
 * Backtick spans render as monospace accent tokens, matching the main
 * Developer Portal's markdown renderer.
 */
@Composable
private fun markdownInline(line: String, bold: Boolean = false): AnnotatedString {
    val accent = ServerThemeColors.accent
    val codeBackground = ServerThemeColors.terminal
    return remember(line, bold, accent, codeBackground) {
        buildAnnotatedString {
            if (bold) pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
            val token = Regex("(\\*\\*[^*]+\\*\\*|`[^`]+`)")
            var cursor = 0
            token.findAll(line).forEach { match ->
                append(line.substring(cursor, match.range.first))
                val value = match.value
                if (value.startsWith("**")) {
                    pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                    append(value.removeSurrounding("**"))
                    pop()
                } else {
                    pushStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = accent,
                            background = codeBackground
                        )
                    )
                    append(value.removeSurrounding("`"))
                    pop()
                }
                cursor = match.range.last + 1
            }
            if (cursor < line.length) append(line.substring(cursor))
            if (bold) pop()
        }
    }
}

/**
 * Highlights important words in the portal output: SQL keywords (SELECT,
 * CREATE, DROP, ...), numbers/counts, success/failure words and paths.
 */
@Composable
private fun highlightOutput(text: String, isError: Boolean): AnnotatedString {
    val defaultColor = if (isError) ServerThemeColors.danger else ServerThemeColors.textPrimary
    val accent = ServerThemeColors.accent
    val keywordColor = ServerThemeColors.accent
    val numberColor = ServerThemeColors.warn
    val successColor = ServerThemeColors.success
    val dangerColor = ServerThemeColors.danger
    val warnColor = ServerThemeColors.warn
    val codeBackground = ServerThemeColors.terminal
    return remember(
        text, isError, defaultColor, accent, keywordColor, numberColor,
        successColor, dangerColor, warnColor, codeBackground
    ) {
        buildAnnotatedString {
            val pattern = Regex(
                "\\b(SELECT|INSERT|UPDATE|DELETE|REPLACE|CREATE|ALTER|DROP|TRUNCATE|SHOW|USE|" +
                    "FROM|WHERE|INTO|VALUES|TABLE|DATABASE|INDEX|VIEW|GRANT|REVOKE|CALL|SET|" +
                    "BEGIN|COMMIT|ROLLBACK|EXPLAIN|DESCRIBE|LIMIT|JOIN|ON|AND|OR|NOT|NULL)\\b" +
                    "|\\b\\d+(?:\\.\\d+)?\\b" +
                    "|\\b(OK|Error|Warning|FAILED|Failed|SUCCESS|Success|row|rows|table|tables)\\b" +
                    "|\\b(Import|Importing|Export|Exporting|Connected|Active|Statement|Refresh|Copy|Clear|Usage)\\b" +
                    "|`[^`]+`",
                RegexOption.IGNORE_CASE
            )
            var cursor = 0
            pattern.findAll(text).forEach { match ->
                append(text.substring(cursor, match.range.first))
                val value = match.value
                val word = value.trim('`').uppercase()
                when {
                    value.startsWith("`") -> pushStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            color = accent,
                            background = codeBackground
                        )
                    )
                    word in setOf("OK", "SUCCESS", "CONNECTED") -> pushStyle(
                        SpanStyle(color = successColor, fontWeight = FontWeight.SemiBold)
                    )
                    word in setOf("ERROR", "FAILED", "WARNING") -> pushStyle(
                        SpanStyle(color = if (word == "WARNING") warnColor else dangerColor, fontWeight = FontWeight.SemiBold)
                    )
                    word in setOf("ROW", "ROWS", "TABLE", "TABLES", "ACTIVE", "STATEMENT") -> pushStyle(
                        SpanStyle(color = accent, fontWeight = FontWeight.SemiBold)
                    )
                    word in setOf("IMPORT", "IMPORTING", "EXPORT", "EXPORTING", "REFRESH", "COPY", "CLEAR", "USAGE") ->
                        pushStyle(SpanStyle(color = warnColor, fontWeight = FontWeight.SemiBold))
                    value.firstOrNull()?.isDigit() == true -> pushStyle(
                        SpanStyle(color = numberColor, fontWeight = FontWeight.SemiBold)
                    )
                    else -> pushStyle(SpanStyle(color = keywordColor, fontWeight = FontWeight.SemiBold))
                }
                append(value)
                pop()
                cursor = match.range.last + 1
            }
            if (cursor < text.length) append(text.substring(cursor))
        }
    }
}

/** Highlight for the summary line above a query result (`10 rows · 3 ms`). */
@Composable
private fun highlightSummary(text: String): AnnotatedString = highlightOutput(text, isError = false)

/**
 * Colours a command prompt line (`% create database_1`) by token:
 * the built-in command name is bold accent, quoted arguments are amber,
 * numbers amber, and SQL keywords keep their own accent tone.
 */
@Composable
private fun highlightCommand(commandLine: String): AnnotatedString {
    val accent = ServerThemeColors.accent
    val promptColor = ServerThemeColors.textMuted
    val argColor = ServerThemeColors.warn
    val numberColor = ServerThemeColors.warn
    val keywordColor = ServerThemeColors.accent
    val identifierColor = ServerThemeColors.textPrimary
    return remember(commandLine, accent, promptColor, argColor, numberColor, keywordColor, identifierColor) {
        buildAnnotatedString {
            pushStyle(SpanStyle(color = promptColor))
            append("% ")
            pop()
            val command = commandLine.trim().substringBefore(' ')
            val rest = commandLine.trim().removePrefix(command)
            val builtin = DatabasePortalParser.resolveCommand(commandLine) != null
            pushStyle(
                SpanStyle(
                    color = if (builtin) keywordColor else identifierColor,
                    fontWeight = FontWeight.SemiBold
                )
            )
            append(command)
            pop()
            // Arguments after the command: quoted strings amber, numbers amber,
            // SQL keywords accent, everything else text colour.
            val pattern = Regex("('[^']*'|\"[^\"]*\"|\\b\\d+(?:\\.\\d+)?\\b|\\b[A-Za-z_]+\\b)")
            var cursor = 0
            pattern.findAll(rest).forEach { match ->
                append(rest.substring(cursor, match.range.first))
                val value = match.value
                val style = when {
                    value.startsWith("'") || value.startsWith("\"") -> SpanStyle(color = argColor)
                    value.firstOrNull()?.isDigit() == true -> SpanStyle(color = numberColor)
                    value.uppercase() in setOf(
                        "SELECT", "INSERT", "UPDATE", "DELETE", "CREATE", "DROP", "ALTER",
                        "SHOW", "USE", "TABLE", "DATABASE"
                    ) -> SpanStyle(color = keywordColor, fontWeight = FontWeight.SemiBold)
                    else -> SpanStyle(color = identifierColor)
                }
                pushStyle(style)
                append(value)
                pop()
                cursor = match.range.last + 1
            }
            if (cursor < rest.length) append(rest.substring(cursor))
        }
    }
}

private const val MAX_TRANSCRIPT_ENTRIES = 120

/** SharedPreferences key holding the last database the user selected with `use`. */
private const val KEY_ACTIVE_DB = "db_portal_active_database"

private const val STATUS_CONNECTED = "Connected on 127.0.0.1:3306 (root)"
private const val STATUS_OFFLINE = "MariaDB is not available — start the server to bring it up"
private const val OFFLINE_MESSAGE = "MariaDB is not available. Start the PocketSAMP server and try again."
private const val NO_ACTIVE_MESSAGE = "No active database. Choose one with use <name>."

/** Localized "database does not exist yet" message with the database name filled in. */
private fun missingDatabaseMessage(name: String): String =
    com.pocketsamp.server.Locales.text(com.pocketsamp.server.Locales.current, "db.portal.missing_database")
        .replace("{name}", name)
private const val INVALID_NAME_MESSAGE = "Database names may only contain letters, digits and underscores"

private const val DOCS_CONTENT = """# Database Portal

PocketSAMP's MariaDB control panel. Manage databases, run SQL, import/export `.sql`, and write to the Console feed.

## Commands

- `help` — print this list.
- `docs` — show this documentation.
- `clear` — clear the console output.
- `status` — MariaDB status, active database and database list.
- `import [name]` — pick a `.sql` file; targets the active database or `name`.
- `export [schema|data|all]` — dump schema, data, or every user database.
- `create <name>` — create a database.
- `drop <name>` — drop a database (asks first).
- `wipe [name]` — clear every table in the database (asks first, backs up first).
- `use <name>` — select the active database.
- `tables` — list tables in the active database.
- `say "text"` — append a message to the PocketSAMP Console feed.
- `refresh` — re-check the MariaDB connection and databases.
- `download` — export the active database to an SQL file.
- `copy` — copy the transcript to the clipboard.

## SQL Passthrough

- Anything that is not a built-in command is sent verbatim as SQL to MariaDB.
- It runs against the active database as `root` with no password.
- `DROP`, `TRUNCATE`, `DELETE`, `GRANT`, `REVOKE`, `KILL` and `RESET` apply immediately.
- There is no sandbox and no rollback.

## Examples

- Create a database: `create database_1`
- Select the database: `use database_1`
- List tables: `tables`
- Create a table: `CREATE TABLE users (id INT PRIMARY KEY, name VARCHAR(50))`
- Query data: `SELECT * FROM users`
- Write to Console: `say "Database ready"`
- Import SQL: `import database_1`
- Export data: `export data`

## Query Results

- Tables show column names, rows, row count and duration.
- More than 200 rows are reported as `... N rows omitted`.

## Import and Export

- Import uses SAF (`OpenDocument`) and runs in the background.
- It handles comments, `DELIMITER`, procedures, triggers, `CREATE DATABASE` and `USE`.
- Export uses `CreateDocument` and streams schema in foreign-key order.
- It also streams views, triggers and events, plus batched `INSERT`s.
- System databases are skipped.
- Stored routines, tablespaces, sequences and user grants are not exported.

## Backup and Restore

- The last imported `.sql` is kept as a rolling backup.
- Its path is `Documents/PawnMC/storage/database/pocketsamp_backup.sql`.
- The backup is replaced on every new import.
- It is reloaded automatically on restart or when the portal opens.
- The portal then announces it is ready to use again.
- `wipe` saves a backup to the same folder, then empties the target database.
"""
