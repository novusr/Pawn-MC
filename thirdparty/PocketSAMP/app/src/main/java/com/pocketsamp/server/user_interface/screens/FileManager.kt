package com.pocketsamp.server.user_interface.screens
import com.pocketsamp.server.engine_handler.runtimeFault
import com.pocketsamp.server.engine_handler.runtimeRequire

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import com.pocketsamp.server.user_interface._Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.pocketsamp.server.Locales
import com.pocketsamp.server.user_interface.pocketButtonInfoAction
import com.pocketsamp.server.configuration.Reader
import com.pocketsamp.server.configuration._DirectoryManager
import com.pocketsamp.server.engine_handler.filemanager.ArchiveExtractor
import com.pocketsamp.server.service_handler.Status
import com.pocketsamp.server.user_interface.theme.ServerThemeColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private enum class FileAction { CREATE_FILE, CREATE_FOLDER, RENAME, DELETE }

/** Maximum hits one search pass reports; deeper folders are left for a narrower query. */
internal const val FILE_SEARCH_MAX_HITS = 200

/**
 * One hit of a file search: the file that matched and the folder it was found under.
 *
 * [relativePath] is the path from the search start folder, so the result row can show
 * where inside the tree the file sits without leaking anything above the root.
 */
internal data class FileSearchHit(
    val file: File,
    val relativePath: String
)

/** Case-insensitive "contains" match of [name] against the query; blank query matches all. */
internal fun fileNameMatches(name: String, query: String): Boolean {
    val needle = query.trim()
    if (needle.isEmpty()) return true
    return name.lowercase().contains(needle.lowercase())
}

/**
 * Depth-first search for files and folders whose *name* contains [query], starting at
 * [directory] and descending into every subfolder.
 *
 * The start folder itself is never a hit. Symlink loops are broken by remembering the
 * canonical paths already visited, and a [FILE_SEARCH_MAX_HITS] cap keeps a huge tree
 * from locking the search up. The results come back sorted folders-first,
 * case-insensitively, like the tree itself.
 */
internal fun searchFiles(
    directory: File,
    query: String,
    isWithinRoot: (File) -> Boolean = { true },
    visited: MutableSet<String> = mutableSetOf()
): List<FileSearchHit> {
    val hits = mutableListOf<FileSearchHit>()

    fun walk(dir: File, relative: String): Boolean {
        val canonical = runCatching { dir.canonicalPath }.getOrNull() ?: dir.absolutePath
        if (!visited.add(canonical)) return false
        val children = runCatching { dir.listFiles() }.getOrNull().orEmpty()
            .filter(isWithinRoot)
            .sortedWith(compareBy<File> { !it.isDirectory }.thenBy { it.name.lowercase() })
        var capped = false
        for (child in children) {
            if (hits.size >= FILE_SEARCH_MAX_HITS) {
                capped = true
                break
            }
            val childRelative = if (relative.isEmpty()) child.name else "$relative/${child.name}"
            if (fileNameMatches(child.name, query)) {
                hits += FileSearchHit(child, childRelative)
            }
            if (child.isDirectory) {
                if (walk(child, childRelative)) capped = true
                if (hits.size >= FILE_SEARCH_MAX_HITS) {
                    capped = true
                    break
                }
            }
        }
        return capped
    }

    walk(directory, "")
    return hits
}
private data class ManagedFile(val file: File, val isDirectory: Boolean, val sizeBytes: Long)

/**
 * One visible line of the tree: the entry plus the two things the list needs to draw it.
 *
 * [depth] drives the hanging indent, [expanded] is only meaningful for folders.
 */
private data class FileRow(
    val entry: ManagedFile,
    val depth: Int,
    val expanded: Boolean
)

@Composable
fun _FileManager(status: Status, lang: Locales.Lang) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    fun t(key: String): String = Locales.text(lang, key)
    val serverActive = status != Status.STOPPED

    var root by remember {
        mutableStateOf(
            runCatching { _DirectoryManager.getServerDirectory(context) }
                .getOrNull() ?: _DirectoryManager.getTemplateDirectory()
        )
    }
    var currentDirectory by remember(root.absolutePath) { mutableStateOf(root) }
    // Confirmation gate for the return-to-startpoint button.
    var showResetConfirm by remember { mutableStateOf(false) }
    // Set when the root-folder button was tapped and more than one picker is installed.
    var showPickerSource by remember { mutableStateOf(false) }
    var entries by remember { mutableStateOf<List<ManagedFile>>(emptyList()) }
    /** Folders shown with their children; the root starts open. */
    var expandedPaths by remember(root.absolutePath) { mutableStateOf(setOf(root.absolutePath)) }
    /** A selected folder is also the destination for "new file" / "new folder". */
    var selectedFolder by remember(root.absolutePath) { mutableStateOf<File?>(null) }
    var loading by remember { mutableStateOf(false) }
    var directoryError by remember { mutableStateOf<String?>(null) }
    var operationError by remember { mutableStateOf<String?>(null) }
    var serverConfigExists by remember { mutableStateOf(false) }
    var refreshToken by remember { mutableStateOf(0) }
    var action by remember { mutableStateOf<FileAction?>(null) }
    var selectedEntry by remember { mutableStateOf<File?>(null) }
    /** Folder a create action was started from, frozen when the dialog opens. */
    var createTarget by remember { mutableStateOf(root) }
    val selectedItem = selectedEntry?.let { selected ->
        entries.firstOrNull { it.file.absolutePath == selected.absolutePath }
    }
    var name by remember { mutableStateOf("") }

    /**
     * Search: the eyeglass button opens the query field, every keystroke re-runs the
     * recursive search over the folder tree of the currently open server folder, and
     * the results replace the tree until the query is cleared or dismissed.
     */
    var showSearchDialog by remember { mutableStateOf(false) }
    var searchQuery by remember(root.absolutePath) { mutableStateOf("") }
    var replaceQuery by remember(root.absolutePath) { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<FileSearchHit>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    val searchActive = searchQuery.isNotBlank()

    /** Archive pending an extraction, plus the method choice dialog state. */
    var extractTarget by remember { mutableStateOf<File?>(null) }
    var extracting by remember { mutableStateOf(false) }
    var extractBusyName by remember { mutableStateOf<String?>(null) }

    /*
     * Upload: the user picks a document with the system picker, and it is copied
     * into the create destination (the selected folder, or the one open). The
     * picker does not write anything itself, so the file is streamed into the
     * server folder with the same safety checks the in-app create path uses.
     */
    val fileUploader = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val uploaded = withContext(Dispatchers.IO) {
                runCatching {
                    val destination = createDestinationFor(root, currentDirectory, selectedFolder)
                    runtimeRequire(destination.isDirectory && destination.canWrite()) { t("files.read.denied") }
                    runtimeRequire(isWithin(root.canonicalFile, destination.canonicalFile)) { t("files.outside.root") }
                    val displayName = queryDisplayName(context, uri) ?: return@runCatching null
                    val target = File(destination, displayName)
                    runtimeRequire(!target.exists()) { t("files.name.exists") }
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        target.outputStream().use { output -> input.copyTo(output) }
                    } ?: return@runCatching null
                    target.isFile
                }.getOrNull() == true
            }
            when {
                uploaded -> {
                    operationError = null
                    refreshToken++
                }
                else -> operationError = t("files.upload.failed")
            }
        }
    }
    val lifecycleOwner = context as? LifecycleOwner

    if (lifecycleOwner != null) {
        DisposableEffect(lifecycleOwner) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) refreshToken++
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }
    }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uri = result.data?.data
        /* Only runs when the user taps the open-folder button themselves; the
         * screen never opens the picker on its own anymore. */
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            val directory = _DirectoryManager.parseTreeUriToFile(uri)
            if (directory == null || !directory.isDirectory || !directory.canRead()) {
                operationError = t("files.folder.failed")
            } else if (serverActive) {
                operationError = t("files.folder.running")
            } else if (!_DirectoryManager.setServerDirectory(context, directory)) {
                operationError = t("files.operation.failed")
            } else {
                root = directory
                currentDirectory = directory
                expandedPaths = setOf(directory.absolutePath)
                selectedFolder = null
                operationError = null
            }
        }
    }

    LaunchedEffect(root.absolutePath, currentDirectory.absolutePath, refreshToken) {
        loading = true
        directoryError = null
        val result = withContext(Dispatchers.IO) {
            runCatching {
                val canonicalRoot = runCatching { root.canonicalFile }.getOrNull() ?: root
                val canonicalCurrent = runCatching { currentDirectory.canonicalFile }.getOrNull() ?: currentDirectory
                runtimeRequire(isWithin(canonicalRoot, canonicalCurrent)) { t("files.outside.root") }
                runtimeRequire(canonicalCurrent.isDirectory && canonicalCurrent.canRead()) { t("files.read.denied") }
                serverConfigExists = File(canonicalRoot, "server.cfg").isFile
                canonicalCurrent.listFiles()
                    ?.filter { entry -> isWithin(canonicalRoot, runCatching { entry.canonicalFile }.getOrNull() ?: entry) }
                    ?.mapNotNull { entry ->
                        // A probe failing on one entry (transient mount hiccup,
                        // permission blip) must not blank the whole listing.
                        runCatching {
                            ManagedFile(entry, entry.isDirectory, entry.length())
                        }.getOrNull()
                    }
                    ?.sortedWith(compareBy<ManagedFile> { !it.isDirectory }.thenBy { it.file.name.lowercase() })
                    ?: runtimeFault(t("files.read.denied"))
            }
        }
        result.onSuccess {
            entries = it
            if (selectedEntry != null && it.none { entry -> entry.file.absolutePath == selectedEntry?.absolutePath }) {
                selectedEntry = null
            }
        }
            .onFailure {
                entries = emptyList()
                directoryError = if (it is SecurityException) {
                    t("files.permission.denied")
                } else {
                    it.message ?: t("files.read.failed")
                }
            }
        loading = false
    }

    // Re-runs the recursive search whenever the query changes; results arrive on the
    // main thread while the walk itself stays off it.
    LaunchedEffect(searchActive, searchQuery, refreshToken, root.absolutePath) {
        if (!searchActive) {
            searchResults = emptyList()
            searching = false
            return@LaunchedEffect
        }
        searching = true
        val start = currentDirectory
        val safeRoot = runCatching { root.canonicalFile }.getOrNull() ?: root
        searchResults = withContext(Dispatchers.IO) {
            searchFiles(
                start,
                searchQuery,
                isWithinRoot = { candidate: File ->
                    isWithin(safeRoot, runCatching { candidate.canonicalFile }.getOrNull() ?: candidate)
                }
            )
        }
        searching = false
    }

    /** Renames matching result names without changing their parent directories. */
    fun performSearchAndReplace() {
        if (searchQuery.isBlank()) return
        if (serverActive) {
            operationError = t("files.rename.server.running")
            return
        }
        val hits = searchResults.toList()
        val query = searchQuery
        val replacement = replaceQuery
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    replaceSearchResultNames(root, hits, query, replacement)
                }
            }
            result.onSuccess {
                operationError = null
                searchResults = emptyList()
                searchQuery = ""
                replaceQuery = ""
                refreshToken++
            }.onFailure { e ->
                operationError = when (e) {
                    is FileRenameConflictException -> t("files.name.exists")
                    is FileRenamePermissionException, is SecurityException -> t("files.permission.denied")
                    is FileRenameOutsideRootException -> t("files.outside.root")
                    is FileRenameSourceMissingException -> t("files.item.unavailable")
                    is InvalidReplacementNameException -> t("files.invalid.name")
                    else -> {
                        val detail = e.message?.takeIf { it.isNotBlank() }
                        if (detail == null) t("files.rename.failed")
                        else "${t("files.rename.failed")} $detail"
                    }
                }
                refreshToken++
            }
        }
    }

    fun openXed(item: File, workspace: Boolean) {
        val isValidItem = if (workspace) item.isDirectory else item.isFile
        if (!isValidItem) {
            operationError = t("files.item.unavailable")
            return
        }
        if (!workspace && item.extension.lowercase() !in EDITABLE_EXTENSIONS) {
            operationError = t("files.edit.unsupported")
            return
        }
        runCatching {
            context.startActivity(
                android.content.Intent().apply {
                    setClassName(
                        context.packageName,
                          "com.rvdjv.pawnmc.user_interface.main.MainActivity"
                    )
                    this.action = ACTION_OPEN_XED
                    putExtra(EXTRA_XED_PATH, item.absolutePath)
                    putExtra(EXTRA_XED_WORKSPACE, workspace)
                    // The host shows the document under this name; without it the editor
                    // fell back to the path's own name, which for PocketSAMP's staging
                    // area reads like a bare number.
                    putExtra(EXTRA_XED_NAME, item.name)
                    addFlags(android.content.Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                }
            )
        }.onFailure {
            operationError = "${t("files.open.failed")}: ${it.localizedMessage.orEmpty()}"
        }
    }

    /**
     * Folder the next create action writes into.
     *
     * A selected folder wins - that is what makes tapping a nested folder and then "New
     * file" land inside it instead of silently going back to the root. Without a
     * selection the folder currently open is used.
     */
    fun createDestination(): File = createDestinationFor(root, currentDirectory, selectedFolder)

    /**
     * Runs the extraction of [archive] into the folder [method] picks, on the IO
     * dispatcher, and refreshes the tree when it lands. [customFolderName] lets
     * the method dialog supply the folder name for the new-folder route.
     */
    fun extractArchive(
        archive: File,
        method: ArchiveExtractor.Method,
        customFolderName: String? = null
    ) {
        if (serverActive) {
            operationError = t("files.extract.server.running")
            return
        }
        val safeRoot = runCatching { root.canonicalFile }.getOrNull() ?: root
        val destination = when (method) {
            ArchiveExtractor.Method.NEW_FOLDER -> {
                val folderName = customFolderName?.trim().orEmpty()
                if (!isSafeName(folderName)) {
                    operationError = t("files.invalid.name")
                    return
                }
                File(archive.parentFile ?: root, folderName)
            }
            else -> ArchiveExtractor.destinationFor(archive, method)
        }
        scope.launch {
            extracting = true
            extractBusyName = archive.name
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    runtimeRequire(isWithin(safeRoot, runCatching { destination.canonicalFile }.getOrNull() ?: destination)) {
                        t("files.outside.root")
                    }
                    runtimeRequire(ArchiveExtractor.isSupported(archive)) { t("files.extract.unsupported") }
                    ArchiveExtractor.extract(archive, destination)
                }
            }
            extracting = false
            extractBusyName = null
            outcome.onSuccess {
                operationError = null
                // Open the folder the content landed in so the result is visible.
                currentDirectory = destination
                expandedPaths = expandedPaths + destination.absolutePath
                selectedEntry = null
                selectedFolder = null
                refreshToken++
            }.onFailure {
                operationError = if (it is SecurityException) {
                    t("files.permission.denied")
                } else {
                    "${t("files.extract.failed")}: ${it.message.orEmpty()}"
                }
            }
        }
    }

    fun startCreate(kind: FileAction) {
        createTarget = createDestination()
        name = ""
        action = kind
    }

    fun toggleFolder(folder: File) {
        val path = folder.absolutePath
        expandedPaths = if (path in expandedPaths) expandedPaths - path else expandedPaths + path
    }

    /**
     * Flattens the tree into the visible rows.
     *
     * Children are listed straight from the disk when a folder is expanded, so a folder
     * that changed since the last scan shows its current content without a full refresh.
     */
    fun buildRows(nodes: List<ManagedFile>, depth: Int): List<FileRow> {
        val rows = mutableListOf<FileRow>()
        nodes.forEach { node ->
            val isExpanded = node.isDirectory && node.file.absolutePath in expandedPaths
            rows += FileRow(node, depth, isExpanded)
            if (isExpanded) {
                val children = node.file.listFiles()
                    ?.filter { isWithin(root.canonicalFile, it.canonicalFile) }
                    ?.map { ManagedFile(it, it.isDirectory, it.length()) }
                    ?.sortedWith(compareBy<ManagedFile> { !it.isDirectory }.thenBy { it.file.name.lowercase() })
                    .orEmpty()
                rows += buildRows(children, depth + 1)
            }
        }
        return rows
    }

    val rows = remember(entries, expandedPaths, root.absolutePath) { buildRows(entries, 0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ServerThemeColors.bg)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (selectedFolder != null) selectedFolder!!.absolutePath else currentDirectory.absolutePath,
                    fontSize = 11.sp,
                    color = ServerThemeColors.textSecondary,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            // Search: opens the query field for the folder tree currently open. The
            // toggle sits left of Refresh, so the row reads search / refresh / back / open.
            IconButton(
                onClick = pocketButtonInfoAction(
                    "files.search",
                    t("files.search")
                ) {
                    if (searchActive) {
                        showSearchDialog = false
                        searchQuery = ""
                        replaceQuery = ""
                        searchResults = emptyList()
                        selectedEntry = null
                        selectedFolder = null
                    } else {
                        showSearchDialog = true
                    }
                }
            ) {
                Icon(
                    imageVector = if (searchActive) Icons.Default.Close else _Icons.SearchMagnify,
                    contentDescription = t("files.search"),
                    tint = ServerThemeColors.accent
                )
            }
            IconButton(
                onClick = pocketButtonInfoAction("files.refresh", t("files.refresh")) { refreshToken++ }
            ) {
                Icon(Icons.Default.Refresh, contentDescription = t("files.refresh"), tint = ServerThemeColors.accent)
            }
            // Return-to-startpoint: re-points the server folder at the template
            // extraction, with a confirmation dialog first because the current
            // working folder is left behind.
            IconButton(
                enabled = !serverActive,
                onClick = pocketButtonInfoAction("files.reset_root", t("files.reset.root")) {
                    showResetConfirm = true
                }
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = t("files.reset.root"), tint = ServerThemeColors.accent)
            }
            // Tapping asks *which* picker first when a third-party manager (ZArchiver and
            // friends) is installed; without one the system picker opens straight away,
            // exactly as before.
            IconButton(
                enabled = !serverActive,
                onClick = pocketButtonInfoAction("files.choose_root", t("files.choose.root")) {
                    if (pocketsampThirdPartyPickers(context).isNotEmpty()) {
                        showPickerSource = true
                    } else {
                        folderPicker.launch(pocketsampFolderPickerIntent())
                    }
                }
            ) {
                Icon(_Icons.FolderRectOpen, contentDescription = t("files.choose.root"), tint = ServerThemeColors.accent)
            }
            if (showPickerSource) {
                PocketSampPickerSourceDialog(
                    targets = pocketsampThirdPartyPickers(context),
                    onSystemPick = {
                        showPickerSource = false
                        folderPicker.launch(pocketsampFolderPickerIntent())
                    },
                    onPackagePick = { packageName ->
                        showPickerSource = false
                        val explicit = pocketsampFolderPickerIntent().setPackage(packageName)
                        val handled = runCatching {
                            folderPicker.launch(explicit)
                            true
                        }.getOrDefault(false)
                        if (!handled) folderPicker.launch(pocketsampFolderPickerIntent())
                    },
                    onDismiss = { showPickerSource = false }
                )
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = ServerThemeColors.card)) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (serverConfigExists) t("files.server.ready") else t("files.server.missing"),
                    modifier = Modifier.weight(1f),
                    color = if (serverConfigExists) ServerThemeColors.success else ServerThemeColors.warn,
                    style = MaterialTheme.typography.bodySmall
                )
                if (!serverConfigExists) {
                    TextButton(
                        onClick = pocketButtonInfoAction(
                            "files.create_default_config",
                            t("files.create.defaults")
                        ) {
                            scope.launch {
                                val created = withContext(Dispatchers.IO) {
                                    runCatching { Reader.ensureDefaultConfig(root) }.isSuccess
                                }
                                if (created) {
                                    operationError = null
                                    refreshToken++
                                } else {
                                    operationError = t("files.create.failed")
                                }
                            }
                        }
                    ) {
                        Text(t("files.create.defaults"), fontSize = 11.sp, maxLines = 1)
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                enabled = currentDirectory.absolutePath != root.absolutePath,
                onClick = pocketButtonInfoAction("files.parent", t("files.parent")) {
                    currentDirectory.parentFile?.let { parent ->
                        if (isWithin(root.canonicalFile, parent.canonicalFile)) {
                            currentDirectory = parent
                            selectedFolder = null
                            selectedEntry = null
                        }
                    }
                },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                Spacer(Modifier.size(6.dp))
                Text(t("files.parent"), maxLines = 1)
            }
            OutlinedButton(
                onClick = pocketButtonInfoAction("files.new_folder", "New") {
                    startCreate(FileAction.CREATE_FOLDER)
                },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.CreateNewFolder, contentDescription = null)
                Spacer(Modifier.size(6.dp))
                Text("New", maxLines = 1)
            }
            OutlinedButton(
                onClick = pocketButtonInfoAction("files.new_file", t("files.new.file")) {
                    startCreate(FileAction.CREATE_FILE)
                },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.AutoMirrored.Filled.NoteAdd, contentDescription = null)
                Spacer(Modifier.size(6.dp))
                Text(t("files.new.file"), maxLines = 1)
            }
        }
        OutlinedButton(
            onClick = pocketButtonInfoAction("files.upload", t("files.upload")) {
                fileUploader.launch(arrayOf("*/*"))
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(t("files.upload"), maxLines = 1)
        }

        Text(
            text = t("files.target") + ": " + createDestination().name,
            style = MaterialTheme.typography.labelSmall,
            color = ServerThemeColors.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        operationError?.let { ErrorMessage(it) }
        directoryError?.let { ErrorMessage("${t("files.read.failed")}: $it") }

        when {
            searchActive -> when {
                searching -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = ServerThemeColors.accent)
                }
                searchResults.isEmpty() -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(t("files.search.none"), color = ServerThemeColors.textSecondary)
                }
                else -> LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 60.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    item {
                        Text(
                            text = t("files.search.count").replace("{count}", searchResults.size.toString()),
                            style = MaterialTheme.typography.labelSmall,
                            color = ServerThemeColors.textMuted
                        )
                    }
                    items(searchResults, key = { it.file.absolutePath }) { hit ->
                        val isDir = hit.file.isDirectory
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = if (selectedEntry?.absolutePath == hit.file.absolutePath)
                                    ServerThemeColors.accent.copy(alpha = 0.12f) else ServerThemeColors.card
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(onClick = pocketButtonInfoAction(
                                        "files.search_result",
                                        hit.file.name
                                    ) {
                                        selectedEntry = hit.file
                                        selectedFolder = if (isDir) hit.file else null
                                    })
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (isDir) _Icons.FolderRect else _Icons.FilePaper,
                                    contentDescription = null,
                                    tint = ServerThemeColors.accent,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                                    Text(hit.file.name, color = ServerThemeColors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        hit.relativePath,
                                        color = ServerThemeColors.textMuted,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
            loading -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = ServerThemeColors.accent)
            }
            directoryError == null && entries.isEmpty() -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(t("files.empty"), color = ServerThemeColors.textSecondary)
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 60.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(rows, key = { it.entry.file.absolutePath }) { row ->
                        val entry = row.entry
                        FileEntry(
                            entry = entry,
                            depth = row.depth,
                            expanded = row.expanded,
                            selected = selectedEntry?.absolutePath == entry.file.absolutePath,
                            folderSelected = entry.isDirectory &&
                                selectedFolder?.absolutePath == entry.file.absolutePath,
                            onSelect = {
                                selectedEntry = entry.file
                                // Selecting a folder also aims the create buttons at it.
                                selectedFolder = if (entry.isDirectory) entry.file else null
                            },
                            onToggle = {
                                if (entry.isDirectory) {
                                    toggleFolder(entry.file)
                                    selectedFolder = entry.file
                                }
                            },
                            onOpenWorkspace = { openXed(entry.file, workspace = true) },
                            onEdit = { openXed(entry.file, workspace = false) },
                            onExtract = {
                                selectedEntry = entry.file
                                extractTarget = entry.file
                            },
                            onRename = {
                                selectedEntry = entry.file
                                name = entry.file.name
                                action = FileAction.RENAME
                            },
                            onDelete = {
                                selectedEntry = entry.file
                                action = FileAction.DELETE
                            },
                            renameLabel = t("files.rename"),
                            deleteLabel = t("files.delete"),
                            editLabel = t("files.edit"),
                            workspaceLabel = t("files.open.workspace"),
                            folderLabel = t("files.folder"),
                            expandLabel = t("files.expand"),
                            collapseLabel = t("files.collapse"),
                            extractLabel = t("files.extract"),
                            extractSupported = !entry.isDirectory && ArchiveExtractor.isSupported(entry.file)
                        )
                    }
                }
                selectedItem?.let { selected ->
                    val selectedFile = selected.file
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = 58.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (selected.isDirectory) {
                            OutlinedButton(
                                onClick = pocketButtonInfoAction("files.browse", t("files.browse")) {
                                    currentDirectory = selectedFile
                                    selectedEntry = null
                                    selectedFolder = selectedFile
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text(t("files.browse"), maxLines = 1) }
                            OutlinedButton(
                                onClick = pocketButtonInfoAction(
                                    "files.open_workspace",
                                    t("files.open.workspace")
                                ) { openXed(selectedFile, workspace = true) },
                                modifier = Modifier.weight(1f)
                            ) { Text(t("files.open.workspace"), maxLines = 1) }
                        } else {
                            OutlinedButton(
                                onClick = pocketButtonInfoAction("files.edit", t("files.edit")) {
                                    openXed(selectedFile, workspace = false)
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = null)
                                Spacer(Modifier.size(6.dp))
                                Text(t("files.edit"), maxLines = 1)
                            }
                        }
                        // Archives get their own quick action; plain files keep Edit.
                        if (ArchiveExtractor.isSupported(selectedFile)) {
                            OutlinedButton(
                                onClick = pocketButtonInfoAction("files.extract", t("files.extract")) {
                                    extractTarget = selectedFile
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Unarchive, contentDescription = null)
                                Spacer(Modifier.size(6.dp))
                                Text(t("files.extract"), maxLines = 1)
                            }
                        }
                        IconButton(
                            onClick = pocketButtonInfoAction("files.rename", t("files.rename")) {
                                name = selectedFile.name
                                action = FileAction.RENAME
                            }
                        ) {
                            Icon(Icons.Default.DriveFileRenameOutline, contentDescription = t("files.rename"))
                        }
                        IconButton(
                            onClick = pocketButtonInfoAction("files.delete", t("files.delete")) {
                                action = FileAction.DELETE
                            }
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = t("files.delete"), tint = ServerThemeColors.danger)
                        }
                    }
                }
            }
        }
    }

    val activeAction = action

    // Confirmation before the server folder is re-pointed at the template.
    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text(t("files.reset.title")) },
            text = {
                Text(t("files.reset.text").replace("{dir}", selectedFolder?.absolutePath ?: currentDirectory.absolutePath))
            },
            confirmButton = {
                TextButton(onClick = pocketButtonInfoAction(
                    "files.reset_confirm",
                    t("files.reset.confirm")
                ) {
                    showResetConfirm = false
                    val reset = _DirectoryManager.resetToDefaultDirectory(context)
                    selectedFolder = reset
                    currentDirectory = reset
                    refreshToken++
                }) { Text(t("files.reset.confirm")) }
            },
            dismissButton = {
                TextButton(onClick = pocketButtonInfoAction("files.reset_cancel", t("perm.close")) {
                    showResetConfirm = false
                }) { Text(t("perm.close")) }
            }
        )
    }

    /**
     * Extraction method chooser: a new folder with a typed name, the archive's
     * own name as the folder, or straight into the folder holding the archive.
     */
    extractTarget?.let { archive ->
        var customName by remember(archive.absolutePath) {
            mutableStateOf(archive.nameWithoutExtension + "_extracted")
        }
        AlertDialog(
            onDismissRequest = { if (!extracting) extractTarget = null },
            title = { Text(t("files.extract.method.title")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(t("files.extract.method.desc"), style = MaterialTheme.typography.bodySmall, color = ServerThemeColors.textSecondary)
                    // Name field lives above its button so focus and scrolling
                    // behave like any other dialog input.
                    OutlinedTextField(
                        value = customName,
                        onValueChange = { customName = it },
                        label = { Text(t("files.extract.method.new_folder")) },
                        singleLine = true,
                        enabled = !extracting,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        enabled = !extracting,
                        onClick = pocketButtonInfoAction(
                            "files.extract.new_folder",
                            t("files.extract.method.new_folder")
                        ) {
                            extractTarget = null
                            extractArchive(archive, ArchiveExtractor.Method.NEW_FOLDER, customName)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(t("files.extract.method.new_folder"))
                    }
                    OutlinedButton(
                        enabled = !extracting,
                        onClick = pocketButtonInfoAction(
                            "files.extract.archive_folder",
                            t("files.extract.method.archive_name")
                        ) {
                            extractTarget = null
                            extractArchive(archive, ArchiveExtractor.Method.ARCHIVE_FOLDER)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(t("files.extract.method.archive_name"))
                    }
                    OutlinedButton(
                        enabled = !extracting,
                        onClick = pocketButtonInfoAction(
                            "files.extract.direct",
                            t("files.extract.method.direct")
                        ) {
                            extractTarget = null
                            extractArchive(archive, ArchiveExtractor.Method.DIRECT)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(t("files.extract.method.direct"))
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(
                    enabled = !extracting,
                    onClick = pocketButtonInfoAction("files.extract.cancel", t("files.cancel")) {
                        extractTarget = null
                    }
                ) { Text(t("files.cancel")) }
            }
        )
    }

    if (extracting) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text(t("files.extract.running.title")) },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator(color = ServerThemeColors.accent, modifier = Modifier.size(22.dp))
                    Text(t("files.extract.running").replace("{name}", extractBusyName.orEmpty()))
                }
            },
            confirmButton = {}
        )
    }

    // Search & Replace dialog: opens when the eyeglass button is tapped.
    // The replace field is optional — leave it empty to only search.
    if (showSearchDialog) {
        AlertDialog(
            onDismissRequest = {
                showSearchDialog = false
                searchQuery = ""
                replaceQuery = ""
                searchResults = emptyList()
                selectedEntry = null
                selectedFolder = null
            },
            title = { Text(t("files.search.dialog.title")) },
            text = {
                Column {
                    if (serverActive) {
                        Text(
                            text = t("files.rename.server.running"),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = { Text(t("files.search")) },
                        placeholder = { Text(t("files.search.hint")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = replaceQuery,
                        onValueChange = { replaceQuery = it },
                        label = { Text(t("files.search.replace")) },
                        placeholder = { Text(t("files.search.replace.hint")) },
                        singleLine = true,
                        enabled = !serverActive,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = pocketButtonInfoAction(
                        "files.search.apply",
                        if (!serverActive && replaceQuery.isNotEmpty()) {
                            t("files.search.btn.replace")
                        } else {
                            t("files.search.btn.search")
                        }
                    ) {
                        showSearchDialog = false
                        if (!serverActive && replaceQuery.isNotEmpty()) {
                            performSearchAndReplace()
                        }
                    }
                ) {
                    Text(
                        if (!serverActive && replaceQuery.isNotEmpty()) {
                            t("files.search.btn.replace")
                        } else {
                            t("files.search.btn.search")
                        }
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = pocketButtonInfoAction("files.search.cancel", t("files.cancel")) {
                    showSearchDialog = false
                    searchQuery = ""
                    replaceQuery = ""
                    searchResults = emptyList()
                    selectedEntry = null
                    selectedFolder = null
                }) { Text(t("files.cancel")) }
            }
        )
    }

    if (activeAction != null) {
        val deleting = activeAction == FileAction.DELETE
        AlertDialog(
            onDismissRequest = { action = null },
            title = {
                Text(
                    when (activeAction) {
                        FileAction.CREATE_FILE -> t("files.new.file")
                        FileAction.CREATE_FOLDER -> "New"
                        FileAction.RENAME -> t("files.rename")
                        FileAction.DELETE -> t("files.delete")
                    }
                )
            },
            text = {
                if (deleting) {
                    Text(t("files.delete.confirm").replace("{name}", selectedEntry?.name.orEmpty()))
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (activeAction != FileAction.RENAME) {
                            Text(
                                text = "${t("files.target")}: ${createTarget.absolutePath}",
                                style = MaterialTheme.typography.labelSmall,
                                color = ServerThemeColors.textMuted
                            )
                        }
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            label = { Text(t("files.name")) },
                            singleLine = true
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = pocketButtonInfoAction(
                        "files.action.confirm.${activeAction.name.lowercase()}",
                        when (activeAction) {
                            FileAction.CREATE_FILE -> t("files.new.file")
                            FileAction.CREATE_FOLDER -> "New"
                            FileAction.RENAME -> t("files.rename")
                            FileAction.DELETE -> t("files.delete")
                        }
                    ) {
                        val target = selectedEntry
                        val requestedName = name.trim()
                        val safeRoot = root
                        // Frozen when the dialog opened, so a refresh in the background
                        // cannot move a create action to a different folder mid-typing.
                        val newParent = createTarget
                        scope.launch {
                            val result = withContext(Dispatchers.IO) {
                                runCatching {
                                    val safeRootCanonical = safeRoot.canonicalFile
                                    if (activeAction == FileAction.DELETE) {
                                        runtimeRequire(target != null && isWithin(safeRootCanonical, target.canonicalFile)) { t("files.outside.root") }
                                        val deleteTarget = target ?: runtimeFault(t("files.operation.failed"))
                                        runtimeRequire(deleteEntry(deleteTarget, safeRootCanonical)) { t("files.delete.failed") }
                                    } else {
                                        runtimeRequire(isSafeName(requestedName)) { t("files.invalid.name") }
                                        val parent = if (activeAction == FileAction.RENAME) {
                                            runtimeRequire(target != null && isWithin(safeRootCanonical, target.canonicalFile)) { t("files.outside.root") }
                                            val renameTarget = target ?: runtimeFault(t("files.operation.failed"))
                                            renameTarget.parentFile ?: runtimeFault(t("files.operation.failed"))
                                        } else {
                                            runtimeRequire(isWithin(safeRootCanonical, newParent.canonicalFile)) { t("files.outside.root") }
                                            runtimeRequire(newParent.isDirectory) { t("files.folder.failed") }
                                            newParent
                                        }
                                        val destination = File(parent, requestedName)
                                        runtimeRequire(isWithin(safeRootCanonical, destination.canonicalFile)) { t("files.outside.root") }
                                        when (activeAction) {
                                            FileAction.CREATE_FILE -> {
                                                runtimeRequire(!destination.exists()) { t("files.name.exists") }
                                                runtimeRequire(destination.createNewFile()) { t("files.create.failed") }
                                            }
                                            FileAction.CREATE_FOLDER -> {
                                                runtimeRequire(!destination.exists()) { t("files.name.exists") }
                                                runtimeRequire(destination.mkdir()) { t("files.create.failed") }
                                                // Open the new folder so its content is directly visible.
                                                expandedPaths = expandedPaths + parent.absolutePath
                                            }
                                            FileAction.RENAME -> {
                                                runtimeRequire(!destination.exists()) { t("files.name.exists") }
                                                runtimeRequire(target!!.renameTo(destination)) { t("files.rename.failed") }
                                            }
                                            FileAction.DELETE -> Unit
                                        }
                                    }
                                }
                            }
                            result.onSuccess {
                                operationError = null
                                refreshToken++
                            }.onFailure {
                                operationError = if (it is SecurityException) {
                                    t("files.permission.denied")
                                } else {
                                    it.message ?: t("files.operation.failed")
                                }
                            }
                            action = null
                        }
                    }
                ) { Text(if (deleting) t("files.delete") else t("files.save")) }
            },
            dismissButton = {
                TextButton(
                    onClick = pocketButtonInfoAction("files.action.cancel", t("files.cancel")) {
                        action = null
                    }
                ) { Text(t("files.cancel")) }
            }
        )
    }
}

@Composable
private fun FileEntry(
    entry: ManagedFile,
    depth: Int,
    expanded: Boolean,
    selected: Boolean,
    folderSelected: Boolean,
    onSelect: () -> Unit,
    onToggle: () -> Unit,
    onOpenWorkspace: () -> Unit,
    onEdit: () -> Unit,
    onExtract: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    renameLabel: String,
    deleteLabel: String,
    editLabel: String,
    workspaceLabel: String,
    folderLabel: String,
    expandLabel: String,
    collapseLabel: String,
    extractLabel: String,
    extractSupported: Boolean
) {
    val file = entry.file
    var showActions by remember(file.absolutePath) { mutableStateOf(false) }
    val highlight = selected || folderSelected
    Card(colors = CardDefaults.cardColors(containerColor = ServerThemeColors.card)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = (depth * 16).dp)
                .clickable(
                    onClick = pocketButtonInfoAction(
                        "files.select_entry",
                        if (entry.isDirectory) folderLabel else file.name
                    ) { onSelect() }
                )
                .background(if (highlight) ServerThemeColors.accent.copy(alpha = 0.12f) else Color.Transparent)
                .padding(start = 8.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (entry.isDirectory) {
                IconButton(
                    onClick = pocketButtonInfoAction(
                        "files.toggle_folder",
                        if (expanded) collapseLabel else expandLabel,
                        onToggle
                    ),
                    modifier = Modifier.size(26.dp)
                ) {
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandMore
                        else Icons.Default.ChevronRight,
                        contentDescription = if (expanded) collapseLabel else expandLabel,
                        tint = ServerThemeColors.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            } else {
                Spacer(Modifier.size(26.dp))
            }
            Icon(
                imageVector = if (entry.isDirectory) if (expanded) _Icons.FolderRectOpen else _Icons.FolderRect else _Icons.FilePaper,
                contentDescription = null,
                tint = ServerThemeColors.accent,
                modifier = Modifier.size(20.dp)
            )
            Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                Text(file.name, color = ServerThemeColors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    text = if (entry.isDirectory) folderLabel else formatSize(entry.sizeBytes),
                    color = ServerThemeColors.textMuted,
                    style = MaterialTheme.typography.labelSmall
                )
            }
            Box {
                IconButton(
                    onClick = pocketButtonInfoAction("files.actions", "More file actions") {
                        showActions = true
                    }
                ) {
                    Icon(Icons.Default.MoreVert, contentDescription = null, tint = ServerThemeColors.textSecondary)
                }
                DropdownMenu(
                    expanded = showActions,
                    onDismissRequest = { showActions = false }
                ) {
                    if (entry.isDirectory) {
                        DropdownMenuItem(
                            text = { Text(if (expanded) collapseLabel else expandLabel) },
                            leadingIcon = {
                                Icon(
                                    if (expanded) Icons.Default.ExpandMore
                                    else Icons.Default.ChevronRight,
                                    contentDescription = null
                                )
                            },
                            onClick = pocketButtonInfoAction(
                                "files.menu.toggle_folder",
                                if (expanded) collapseLabel else expandLabel
                            ) { showActions = false; onToggle() }
                        )
                        DropdownMenuItem(
                            text = { Text(workspaceLabel) },
                            leadingIcon = { Icon(_Icons.FolderRect, contentDescription = null) },
                            onClick = pocketButtonInfoAction(
                                "files.menu.open_workspace",
                                workspaceLabel
                            ) { showActions = false; onOpenWorkspace() }
                        )
                    } else if (extractSupported) {
                        // An archive gets the extraction entry instead of Edit:
                        // the payload is compressed data, not editable text.
                        DropdownMenuItem(
                            text = { Text(extractLabel) },
                            leadingIcon = {
                                Icon(Icons.Default.Unarchive, contentDescription = null)
                            },
                            onClick = pocketButtonInfoAction(
                                "files.menu.extract",
                                extractLabel
                            ) { showActions = false; onExtract() }
                        )
                    } else {
                        DropdownMenuItem(
                            text = { Text(editLabel) },
                            leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                            onClick = pocketButtonInfoAction(
                                "files.menu.edit",
                                editLabel
                            ) { showActions = false; onEdit() }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(renameLabel) },
                        leadingIcon = { Icon(Icons.Default.DriveFileRenameOutline, contentDescription = null) },
                        onClick = pocketButtonInfoAction(
                            "files.menu.rename",
                            renameLabel
                        ) { showActions = false; onRename() }
                    )
                    DropdownMenuItem(
                        text = { Text(deleteLabel) },
                        leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
                        onClick = pocketButtonInfoAction(
                            "files.menu.delete",
                            deleteLabel
                        ) { showActions = false; onDelete() }
                    )
                }
            }
        }
    }
}

@Composable
private fun ErrorMessage(message: String) {
    Text(message, color = ServerThemeColors.danger, style = MaterialTheme.typography.bodySmall)
}

/**
 * Resolves where "new file"/"new folder" should be created.
 *
 * The selected folder always wins over the folder currently open, because the user picked
 * it on purpose (usually a nested folder). A selection that is not a real folder inside
 * the workspace root - deleted meanwhile, or outside the root - is ignored, so the create
 * action falls back to the open folder instead of failing or escaping the tree.
 */
internal fun createDestinationFor(root: File, currentDirectory: File, selectedFolder: File?): File {
    if (selectedFolder == null || !selectedFolder.isDirectory) return currentDirectory
    return runCatching {
        if (isWithin(root.canonicalFile, selectedFolder.canonicalFile)) selectedFolder else currentDirectory
    }.getOrDefault(currentDirectory)
}

internal fun isWithin(root: File, candidate: File): Boolean {
    val rootPath = runCatching { root.canonicalPath }.getOrNull() ?: root.absolutePath
    val candidatePath = runCatching { candidate.canonicalPath }.getOrNull() ?: candidate.absolutePath
    if (candidatePath == rootPath) return true
    if (candidatePath.startsWith(rootPath + File.separator)) return true
    // Some Android mounts expose the same folder under two absolute paths
    // (`/sdcard` vs `/storage/emulated/0`); normalizing the slashes lets the
    // alias pair through so a valid folder is not rejected as "outside root".
    val normalizedRoot = rootPath.replace('\\', '/').trimEnd('/')
    val normalizedCandidate = candidatePath.replace('\\', '/').trimEnd('/')
    return normalizedCandidate == normalizedRoot ||
        normalizedCandidate.startsWith(normalizedRoot + "/")
}

/** Display name of a picker [uri], used as the uploaded file's name. */
private fun queryDisplayName(context: android.content.Context, uri: android.net.Uri): String? =
    runCatching {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            val raw = if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
            // The provider's display name is user-controlled: sanitize it down to a
            // single path component, then still refuse anything that would escape
            // the destination folder (`..`, separators, empty).
            raw?.let { name ->
                name.substringAfterLast('/').substringAfterLast('\\').takeIf { isSafeName(it) }
            }
        }
    }.getOrNull()

internal fun isSafeName(name: String): Boolean =
    name.isNotBlank() && name != "." && name != ".." &&
        !name.contains('/') && !name.contains('\\') &&
        name.none { it.isISOControl() }

private fun deleteEntry(file: File, root: File): Boolean {
    if (!isWithin(root, file.canonicalFile)) return false
    if (!file.isDirectory || file.canonicalFile != file.absoluteFile) {
        return file.delete()
    }
    val children = file.listFiles() ?: return false
    for (child in children) {
        if (!deleteEntry(child, root)) return false
    }
    return file.delete()
}

private fun formatSize(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "${bytes / 1024} KB"
    else -> "${bytes / (1024 * 1024)} MB"
}

private const val ACTION_OPEN_XED = "com.rvdjv.pawnmc.action.OPEN_XED_PATH"
private const val EXTRA_XED_PATH = "com.rvdjv.pawnmc.extra.XED_PATH"
private const val EXTRA_XED_NAME = "com.rvdjv.pawnmc.extra.XED_NAME"
private const val EXTRA_XED_WORKSPACE = "com.rvdjv.pawnmc.extra.XED_WORKSPACE"
private val EDITABLE_EXTENSIONS = setOf(
    "pwn", "pawn", "inc", "p", "txt", "cfg", "ini", "json", "sql", "log", "xml", "yml", "yaml"
)

private data class PocketSampPickerTarget(val packageName: String, val label: String)

/** Third-party folder pickers that may answer [android.content.Intent.ACTION_OPEN_DOCUMENT_TREE]. */
private val POCKETSAMP_THIRD_PARTY_PICKERS = linkedMapOf(
    "com.zarchiver" to "ZArchiver",
    "com.zarchiver.pro" to "ZArchiver Pro",
    "ru.zdevs.zarchiver" to "ZArchiver",
    "com.speedsoftware.rootexplorer" to "Root Explorer",
    "com.alphainventor.filemanager" to "File Manager",
    "com.mixplorer" to "MiXplorer"
)

private fun pocketsampThirdPartyPickers(context: android.content.Context): List<PocketSampPickerTarget> {
    val pm = context.packageManager
    return POCKETSAMP_THIRD_PARTY_PICKERS.mapNotNull { (packageName, label) ->
        val installed = runCatching { pm.getPackageInfo(packageName, 0) }.isSuccess
        if (installed) PocketSampPickerTarget(packageName, label) else null
    }
}

/**
 * Picks between the system folder picker and an installed file manager.
 *
 * The dialog never shows the built-in browser because PocketSAMP's file screen is
 * already a browser of its own; the point here is only to let ZArchiver answer the
 * intent when the user browses with it.
 */
@Composable
private fun PocketSampPickerSourceDialog(
    targets: List<PocketSampPickerTarget>,
    onSystemPick: () -> Unit,
    onPackagePick: (String) -> Unit,
    onDismiss: () -> Unit
) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose a folder picker") },
        text = {
            Column {
                androidx.compose.material3.TextButton(
                    onClick = pocketButtonInfoAction(
                        "files.picker.system",
                        "System folder picker",
                        onSystemPick
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("System picker") }
                targets.forEach { target ->
                    androidx.compose.material3.TextButton(
                        onClick = pocketButtonInfoAction(
                            "files.picker.third_party",
                            target.label
                        ) { onPackagePick(target.packageName) },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(target.label) }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            androidx.compose.material3.TextButton(
                onClick = pocketButtonInfoAction("files.picker.cancel", "Cancel", onDismiss)
            ) { Text("Cancel") }
        }
    )
}

private fun pocketsampFolderPickerIntent(): android.content.Intent = android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
    addFlags(
        android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
            android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
            android.content.Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
    )
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
        putExtra(
            android.provider.DocumentsContract.EXTRA_INITIAL_URI,
            android.net.Uri.parse("content://com.android.externalstorage.documents/document/primary%3ADownload")
        )
    }
}
