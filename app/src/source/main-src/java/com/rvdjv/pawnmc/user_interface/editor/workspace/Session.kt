package com.rvdjv.pawnmc.user_interface.editor.workspace
import com.rvdjv.pawnmc.apps_data.data_logging.faultCheck
import com.rvdjv.pawnmc.apps_data.data_logging.PawnMcFault

import android.content.Context
import android.os.Build
import android.os.FileObserver
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rvdjv.pawnmc.apps_data.data_config.ContentConfig
import com.rvdjv.pawnmc.apps_data.data_config.ContentConfigFile
import com.rvdjv.pawnmc.apps_data.data_config.PathStore
import com.rvdjv.pawnmc.user_interface.editor.xedapi.EditorScreen
import com.rvdjv.pawnmc.user_interface.editor.xedapi.EditorViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Hard cap on how many entries a workspace scan materialises. */
private const val MAX_WORKSPACE_ENTRIES = 4000
private class WorkspaceScanBudget(var remaining: Int = MAX_WORKSPACE_ENTRIES) {
    var truncated: Boolean = false
}

/** Hard cap on how deep a workspace scan descends. */
private const val MAX_WORKSPACE_DEPTH = 8

/** Hard cap on how many hits a workspace search reports. */
private const val MAX_SEARCH_HITS = 300
private const val MAX_WATCHED_DIRECTORIES = 512
private const val FILE_CHANGE_DEBOUNCE_MS = 250L

/** How many folders may be open at the same time. */
const val MAX_OPEN_WORKSPACES = 3

/** Upper bound of tabs reopened from a previous session, per workspace. */
internal const val MAX_RESTORED_TABS = 20

/** Delay between two sequential tab restores, so a big session opens gradually. */
internal const val TAB_RESTORE_DELAY_MS = 120L

internal fun normalizeNewPawnFileName(requestedName: String): String? {
    val name = requestedName.trim()
    if (name.isBlank() || name == "." || name == ".." || name.contains('/') || name.contains('\\')) {
        return null
    }

    val extension = name.substringAfterLast('.', "").lowercase()
    val fileName = if (extension.isBlank()) "$name.pwn" else name
    val finalExtension = fileName.substringAfterLast('.', "").lowercase()
    val baseName = fileName.substringBeforeLast('.', "")
    return fileName.takeIf {
        baseName.isNotBlank() && finalExtension in setOf("pawn", "pwn", "p", "inc")
    }
}

internal fun normalizeNewFolderName(requestedName: String): String? {
    val name = requestedName.trim()
    return name.takeIf {
        it.isNotBlank() &&
            it != "." &&
            it != ".." &&
            !it.contains('/') &&
            !it.contains('\\') &&
            it.none { character -> character.isISOControl() }
    }
}

/** A file or folder of an opened workspace, with its children already scanned. */
data class WorkspaceNode(
    val file: File,
    val isDirectory: Boolean,
    val children: List<WorkspaceNode> = emptyList()
) {
    /** Path used as the collapse key, so two folders never share an identity. */
    val key: String get() = file.absolutePath
}

/**
 * A folder opened in the PawnMC editor, with its own tree, editors and search.
 *
 * [onDocumentsChanged] is the session's observation hook: it is called whenever the
 * open-editor list of this folder changes, so the host can invalidate whatever it derived
 * from "does this workspace own the active file?".
 */
class Workspace(
    val root: File,
    private val onDocumentsChanged: () -> Unit = {}
) {

    val name: String = root.name

    /** Scanned folder tree, folders first then files, both sorted case-insensitively. */
    var tree by mutableStateOf<List<WorkspaceNode>>(emptyList())
        private set
    var isScanTruncated by mutableStateOf(false)
        private set

    /** Folders whose children are hidden. */
    var collapsedPaths by mutableStateOf<Set<String>>(emptySet())
        private set

    /** Files opened in editors, most recently opened last. */
    val documents = mutableStateListOf<OpenDocument>()

    /** Absolute path of the file shown in the editor for this workspace. */
    var activePath by mutableStateOf<String?>(null)
        private set

    val activeDocument: OpenDocument?
        get() = documents.firstOrNull { it.file.absolutePath == activePath }

    val hasDirtyDocuments: Boolean get() = documents.any { it.isDirty }

    fun isExpanded(node: WorkspaceNode): Boolean = node.key !in collapsedPaths

    fun toggleFolder(node: WorkspaceNode) {
        if (!node.isDirectory) return
        collapsedPaths = if (isExpanded(node)) collapsedPaths + node.key else collapsedPaths - node.key
    }

    fun assignTree(scanned: List<WorkspaceNode>, truncated: Boolean = false) {
        tree = scanned
        isScanTruncated = truncated
    }

    fun addDocument(document: OpenDocument) {
        documents.add(document)
        // The editor decides whether the active file is a standalone buffer by looking
        // whether any workspace owns it; nothing reached the snapshot system from this
        // list before, so the canvas kept showing the previous file.
        onDocumentsChanged()
    }

    /** Points the document at [newFile] after a rename and follows the active tab. */
    fun repathDocument(document: OpenDocument, newFile: File) {
        val oldPath = document.file.absolutePath
        if (oldPath == newFile.absolutePath) return
        document.repathTo(newFile)
        if (activePath == oldPath) activePath = newFile.absolutePath
        onDocumentsChanged()
    }

    fun removeDocument(path: String) {
        val index = documents.indexOfFirst { it.file.absolutePath == path }
        if (index >= 0) documents.removeAt(index)
        if (activePath == path) {
            activePath = documents.getOrNull(documents.lastIndex)?.file?.absolutePath
        }
        if (index >= 0) onDocumentsChanged()
    }

    fun activate(path: String?) {
        if (path == null || documents.any { it.file.absolutePath == path }) {
            activePath = path
        }
    }

    /**
     * Restores the remembered active tab before its document is open.
     *
     * The normal [activate] refuses a path no open document holds; at restore time the
     * queue has not drained yet, so the remembered active file would be dropped and the
     * editor would come up on whichever tab reopened first. This accepts the path on
     * faith - it is only ever fed a path that passed the `isFile` check.
     */
    fun activateRestored(path: String) {
        activePath = path
    }

    fun documentFor(file: File): OpenDocument? =
        documents.firstOrNull { it.file.absolutePath == file.absolutePath }

    fun clearSearch() {
        searchQuery = ""
        searchResults = emptyList()
        isSearching = false
    }

    var searchQuery by mutableStateOf("")
        private set

    var searchResults by mutableStateOf<List<WorkspaceSearchHit>>(emptyList())
        private set

    var isSearching by mutableStateOf(false)
        private set

    /** Marks a new query as running; the results arrive through [assignSearch]. */
    fun beginSearch(query: String) {
        searchQuery = query
        isSearching = true
    }

    /** Stores the hits of a finished search, unless a newer query replaced it. */
    fun assignSearch(query: String, hits: List<WorkspaceSearchHit>) {
        if (searchQuery == query) {
            searchResults = hits
            isSearching = false
        }
    }
}

/**
 * A file opened in an editor, with its buffer and save state.
 *
 * [displayName] is set when the document was opened under a name that differs from
 * its path tail (a provider-reported name): the tab then reads like the document the
 * user tapped.
 */
class OpenDocument(file: File, displayName: String? = null) {
    /** Current path of the document; changes when the filesystem conversion renames it. */
    var file by mutableStateOf(file)
        private set

    /** Points this document at the renamed file (a case-only rename by the conversion). */
    fun repathTo(newFile: File) {
        if (newFile.absolutePath != file.absolutePath) file = newFile
    }

    var content by mutableStateOf("")
        private set

    private var savedContent by mutableStateOf("")

    /** False while the first read from disk is still in flight. */
    var isLoaded by mutableStateOf(false)
        private set

    /**
     * Name shown in the tab. Snapshot state, so a name that arrives after the document
     * was registered (the workspace also restores its own tabs, and only one of the two
     * knows the original document name) renames the open tab instead of being dropped.
     */
    var displayName by mutableStateOf(displayName)
        private set

    val isDirty: Boolean get() = content != savedContent

    val name: String get() = displayName ?: file.name

    fun updateDisplayName(name: String?) {
        val clean = name?.takeIf { it.isNotBlank() }
        if (clean != null && clean != displayName) displayName = clean
    }

    fun updateContent(text: String) {
        content = text
    }

    fun markSaved(contentWritten: String = content) {
        savedContent = contentWritten
    }

    suspend fun loadFromDisk() {
        content = withContext(Dispatchers.IO) { readTextWithRetry(file) }
        markSaved()
        isLoaded = true
    }

    /**
     * Reads [file], retrying the read a few times before giving up.
     *
     * Shared-storage reads (FUSE) occasionally fail with `EACCES (Permission denied)`
     * right after the file was created or rewritten by another process, even though
     * the all-files grant is valid - the reported case was the freshly written
     * `error.pwn` demo template, while the sibling templates opened normally, and a
     * manual retry always succeeded. A short spaced retry absorbs that transient
     * state instead of dropping the tab.
     */
    private fun readTextWithRetry(file: File, attempts: Int = 3): String {
        var lastError: Exception? = null
        repeat(attempts) { attempt ->
            try {
                return file.readText()
            } catch (e: Exception) {
                lastError = e
                if (attempt < attempts - 1) {
                    try {
                        Thread.sleep(250L * (attempt + 1))
                    } catch (interrupted: InterruptedException) {
                        Thread.currentThread().interrupt()
                        throw e
                    }
                }
            }
        }
        val failure: Throwable = lastError ?: PawnMcFault("Read failed without an exception")
        runCatching { com.rvdjv.pawnmc.apps_data.data_logging.HandledFaults.record(failure) }
        throw failure
    }
}

/** One match of the workspace-wide search. */
data class WorkspaceSearchHit(
    val file: File,
    val line: Int,
    val preview: String
)

/**
 * Holds the workspaces opened in the PawnMC editor and the search across them.
 */
@android.annotation.SuppressLint("StaticFieldLeak") // context is applicationContext
class WorkspaceSession(
    /** Roots used for the restore probes and for recognising the app's own folders. */
    context: Context? = null,
    /**
     * Config override for tests. Production always uses the process-wide instance; the
     * singleton would otherwise bind the first test's temporary storage roots forever and
     * make the restore tests order-dependent.
     */
    configOverride: ContentConfig? = null
) : ViewModel() {

    private val storageContext: Context? = context

    /**
     * The live config, or null when this session must not touch preferences.
     *
     * The explicit override wins, then an already-built instance. As a last resort the
     * instance is created from [context], because a session that is the first thing to run
     * still has to remember folders. Creation is failure-tolerant: it reads and rewrites the
     * settings mirror, which needs a working Android storage stack, and a session that only
     * opens, scans and closes tabs must keep working without one (a JVM test, or a device
     * whose storage is momentarily unavailable).
     */
    private val config: ContentConfig? = configOverride
        ?: ContentConfig.getInstanceOrNull()
        ?: context?.let { ctx -> runCatching { ContentConfig.getInstance(ctx) }.getOrNull() }

    private val workspaces = mutableStateListOf<Workspace>()
    private val scanning = mutableStateListOf<Workspace>()
    private val fileObservers = mutableMapOf<Workspace, MutableMap<String, FileObserver>>()
    private val refreshJobs = mutableMapOf<Workspace, Job>()
    private val documentLoads = mutableMapOf<String, Job>()

    /** Workspace shown in the panel and used by search/replace. */
    var activeWorkspace by mutableStateOf<Workspace?>(null)
        private set

    val openWorkspaces: List<Workspace> get() = workspaces

    val isWorkspaceOpen: Boolean get() = workspaces.isNotEmpty()

    val isAtWorkspaceLimit: Boolean get() = workspaces.size >= MAX_OPEN_WORKSPACES

    /** Files opened in the active workspace, kept for convenience. */
    val documents: List<OpenDocument> get() = activeWorkspace?.documents.orEmpty()

    val activeDocument: OpenDocument? get() = activeWorkspace?.activeDocument

    val hasDirtyDocuments: Boolean get() = workspaces.any { it.hasDirtyDocuments }

    /** Every dirty document across all open workspaces (for save-all prompts). */
    val allDirtyDocuments: List<OpenDocument>
        get() = workspaces.flatMap { it.documents.filter { it.isDirty } }

    /** Dirty documents belonging to a single workspace. */
    fun dirtyDocumentsOf(workspace: Workspace): List<OpenDocument> =
        workspace.documents.filter { it.isDirty }

    val activePath: String? get() = activeWorkspace?.activePath

    val searchQuery: String get() = activeWorkspace?.searchQuery.orEmpty()

    val searchResults: List<WorkspaceSearchHit> get() = activeWorkspace?.searchResults.orEmpty()

    val isSearching: Boolean get() = activeWorkspace?.isSearching == true

    var statusMessage by mutableStateOf<String?>(null)
        private set

    /** Tab-restore queue, drained one document at a time.
     *
     * Declared before the init block below: the block runs in declaration
     * order, and `restoreRememberedTabs` reads this queue on the very first
     * launch that has remembered tabs. Declaring it after `init` left the
     * property uninitialised at that point and crashed with a
     * NullPointerException on reopen.
     */
    private val pendingTabLoads = ArrayDeque<Pair<Workspace, File>>()

    init {
        // Neither restore touches the disk here. The workspace folders are restored by
        // [prepareRestore] once the host knows shared storage is readable, and the tabs
        // are queued by [restoreRememberedTabs] right after that restore. Doing both in
        // the constructor read (and rewrote) the books in whatever folder
        // `AppStorage.dataRoot()` happens to answer with before the storage permission
        // is back - the default one on a fresh install.
        //
        // Defensive: `config` is nullable (built without a context). Both restore
        // methods guard with `config ?: return` before touching it - never call
        // methods on `config` or on any interface-typed field directly in this init
        // block without a null check, as an NPE during construction crashes the first
        // frame of composition.
        restoreRememberedWorkspaces()
    }

    /**
     * Re-opens the documents each remembered workspace had open, one at a time.
     *
     * The queue is drained sequentially: opening every tab at once fires several
     * concurrent disk reads and file watchers, which on slow storage raced with
     * each other and occasionally left a tab blank. A serial queue keeps the same
     * result without the burst.
     */
    private fun restoreRememberedTabs() {
        val store = config ?: return
        // After a reinstall the folder list itself only lives in the JSON mirror, and
        // [restoreFromStores] refills `n_workspace_folders` from it; read the store here
        // too so the tabs are not skipped when the prefs copy arrived later or through a
        // different path. Read only - the JSON is never created from here.
        val folders = store.n_workspace_folders
        // After a reinstall, only the JSON survives: the tab lists are still in the JSON
        // mirror, so a folder that came back from `workspace.json` reopens its remembered
        // tabs instead of an empty editor.
        val tabsSource = store.n_workspace_open_tabs.ifEmpty {
            readJsonStringGroups(store.applicationContextHolder(), ContentConfig.KEY_WORKSPACE_TABS)
        }
        val activeSource = store.n_workspace_active_tabs.ifEmpty {
            readJsonStringGroups(store.applicationContextHolder(), ContentConfig.KEY_WORKSPACE_ACTIVE)
        }
        restoreRememberedTabs(folders, store.applicationContextHolder(), tabsSource, activeSource)
    }

    /**
     * Queues the remembered tabs of every open workspace.
     *
     * @param rememberedFolders folders the prefs copy knows about (empty after a reinstall,
     *   in which case the JSON store is consulted).
     * @param tabsSource `folder|tab|tab` groups; empty falls back to the JSON mirror.
     * @param activeSource `folder|tab` groups; empty falls back to the JSON mirror.
     */
    private fun restoreRememberedTabs(
        rememberedFolders: List<String>,
        context: Context,
        tabsSource: List<List<String>> = emptyList(),
        activeSource: List<List<String>> = emptyList()
    ) {
        val folders = rememberedFolders.ifEmpty {
            PathStore.readPaths(context, "workspace")
                .filter { path -> isRestorableWorkspace(context, path) }
        }
        val tabsByFolder = tabsSource.ifEmpty {
            readJsonStringGroups(context, ContentConfig.KEY_WORKSPACE_TABS)
        }.associateBy { group -> group.first() }
        val activeByFolder = activeSource.ifEmpty {
            readJsonStringGroups(context, ContentConfig.KEY_WORKSPACE_ACTIVE)
        }.filter { it.size == 2 }.associate { group -> group[0] to group[1] }
        if (folders.isEmpty()) return

        workspaces.forEach { workspace ->
            val folderKey = workspace.root.absolutePath
            val active = activeByFolder[folderKey]?.takeIf { File(it).isFile }
            val tabs = tabsByFolder[folderKey]
                ?.drop(1)
                ?.filter { File(it).isFile }
                .orEmpty()
            // The remembered active file is queued first, so re-opening the other tabs
            // later cannot steal the focus from it.
            val ordered = if (active != null) {
                listOf(active) + tabs.filterNot { it == active }
            } else {
                tabs
            }
            ordered.take(MAX_RESTORED_TABS).forEach { path ->
                pendingTabLoads.add(workspace to File(path))
            }
            active?.let { path ->
                // Recorded before the queue drains: the tab is not open yet, so the
                // guarded `activate` would ignore it and the editor would come up on the
                // first reopened tab instead of the one the user last looked at.
                rememberedActiveTabs[folderKey] = path
                workspace.activateRestored(path)
            }
        }
        scheduleTabDrain()
    }

    /** Remembered active tab per workspace root, re-applied while the queue drains. */
    private val rememberedActiveTabs = mutableMapOf<String, String>()

    /**
     * Schedules the next queue step on the main looper.
     *
     * A JVM unit test has no looper: `Looper.getMainLooper()` throws there, and letting
     * that escape turned the tab restore itself into the test's failure. Nothing is
     * drained in that case - the queue stays intact, which is exactly what the restore
     * tests observe.
     */
    private fun scheduleTabDrain() {
        if (pendingTabLoads.isEmpty()) return
        runCatching {
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(
                { drainDocumentLoadQueue() },
                TAB_RESTORE_DELAY_MS
            )
        }
    }

    private fun drainDocumentLoadQueue() {
        if (pendingTabLoads.isEmpty()) return
        val (workspace, file) = pendingTabLoads.removeFirstOrNull() ?: return
        // Only reopen what still exists; a file deleted while the app was closed
        // must not block the rest of the queue.
        if (file.isFile) {
            openFile(file, workspace)
            // Re-opening a later tab activates it; the remembered active tab is put back
            // in front every step, so the editor ends on the file the user last looked at.
            rememberedActiveTabs[workspace.root.absolutePath]?.let { workspace.activate(it) }
        }
        if (pendingTabLoads.isNotEmpty()) {
            scheduleTabDrain()
        } else {
            rememberedActiveTabs.remove(workspace.root.absolutePath)
            persistOpenTabs()
        }
    }

    /**
     * Persists the open tabs and the active document of every workspace.
     *
     * The files the user opened through "Open a file" also live here: when a file was
     * opened in a workspace whose folder is not remembered (its folder was never chosen
     * by the user, or sits under the app cache), its path is kept in a dedicated list so
     * a restart reopens it instead of falling back to the starter templates.
     */
    fun persistOpenTabs() {
        val store = config ?: return
        store.n_workspace_open_tabs = workspaces.map { workspace ->
            listOf(workspace.root.absolutePath) +
                workspace.documents.map { it.file.absolutePath }
        }
        store.n_workspace_active_tabs = workspaces.mapNotNull { workspace ->
            workspace.activePath?.let { path ->
                listOf(workspace.root.absolutePath, path)
            }
        }
        // Every open tab path, even for a workspace whose folder is not remembered: the
        // next launch re-opens these files so an "Open a file" document survives a
        // restart (it used to vanish and the starter templates took its place).
        store.n_editor_open_files = workspaces.flatMap { ws ->
            ws.documents.map { it.file.absolutePath }
        }.distinct()
        store.n_editor_active_file = activeWorkspace?.activePath
        // Also mirror the folder list into the reusable JSON store so a reinstall
        // can pick the same workspaces back up.
        val contextForStore = store.applicationContextHolder()
        PathStore.writePaths(contextForStore, "workspace", store.n_workspace_folders)
        // The tab lists were never mirrored before, so a workspace that came back after a
        // reinstall reopened empty. Write them now; the restore reads them back when the
        // prefs copies are gone.
        store.mirrorToFile()
    }

    /**
     * Re-opens the workspace folders stored by a previous run.
     *
     * `workspace/workspace.json` is the store that survives an uninstall and has lived at
     * `Documents/PawnMC/workspace/workspace.json` since it was introduced, so it is read
     * first and the prefs copy only fills in afterwards.
     *
     * The restore is deliberately *deferred* to [prepareRestore] instead of running here:
     * this constructor runs during `MainActivity.onCreate`, before `onResume` has reviewed
     * the "All files access" grant. `AppStorage.dataRoot()` answers with the
     * `Android/data/<pkg>/files/PawnMC` backup while that grant is missing, so the JSON
     * was read from - and, worse, rewritten to - the backup location. Every reinstall
     * therefore opened `Documents/PawnMC/workspace` (the folder holding `workspace.json`,
     * an app bookkeeping folder) as the remembered project, or nothing at all.
     */
    private fun restoreRememberedWorkspaces() {
        pendingRestore = true
    }

    @Volatile
    private var pendingRestore: Boolean = false

    /**
     * True when the remembered workspaces have not been published yet, because the
     * restore ran before shared storage was readable; the host retries on the next resume.
     */
    val isRestorePending: Boolean get() = pendingRestore

    /**
     * Runs the remembered-folder restore - but only while the store is reachable.
     *
     * The host calls this on `ON_RESUME`, after the storage gate. When no folder that can
     * hold the store exists the restore stays pending ([isRestorePending]); nothing is
     * opened and, crucially, nothing is written back to a backup location. That is what
     * keeps a pre-permission start from mis-targeting the workspace and from erasing the
     * remembered folders.
     *
     * Safe to call repeatedly: the restore runs once and later calls are no-ops.
     * Returns true when this call performed the restore.
     */
    fun prepareRestore(): Boolean {
        if (!pendingRestore) return false
        // A session without preferences simply has nothing to restore; it is not an error.
        val storeContext = config?.applicationContextHolder() ?: storageContext ?: run {
            pendingRestore = false
            return false
        }
        // Without any folder that could hold the store the restore stays pending and is
        // retried on the next resume, instead of restoring (or pruning) anything from a
        // default path.
        if (!PathStore.isAvailable(storeContext)) return false
        pendingRestore = false
        restoreFromStores(config?.n_workspace_folders.orEmpty(), storeContext)
        // A reinstall leaves the prefs empty while the JSON still knows the folders. Once they
        // are open again they belong in the prefs copy too, so the next launch sees them
        // without reading the JSON again.
        config?.let { store ->
            val opened = workspaces.map { it.root.absolutePath }
            if (opened.isNotEmpty() && opened != store.n_workspace_folders) {
                store.n_workspace_folders = opened
            }
        }
        restoreRememberedTabs()
        restoreOpenEditorFiles()
        notifyObservationChanged()
        return true
    }

    /**
     * Re-opens files the user had open in the editor, even when their folder is not a
     * remembered workspace.
     *
     * A file opened through "Open a file" gets an ad-hoc workspace whose folder may not
     * be remembered (it was never picked by the user, or sits under the app cache).
     * Without this pass a restart opened no such workspace, so the remembered tabs had
     * no owner and the editor fell back to `normal.pwn` / `error.pwn` / `warning.pwn` -
     * the reported "file hilang saat restart". Each remembered file is queued in its own
     * folder workspace, and only files that still exist are reopened.
     */
    private fun restoreOpenEditorFiles() {
        val store = config ?: return
        val context = store.applicationContextHolder() ?: storageContext ?: return
        val paths = store.n_editor_open_files
        if (paths.isEmpty()) return
        val alive = paths.filter { path -> runCatching { File(path).isFile }.getOrDefault(false) }
        // Drop entries whose files are gone so the list does not grow forever.
        if (alive != paths) store.n_editor_open_files = alive
        val active = store.n_editor_active_file?.takeIf { it in alive }
        alive.forEach { path ->
            val file = File(path)
            // openExternalFile queues the tab in an existing workspace (or creates one for
            // the file's folder, which is not persisted but still owns the tab this run).
            openExternalFile(file)
        }
        active?.let { path ->
            // Activate after the files were registered, so the remembered file is the tab
            // in front when the editor opens.
            val owner = workspaces.firstOrNull { ws -> ws.documents.any { it.file.absolutePath == path } }
            if (owner != null) {
                activeWorkspace = owner
                owner.activate(path)
            }
        }
    }

    private fun restoreFromStores(rememberedFolders: List<String>, storeContext: Context) {
        val raw = PathStore.readPaths(storeContext, "workspace")
        // Entries that can never work again are pruned from the store whatever the restore
        // opens: they must be detected against the *raw* file content, because the filtered
        // list below has already dropped them - pruning from that list silently kept a
        // dead or bookkeeping entry in `workspace.json` forever.
        val dead = raw.filter { path ->
            !isRestorableWorkspace(storeContext, path) || isStorageFolder(path)
        }
        val fromJson = raw.filter { path -> isRestorableWorkspace(storeContext, path) }
            .filterNot(::isStorageFolder)
        val stored = when {
            // No prefs copy left (a reinstall wipes SharedPreferences but not Documents):
            // the JSON is the authority and is written back into the prefs below.
            rememberedFolders.isEmpty() -> fromJson
            // A folder manually removed from the panel is gone from the prefs; JSON entries
            // that still exist are only revived when the panel has nothing at all to open.
            else -> rememberedFolders.filter { path ->
                isRestorableWorkspace(storeContext, path)
            }.filterNot(::isStorageFolder).ifEmpty { fromJson }
        }
        if (stored.isEmpty()) {
            // Nothing left to open. The dead entries still leave the file, so drop them;
            // live entries are never touched here (an empty result is not a wipe).
            if (dead.isNotEmpty()) {
                PathStore.removePaths(storeContext, "workspace", dead)
            }
            return
        }

        val requested = stored.distinct()
        // A folder that is already open (a restore called twice) is not opened again -
        // `newWorkspaceFor` would otherwise add a second workspace with the same root.
        val alreadyOpen = requested.filter { path ->
            workspaces.any { it.root.absolutePath == path }
        }.toSet()
        val surviving = requested.filterNot { it in alreadyOpen }
            .filter { path -> isRestorableWorkspace(storeContext, path) }
            .filterNot(::isStorageFolder)
        if (surviving.isEmpty()) {
            // Every remembered folder is gone (deleted, or an ad-hoc folder under the app
            // cache that a reinstall wiped), or is already open. Opening a stand-in is
            // *not* an option: the panel stays empty and the user picks a folder, instead
            // of the bookkeeping folder being opened as if it were their project.
            if (dead.isNotEmpty()) {
                PathStore.removePaths(storeContext, "workspace", dead)
            }
            return
        }
        try {
            val restored = surviving.take(MAX_OPEN_WORKSPACES)
                .mapNotNull { path -> newWorkspaceFor(File(path), persist = false) }
            if (restored.isNotEmpty() && activeWorkspace == null) {
                activeWorkspace = restored.first()
            }
            // What is written back: every folder that was opened, plus the ones beyond the
            // open limit that were never attempted (still valid, just no slot yet), plus
            // the ones that were already open before this restore. A folder that was
            // attempted and failed to open stays remembered - the next launch can try
            // again - while entries that can never work (gone, or under the app cache) are
            // removed individually. The file is never rewritten from a partial list, so a
            // restore that only opened part of the store cannot wipe it.
            val opened = restored.map { it.root.absolutePath }.toSet()
            val notAttempted = surviving.drop(MAX_OPEN_WORKSPACES)
            val failedToOpen = surviving.take(MAX_OPEN_WORKSPACES).filterNot { it in opened }
            val keep = (opened.toList() + failedToOpen + notAttempted + alreadyOpen.toList()).distinct()
            val deadPaths = (dead + requested.filterNot { it in keep }).distinct()
            if (deadPaths.isNotEmpty()) {
                PathStore.removePaths(storeContext, "workspace", deadPaths)
            }
        } catch (e: Exception) {
            // A restore must never crash the first frame; the store is left untouched.
            statusMessage = "Could not restore workspaces: ${e.localizedMessage}"
        }
        // No notify here: [prepareRestore] publishes the whole restore (folders and the
        // queued tabs) with a single notification.
    }

    /**
     * A stored folder is used only when it is still a directory and is not one of the
     * app's throw-away folders (cache, staging). A probe that throws (a volume that is
     * still mounting) is not treated as "missing".
     */
    private fun isRestorableWorkspace(context: Context, path: String): Boolean {
        if (path.isBlank()) return false
        if (runCatching { PathStore.isAppCachePath(context, path) }.getOrDefault(false)) return false
        return runCatching { File(path).isDirectory }.getOrNull() == true
    }

    /** Opens [dir] as a workspace and brings it to the front. */
    fun openWorkspace(dir: File) {
        if (!dir.isDirectory) {
            statusMessage = "Not a folder: ${dir.name}"
            return
        }
        if (isStorageFolder(dir.absolutePath)) {
            // PawnMC's own data folder (the one holding workspace.json) is not a project.
            statusMessage = "That folder is PawnMC's own data, pick a project folder instead"
            return
        }
        val existing = workspaces.firstOrNull { it.root.absolutePath == dir.absolutePath }
        if (existing != null) {
            activateWorkspace(existing)
            return
        }
        if (isAtWorkspaceLimit) {
            statusMessage = "You can open up to $MAX_OPEN_WORKSPACES workspaces, close one first"
            return
        }
        val workspace = newWorkspaceFor(dir) ?: return
        activateWorkspace(workspace)
        persistOpenTabs()
        statusMessage = "Workspace opened: ${dir.name}"
    }

    /**
     * Called whenever the set of open workspaces, the workspace in front, or the open
     * editors of any workspace may have changed.
     *
     * The host uses it to invalidate its derived "is the active file standalone?" state;
     * the workspace lists themselves are plain scans that Compose does not observe.
     */
    var onWorkspaceObservationInvalidated: () -> Unit = {}

    private fun notifyObservationChanged() {
        publishOpenedEditors()
        onWorkspaceObservationInvalidated()
    }

    /**
     * Re-points opened documents whose path no longer exists after the ignore-case
     * filesystem conversion renamed them (to a lowercase name). Returns how many tabs
     * were redirected.
     */
    fun repathRenamedDocuments(): Int {
        var changed = 0
        for (workspace in workspaces) {
            workspace.documents.toList().forEach { document ->
                if (document.file.isFile) return@forEach
                val renamed = com.rvdjv.pawnmc.apps_data.data_compiler.CaseConversion
                    .findFileIgnoreCase(workspace.root, document.file.name) ?: return@forEach
                if (renamed.isFile && renamed.absolutePath != document.file.absolutePath) {
                    workspace.repathDocument(document, renamed)
                    changed++
                }
            }
        }
        if (changed > 0) {
            persistOpenTabs()
            notifyObservationChanged()
        }
        return changed
    }

    /** Publishes the currently open workspace tabs to the process-wide registry. */
    private fun publishOpenedEditors() {
        val files = workspaces.flatMap { ws -> ws.documents.map { it.file } }
        com.rvdjv.pawnmc.apps_data.data_compiler.OpenedEditors.publish(files)
    }

    /** Also called for the standalone file: adds it to the open-editor snapshot. */
    fun publishOpenedEditors(standalone: File?) {
        val files = workspaces.flatMap { ws -> ws.documents.map { it.file } } +
            listOfNotNull(standalone)
        com.rvdjv.pawnmc.apps_data.data_compiler.OpenedEditors.publish(files)
    }

    /** Brings [workspace] to the front; the editor follows its active file. */
    fun activateWorkspace(workspace: Workspace) {
        if (workspaces.any { it.root.absolutePath == workspace.root.absolutePath }) {
            activeWorkspace = workspace
            notifyObservationChanged()
        }
    }

    /** Closes one workspace and its opened editors, switching to another one. */
    fun closeWorkspace(workspace: Workspace, saveDirty: Boolean = false) {
        if (saveDirty) {
            viewModelScope.launch { saveAll(workspace) }
        }
        // SnapshotStateList.remove returns a Boolean, so the removed workspace has to
        // be captured before it leaves the list.
        val closing = workspaces.firstOrNull { it.root.absolutePath == workspace.root.absolutePath }
        stopWatchingWorkspace(workspace)
        workspaces.remove(workspace)
        scanning.remove(workspace)
        persistWorkspaceFolders()
        val closingPath = closing?.root?.absolutePath
        if (activeWorkspace != null && activeWorkspace?.root?.absolutePath == closingPath) {
            activeWorkspace = workspaces.lastOrNull()
        }
        notifyObservationChanged()
    }

    /** Closes the workspace folder in front; false when none was open. */
    fun closeActiveWorkspace(saveDirty: Boolean = false): Boolean {
        val closing = activeWorkspace ?: return false
        closeWorkspace(closing, saveDirty = saveDirty)
        return true
    }

    /** Leaves every workspace; the caller decides what to show instead. */
    fun closeAllWorkspaces(saveDirty: Boolean = false) {
        if (saveDirty) {
            viewModelScope.launch { saveAll() }
        }
        workspaces.toList().forEach(::stopWatchingWorkspace)
        workspaces.clear()
        scanning.clear()
        activeWorkspace = null
        // The store is cleared too, otherwise the next launch would silently bring
        // every folder back and make this menu item look like it did nothing.
        config?.clearWorkspaceFolders()
        notifyObservationChanged()
    }

    /** Registers a file opened from outside the workspace panel as a tab. */
    fun registerExternalFile(file: File): Boolean = openExternalFile(file)

    /**
     * Creates and scans a workspace for [dir], or returns null when the limit is hit.
     *
     * [rememberDayFolder] is false for the folder an externally opened file happens to
     * live in: that folder is convenient for the current session but was never chosen by
     * the user, so it must not end up in the remembered workspace list.
     */
    private fun newWorkspaceFor(
        dir: File,
        persist: Boolean = true,
        rememberDayFolder: Boolean = true
    ): Workspace? {
        if (isAtWorkspaceLimit) return null
        // The hook is wired before the folder joins the list: the very next recomposition
        // must already see a workspace that reports its document changes.
        val created = Workspace(dir, onDocumentsChanged = ::notifyObservationChanged)
        workspaces.add(created)
        scan(created)
        if (persist && rememberDayFolder) persistWorkspaceFolders()
        notifyObservationChanged()
        return created
    }

    /** Writes the open workspace folders to the config so they survive the process. */
    private fun persistWorkspaceFolders() {
        val context = config?.applicationContextHolder()
        config?.n_workspace_folders = workspaces
            .map { it.root.absolutePath }
            .filterNot(::isStorageFolder)
            // A folder that only exists for this session (the one an outside document was
            // staged into, under the app cache) must not be remembered: it is gone after
            // the next reinstall and would just cost a workspace slot on an empty panel.
            .filterNot { path ->
                context != null &&
                    runCatching { PathStore.isAppCachePath(context, path) }.getOrDefault(false)
            }
            .distinct()
    }

    /**
     * True for the app's own bookkeeping folders, which must never be opened as a
     * workspace.
     *
     * `Documents/PawnMC/workspace` is where `workspace.json` lives and where the bundled
     * `normal.pwn` starter is written. Remembering it - which the old restore did whenever
     * the stored path list was empty - made the panel open that folder and list
     * `workspace.json` and `normal.pwn` instead of the user's real project folders.
     *
     * The comparison is by canonical path, with a plain-name default for the case where a
     * path cannot be canonicalised yet (a just-mounted volume).
     */
    private fun isStorageFolder(path: String): Boolean {
        if (path.isBlank()) return false
        return runCatching {
            val context = config?.applicationContextHolder() ?: storageContext ?: return@runCatching false
            val target = File(path)
            // Every root the app keeps bookkeeping in, not only the one `dataRoot()`
            // answers with right now: without the shared-storage grant that call returns
            // the private backup, and `Documents/PawnMC/workspace` - the folder holding
            // `workspace.json` - then slipped through the guard and was opened as if it
            // were the user's project.
            val roots = buildList {
                runCatching { com.rvdjv.pawnmc.apps_data.data_config.AppStorage.documentsRoot(context) }
                    .getOrNull()?.let { add(it) }
                runCatching { context.getExternalFilesDir(null) }.getOrNull()
                    ?.let { add(File(it, com.rvdjv.pawnmc.apps_data.data_config.AppStorage.PUBLIC_DIR_NAME)) }
                add(com.rvdjv.pawnmc.apps_data.data_config.AppStorage.privateRoot(context))
                add(com.rvdjv.pawnmc.apps_data.data_config.AppStorage.dataRoot(context))
            }.distinct()
            val targetCanonical = runCatching { target.canonicalPath }.getOrNull()
            roots.any { root ->
                listOf("workspace", "filemanager", "logs").any { name ->
                    val bookkeeping = runCatching { File(root, name).canonicalPath }.getOrNull()
                    bookkeeping != null &&
                        (targetCanonical == bookkeeping ||
                            target.absolutePath.trimEnd('/') == bookkeeping.trimEnd('/'))
                }
            }
        }.getOrDefault(false)
    }

    /** Closes the workspace folder in front; false when none was open. */
    fun closeActiveWorkspace(): Boolean {
        val closing = activeWorkspace ?: return false
        closeWorkspace(closing)
        return true
    }

    /**
     * Replaces every open tab with [files] in one workspace, used when the editor falls
     * back to the starter templates.
     *
     * The user's files stay on storage; only the open tabs are closed so the starter
     * flow starts clean and no leftover document (a previously opened file, or a stale
     * ad-hoc workspace) stays editable behind the tabs - the reported "file yang sudah
     * ditutup masih bisa diedit" and "starter templates memaksa menutup sisa file".
     */
    fun openStarterTemplates(files: List<File>): Boolean {
        val alive = files.filter { it.isFile }
        if (alive.isEmpty()) return false
        val dir = alive.first().parentFile ?: return false
        // Drop every document of every workspace and the remembered tab lists; the
        // folders stay remembered (they are the user's projects).
        workspaces.forEach { ws ->
            ws.documents.map { it.file.absolutePath }.toList().forEach { path -> ws.removeDocument(path) }
        }
        val workspace = workspaces.firstOrNull { it.root.absolutePath == dir.absolutePath }
            ?: newWorkspaceFor(dir, persist = false, rememberDayFolder = false)
            ?: return false
        activeWorkspace = workspace
        alive.forEach { file -> openFile(file, workspace) }
        workspace.activate(alive.first().absolutePath)
        persistOpenTabs()
        notifyObservationChanged()
        return true
    }

    /** Leaves every workspace; the caller decides what to show instead. */
    fun closeAllWorkspaces() {
        workspaces.toList().forEach(::stopWatchingWorkspace)
        workspaces.clear()
        scanning.clear()
        activeWorkspace = null
        // The store is cleared too, otherwise the next launch would silently bring
        // every folder back and make this menu item look like it did nothing.
        config?.clearWorkspaceFolders()
        notifyObservationChanged()
    }

    /** Re-scans a workspace folder; called after files are replaced on disk. */
    fun refreshTree(workspace: Workspace? = activeWorkspace) {
        val target = workspace ?: return
        if (target in scanning) {
            scheduleWorkspaceRefresh(target)
        } else {
            scan(target)
        }
    }

    /**
     * Runs the remembered-folder restore against explicit inputs.
     *
     * Production goes through [prepareRestore], which reads the same inputs from
     * `ContentConfig` and the JSON store. This entry point exists so the restore rules -
     * reinstall recovery, never opening the bookkeeping folder, never erasing a store
     * because one launch only opened part of it - are checked by unit tests against real
     * temporary folders instead of only by hand.
     *
     * @param rememberedFolders the prefs copy of the open folders (empty after a reinstall).
     * @param storeContext context used to probe paths and the app cache.
     */
    internal fun restoreWorkspacesForTest(rememberedFolders: List<String>, storeContext: Context) {
        restoreFromStores(rememberedFolders, storeContext)
    }

    /** Same as [restoreWorkspacesForTest], for the tab/active-document restore. */
    internal fun restoreTabsForTest(
        rememberedFolders: List<String>,
        storeContext: Context,
        tabsSource: List<List<String>> = emptyList(),
        activeSource: List<List<String>> = emptyList()
    ) {
        restoreRememberedTabs(rememberedFolders, storeContext, tabsSource, activeSource)
    }

    /** Open tabs of [workspace], in queue order; used by the restore tests. */
    internal fun queuedTabCountForTest(): Int = pendingTabLoads.size

    private fun scan(workspace: Workspace) {
        if (workspace in scanning) return
        scanning.add(workspace)
        viewModelScope.launch {
            try {
                val budget = WorkspaceScanBudget()
                val scanned = withContext(Dispatchers.IO) {
                    scanDirectory(workspace.root, 0, budget)
                }
                if (workspace in workspaces) {
                    workspace.assignTree(scanned, budget.truncated)
                    updateFileObservers(workspace, scanned)
                }
            } finally {
                scanning.remove(workspace)
            }
        }
    }

    private fun updateFileObservers(workspace: Workspace, tree: List<WorkspaceNode>) {
        val directories = mutableListOf(workspace.root)
        fun collect(nodes: List<WorkspaceNode>) {
            if (directories.size >= MAX_WATCHED_DIRECTORIES) return
            nodes.forEach { node ->
                if (node.isDirectory && directories.size < MAX_WATCHED_DIRECTORIES) {
                    directories += node.file
                    collect(node.children)
                }
            }
        }
        collect(tree)

        val observers = fileObservers.getOrPut(workspace) { mutableMapOf() }
        val wantedPaths = directories.mapTo(mutableSetOf()) { it.absolutePath }
        observers.keys.filterNot { it in wantedPaths }.toList().forEach { path ->
            observers.remove(path)?.let { runCatching { it.stopWatching() } }
        }

        val watchedEvents = FileObserver.CREATE or FileObserver.MOVED_TO or
            FileObserver.MOVED_FROM or FileObserver.DELETE or
            FileObserver.DELETE_SELF or FileObserver.MOVE_SELF
        directories.forEach { directory ->
            val path = directory.absolutePath
            if (path in observers) return@forEach

            // Watch registration can be refused (an inotify watch limit, a provider
            // that does not support watching, a unit test without the Android
            // runtime). A missing watcher must never cost the tree itself, so the
            // failure is swallowed and the folder simply stops auto-refreshing.
            // Watch registration can be refused (an inotify watch limit, a provider that
            // does not support watching, a JVM test without the Android runtime). Everything
            // here is best effort: a missing watcher must never cost the tree itself.
            val observer = runCatching {
                createObserver(directory, path, watchedEvents, workspace)
            }.getOrNull() ?: return@forEach

            // `startWatching()` is where Android's FileObserver reaches for its handler, and
            // an uncaught throw there used to abort the whole scan. Swallow it like the rest.
            runCatching { observer.startWatching() }.onSuccess {
                observers[path] = observer
            }
        }
    }

    /** Builds the watcher for one workspace folder; API 29+ takes a File. */
    @Suppress("DEPRECATION")
    private fun createObserver(
        directory: File,
        path: String,
        watchedEvents: Int,
        workspace: Workspace,
    ): FileObserver {
        val onEvent = { event: Int ->
            if (event and watchedEvents != 0) {
                viewModelScope.launch { scheduleWorkspaceRefresh(workspace) }
            }
        }

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            object : FileObserver(directory, watchedEvents) {
                override fun onEvent(event: Int, path: String?) = onEvent(event)
            }
        } else {
            object : FileObserver(path, watchedEvents) {
                override fun onEvent(event: Int, path: String?) = onEvent(event)
            }
        }
    }

    private fun scheduleWorkspaceRefresh(workspace: Workspace) {
        if (workspace !in workspaces) return
        refreshJobs[workspace]?.cancel()
        refreshJobs[workspace] = viewModelScope.launch {
            delay(FILE_CHANGE_DEBOUNCE_MS)
            while (workspace in scanning) delay(50L)
            if (workspace in workspaces) scan(workspace)
            refreshJobs.remove(workspace)
        }
    }

    private fun stopWatchingWorkspace(workspace: Workspace) {
        refreshJobs.remove(workspace)?.cancel()
        fileObservers.remove(workspace)?.values?.forEach { runCatching { it.stopWatching() } }
    }

    /**
     * Reads one of the `folder|entry|entry` string groups straight from the JSON mirror.
     *
     * Only a restoration helper: the mirror is the store that survives a reinstall, while
     * the prefs copies of the tab lists are wiped with the app data.
     */
    private fun readJsonStringGroups(context: Context, key: String): List<List<String>> {
        val root = runCatching {
            val file = ContentConfigFile.candidateFiles(context).firstOrNull { it.isFile }
                ?: return emptyList()
            org.json.JSONObject(file.readText())
        }.getOrNull() ?: return emptyList()
        val raw = if (root.has(key) && !root.isNull(key)) root.optString(key, "") else ""
        return raw.split(';')
            .map { group -> group.split('|').map { it.trim() }.filter { it.isNotEmpty() } }
            .filter { it.isNotEmpty() }
    }

    override fun onCleared() {
        workspaces.toList().forEach(::stopWatchingWorkspace)
        super.onCleared()
    }

    // ------------------------------------------------------------------
    // Files
    // ------------------------------------------------------------------

    /** Registers [file] as open and makes it the active editor. */
    fun openFile(file: File, workspace: Workspace? = activeWorkspace, displayName: String? = null) {
        val target = workspace ?: return
        val existing = target.documentFor(file)
        if (existing != null) {
            // The workspace restores its own tabs without knowing the document name; the
            // host does. Renaming the open tab is enough, no second tab is created.
            existing.updateDisplayName(displayName)
            target.activate(existing.file.absolutePath)
            if (!existing.isLoaded) loadDocument(existing, target)
            return
        }
        val opened = OpenDocument(file, displayName)
        target.addDocument(opened)
        target.activate(file.absolutePath)
        loadDocument(opened, target)
    }

    /**
     * Opens a file picked outside the workspace panel.
     *
     * A plain single-file buffer never showed up under "Opened Editors", so opening a
     * `.json`/`.txt` from another app left the panel looking empty. The file is therefore
     * always given a workspace - its own folder when no workspace owns it yet - and the
     * tab carries [displayName] when the document was opened under its provider name.
     *
     * Idempotent on purpose: the host announces its current file again whenever the main
     * screen comes back, so the same file must be brought to the front, never opened a
     * second time.
     *
     * A copied project from an older build is shown under the folder it was copied from,
     * when that folder is readable: the panel then lists `gamemodes/`, `pawno/include/` and the
     * `utils.pwn` next to the entry point, instead of an empty cache folder holding one
     * file. See [SourceStaging.originalRootOf].
     */
    fun openExternalFile(file: File, displayName: String? = null): Boolean {
        if (!file.isFile) return false
        // Any extension the user picked is mappable: a file with an unfamiliar extension
        // still opens (never rejected with "failed choose file format"), and the provider's
        // display name is kept for the tab.
        val originalRoot = SourceStaging.originalRootOf(file.parentFile)
        val visibleFile = originalRoot?.let { root ->
            val relative = runCatching {
                file.canonicalFile.toRelativeString(root.canonicalFile)
            }.getOrNull()
            val candidate = relative?.let { File(root, it) }
            candidate?.takeIf { it.isFile }
        }
        val target = visibleFile ?: file
        val dir = target.parentFile ?: return false
        val existing = workspaces.firstOrNull { it.documentFor(target) != null }
        if (existing != null) {
            if (activeWorkspace?.root?.absolutePath != existing.root.absolutePath) {
                activeWorkspace = existing
            }
            openFile(target, existing, displayName)
            // Keep the remembered tab list in step so the file survives an app restart.
            persistOpenTabs()
            notifyObservationChanged()
            return true
        }
        // Never turn PawnMC's own data folder into a workspace: doing that is what put
        // `workspace.json` and `normal.pwn` in the panel instead of the user's folders.
        if (isStorageFolder(dir.absolutePath)) return false
        // A folder inside an already open workspace (its tree is scanned, so a document
        // may not exist yet) keeps that workspace rather than spending another slot.
        val owner = workspaces.firstOrNull { it.root.absolutePath == dir.absolutePath }
            ?: workspaces.firstOrNull { isWithinWorkspace(it.root, target) }
        val targetWorkspace = owner ?: newWorkspaceFor(dir, rememberDayFolder = false) ?: run {
            statusMessage = "Close a workspace before opening another file"
            return false
        }
        if (activeWorkspace?.root?.absolutePath != targetWorkspace.root.absolutePath) {
            activeWorkspace = targetWorkspace
        }
        openFile(target, targetWorkspace, displayName)
        // Remember the folder and the open tab so a file opened through "Open a file"
        // (which may create an ad-hoc workspace for its own folder) is still there after
        // an app restart. Cache/staging folders and PawnMC's own data folder are filtered
        // out inside persistWorkspaceFolders, so nothing throw-away is remembered.
        persistWorkspaceFolders()
        persistOpenTabs()
        notifyObservationChanged()
        return true
    }

    /** Creates a new Pawn source file in the active workspace and opens it. */
    suspend fun createNewPawnFile(
        requestedName: String,
        parentDirectory: File? = null
    ): File? {
        val target = activeWorkspace ?: run {
            statusMessage = "Open a workspace before creating a file"
            return null
        }

        val fileName = normalizeNewPawnFileName(requestedName)
        if (fileName == null) {
            statusMessage = "Enter a filename with .pawn, .pwn, .p, or .inc extension"
            return null
        }

        val directory = parentDirectory ?: target.root
        if (!directory.isDirectory || !isWithinWorkspace(target.root, directory)) {
            statusMessage = "Choose a folder inside ${target.name}"
            return null
        }
        val file = File(directory, fileName)
        return try {
            val created = withContext(Dispatchers.IO) { file.createNewFile() }
            if (!created) {
                statusMessage = "File already exists: $fileName"
                return null
            }

            openFile(file, target)
            refreshTree(target)
            statusMessage = "Created ${file.name}"
            file
        } catch (e: Exception) {
            statusMessage = "Could not create $fileName: ${e.localizedMessage}"
            null
        }
    }

    /** Creates a folder inside [parentDirectory] (or the workspace root). */
    suspend fun createNewFolder(
        requestedName: String,
        parentDirectory: File? = null
    ): File? {
        val target = activeWorkspace ?: run {
            statusMessage = "Open a workspace before creating a folder"
            return null
        }
        val folderName = normalizeNewFolderName(requestedName)
        if (folderName == null) {
            statusMessage = "Enter a valid folder name"
            return null
        }
        val directory = parentDirectory ?: target.root
        if (!directory.isDirectory || !isWithinWorkspace(target.root, directory)) {
            statusMessage = "Choose a folder inside ${target.name}"
            return null
        }

        val folder = File(directory, folderName)
        return try {
            val created = withContext(Dispatchers.IO) { folder.mkdir() }
            if (!created) {
                statusMessage = if (folder.exists()) {
                    "Folder already exists: $folderName"
                } else {
                    "Could not create $folderName"
                }
                return null
            }
            refreshTree(target)
            statusMessage = "Created folder ${folder.name}"
            folder
        } catch (error: Exception) {
            statusMessage = "Could not create folder $folderName: ${error.localizedMessage}"
            null
        }
    }

    private fun isWithinWorkspace(root: File, child: File): Boolean {
        val rootPath = runCatching { root.canonicalPath }.getOrNull() ?: return false
        val childPath = runCatching { child.canonicalPath }.getOrNull() ?: return false
        return childPath == rootPath || childPath.startsWith(rootPath + File.separator)
    }

    /** Reads a registered document once and drops it again when the read fails. */
    private fun loadDocument(document: OpenDocument, workspace: Workspace) {
        val path = document.file.absolutePath
        if (documentLoads[path]?.isActive == true) return
        documentLoads[path] = viewModelScope.launch {
            try {
                document.loadFromDisk()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                workspace.removeDocument(path)
                statusMessage = "Failed to open ${document.name}: ${e.localizedMessage}"
            } finally {
                documentLoads.remove(path)
            }
        }
    }

    /** Closes the workspaces whose folder no longer exists on disk. */
    fun closeMissingWorkspaces(): Int {
        val missing = workspaces.filter { !it.root.isDirectory }
        val movedActive = mutableMapOf<String, Workspace>()
        missing.forEach { workspace ->
            val activePath = workspace.activePath
            val documents = workspace.documents.toList()
            stopWatchingWorkspace(workspace)
            workspaces.remove(workspace)
            scanning.remove(workspace)
            documents.forEach { document ->
                val file = document.file
                if (!file.isFile) return@forEach
                val path = file.absolutePath
                documentLoads[path]?.cancel()
                documentLoads.remove(path)
                val parent = file.parentFile ?: return@forEach
                val target = workspaces.firstOrNull { it.root.absolutePath == parent.absolutePath }
                    ?: workspaces.firstOrNull { isWithinWorkspace(it.root, parent) }
                    ?: newWorkspaceFor(parent, persist = false, rememberDayFolder = false)
                    ?: return@forEach
                // A missing workspace can disappear while its file still exists elsewhere.
                // Move the existing OpenDocument object, not a fresh one, so unsaved buffer
                // text survives the workspace root disappearing.
                target.removeDocument(path)
                target.addDocument(document)
                if (activePath == path) {
                    target.activate(path)
                    movedActive[path] = target
                }
            }
        }
        if (activeWorkspace == null || activeWorkspace !in workspaces) {
            activeWorkspace = movedActive.values.lastOrNull() ?: workspaces.lastOrNull()
        }
        if (missing.isNotEmpty()) notifyObservationChanged()
        persistWorkspaceFolders()
        return missing.size
    }

    fun closeDocument(file: File, workspace: Workspace? = activeWorkspace) {
        workspace?.removeDocument(file.absolutePath)
    }

    fun setActive(file: File, workspace: Workspace? = activeWorkspace) {
        workspace?.activate(file.absolutePath)
    }

    fun updateContent(file: File, text: String, workspace: Workspace? = activeWorkspace) {
        val document = workspace?.documentFor(file) ?: return
        document.updateContent(text)
    }

    // ------------------------------------------------------------------
    // Saving
    // ------------------------------------------------------------------

    /**
     * Writes one document back to disk.
     *
     * The write goes through a temporary sibling file that is renamed over the target,
     * so a reader that opens the document while the save is in flight (or after a crash
     * mid-write) never sees a half-written or empty file - the "save left the file
     * empty" report. When the rename is refused (shared storage FUSE), the bytes are
     * written straight to the target and read back to verify they landed.
     */
    suspend fun saveDocument(document: OpenDocument): Boolean {
        val contentToWrite = document.content
        return try {
            val written = withContext(Dispatchers.IO) {
                // A document that is a leftover copy from the old cache-staging flow
                // writes back to the folder recorded in its `.pawnmc-staged` marker, so
                // the user's original file is the one that gets the bytes. A plain file
                // is written where it already lives.
                val target = SourceStaging.originalFileFor(document.file) ?: document.file
                writeDocumentAtomically(target, contentToWrite)
                target
            }
            lastSavedPath = written.absolutePath
            document.markSaved(contentToWrite)
            true
        } catch (e: Exception) {
            statusMessage = "Save failed for ${document.name}: ${e.localizedMessage}"
            false
        }
    }

    /**
     * Absolute path the last [saveDocument] call really wrote.
     *
     * Exposed so the save feedback can name the location instead of only the file name:
     * when a document lived in a copy the user could not tell the original was untouched.
     */
    var lastSavedPath: String? = null
        private set

    /**
     * Writes [content] to [target] without ever leaving an empty/partial file behind.
     *
     * Stages the bytes in a sibling `.save.tmp`, syncs it, renames it over the target, and
     * falls back to a direct write (verified by reading back) when rename is unavailable.
     */
    private fun writeDocumentAtomically(target: File, content: String) {
        target.parentFile?.mkdirs()
        val bytes = content.toByteArray(Charsets.UTF_8)
        val staged = File(target.parentFile, ".${target.name}.save.tmp")
        val stagedOk = runCatching {
            java.io.FileOutputStream(staged).use { stream ->
                stream.write(bytes)
                stream.flush()
                runCatching { stream.fd.sync() }
            }
            // Verify the staged copy before it replaces the target.
            val readBack = staged.readBytes()
            faultCheck(readBack.contentEquals(bytes)) {
                "The staged save did not keep the text (wrote ${bytes.size} bytes, read ${readBack.size})"
            }
            if (!staged.renameTo(target) && !staged.isFile) {
                // Some providers refuse a rename over an existing file; delete and retry once.
                target.delete()
                faultCheck(staged.renameTo(target)) { "Could not replace ${target.name} with the saved copy" }
            }
            true
        }.getOrElse {
            // The fault is handled (the fallback write below runs), but it goes into
            // the Crash Info store as a non-fatal row.
            runCatching {
                com.rvdjv.pawnmc.apps_data.data_logging.HandledFaults.record(it)
            }
            runCatching { staged.delete() }
            false
        }
        if (stagedOk) return
        // Fallback: write straight to the target, then prove the bytes are there.
        java.io.FileOutputStream(target).use { stream ->
            stream.write(bytes)
            stream.flush()
            runCatching { stream.fd.sync() }
        }
        val readBack = target.readBytes()
        faultCheck(readBack.contentEquals(bytes)) {
            "Save did not reach disk (wrote ${bytes.size} bytes, read ${readBack.size})"
        }
    }

    /** Saves every modified document of [workspace]; returns how many were written. */
    suspend fun saveAll(workspace: Workspace? = activeWorkspace): Int {
        val target = workspace ?: return 0
        val dirty = target.documents.filter { it.isDirty }
        if (dirty.isEmpty()) {
            statusMessage = "Nothing to save"
            return 0
        }
        val writtenPaths = mutableListOf<String>()
        var saved = 0
        for (document in dirty) {
            if (saveDocument(document)) {
                saved++
                lastSavedPath?.let { writtenPaths += it }
            }
        }
        // Name the absolute path(s) actually written, so the user can verify where
        // the bytes landed (an old cache copy used to hide the original stayed stale).
        val locations = when {
            writtenPaths.isEmpty() -> target.name
            writtenPaths.size == 1 -> writtenPaths.first()
            else -> writtenPaths.take(2).joinToString(", ") +
                (if (writtenPaths.size > 2) ", +${writtenPaths.size - 2} more" else "")
        }
        statusMessage = if (saved == dirty.size) {
            "Saved $saved file(s): $locations"
        } else {
            "Saved $saved of ${dirty.size} file(s): $locations"
        }
        return saved
    }

    // ------------------------------------------------------------------
    // Replace / search
    // ------------------------------------------------------------------

    /** Replaces [find] with [replace] inside [file] on disk; 1 when changed. */
    suspend fun replaceInFile(
        file: File,
        find: String,
        replace: String,
        replaceAll: Boolean,
        workspace: Workspace? = activeWorkspace
    ): Int = withContext(Dispatchers.IO) {
        if (find.isEmpty() || !file.isFile) return@withContext 0
        try {
            val document = workspace?.documentFor(file)
            // A document with unsaved edits must not be overwritten from disk: writing
            // only the on-disk text back to the buffer silently threw the user's
            // edits away (and the tab still looked clean afterwards). Replace inside
            // the buffer instead and save the result, which is exactly what the user
            // is looking at.
            if (document != null && document.isLoaded && document.isDirty) {
                val original = document.content
                val updated = if (replaceAll) {
                    original.replace(find, replace)
                } else {
                    val index = original.indexOf(find)
                    if (index < 0) original
                    else original.replaceRange(index, index + find.length, replace)
                }
                if (updated == original) return@withContext 0
                document.updateContent(updated)
                return@withContext if (saveDocument(document)) 1 else 0
            }
            val original = file.readText()
            val updated = if (replaceAll) {
                original.replace(find, replace)
            } else {
                val index = original.indexOf(find)
                if (index < 0) original
                else original.replaceRange(index, index + find.length, replace)
            }
            if (updated != original) {
                file.writeText(updated)
                document?.let { open ->
                    open.updateContent(updated)
                    open.markSaved()
                }
                1
            } else {
                0
            }
        } catch (e: Exception) {
            statusMessage = "Replace failed in ${file.name}: ${e.localizedMessage}"
            0
        }
    }

    /** Replaces [find] with [replace] in every text file of a workspace. */
    suspend fun replaceInAllFiles(
        find: String,
        replace: String,
        workspace: Workspace? = activeWorkspace
    ): Int {
        val target = workspace ?: return 0
        if (find.isEmpty()) return 0
        var touched = 0
        withContext(Dispatchers.IO) {
            forEachWorkspaceFile(target.tree) { file ->
                try {
                    val original = file.readText()
                    val updated = original.replace(find, replace)
                    if (updated != original) {
                        file.writeText(updated)
                        touched++
                    }
                } catch (_: Exception) {
                }
            }
        }
        if (touched > 0) {
            target.documents.forEach { document ->
                try {
                    // Same rule as replaceInFile: replacing text on disk for a file
                    // with unsaved edits would drop those edits. Apply the replacement
                    // to the buffer and save it instead (the disk text and the buffer
                    // then hold the same result).
                    if (document.isDirty && document.isLoaded) {
                        val updated = document.content.replace(find, replace)
                        if (updated != document.content) {
                            document.updateContent(updated)
                            saveDocument(document)
                        }
                    } else {
                        document.updateContent(document.file.readText())
                        document.markSaved()
                    }
                } catch (_: Exception) {
                }
            }
        }
        statusMessage = when {
            touched > 0 -> "Replaced in $touched file(s)"
            else -> "No matches found"
        }
        return touched
    }

    /** Searches [query] in every file of a workspace and stores the hits. */
    fun search(query: String, workspace: Workspace? = activeWorkspace) {
        val target = workspace ?: return
        target.beginSearch(query)
        if (query.isEmpty()) {
            target.clearSearch()
            return
        }
        viewModelScope.launch {
            val hits = withContext(Dispatchers.IO) {
                val found = mutableListOf<WorkspaceSearchHit>()
                forEachWorkspaceFile(target.tree) { file ->
                    if (found.size >= MAX_SEARCH_HITS) return@forEachWorkspaceFile
                    try {
                        file.readLines().forEachIndexed { index, line ->
                            if (found.size < MAX_SEARCH_HITS && line.contains(query)) {
                                found += WorkspaceSearchHit(file, index + 1, line.trim().take(120))
                            }
                        }
                    } catch (_: Exception) {
                    }
                }
                found
            }
            target.assignSearch(query, hits)
            if (hits.isEmpty() && target.searchQuery == query) {
                statusMessage = "No matches in ${target.name}"
            }
        }
    }

    fun clearStatusMessage() {
        statusMessage = null
    }

    private fun scanDirectory(
        dir: File,
        depth: Int,
        budget: WorkspaceScanBudget
    ): List<WorkspaceNode> {
        if (depth > MAX_WORKSPACE_DEPTH) return emptyList()
        val entries = dir.listFiles() ?: return emptyList()
        val candidates = entries.asSequence()
            .filterNot { it.name.startsWith(".") }
            .take(budget.remaining.coerceAtLeast(0) + 1)
            .sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
            .toList()
        if (candidates.size > budget.remaining) budget.truncated = true
        return candidates.mapNotNull { entry ->
            if (budget.remaining <= 0) {
                budget.truncated = true
                return@mapNotNull null
            }
            budget.remaining--
            if (entry.isDirectory) {
                WorkspaceNode(entry, true, scanDirectory(entry, depth + 1, budget))
            } else {
                if (!isProbablyText(entry)) null else WorkspaceNode(entry, false)
            }
        }
    }
}

/** Depth-first walk over the scanned workspace files. */
private fun forEachWorkspaceFile(nodes: List<WorkspaceNode>, action: (File) -> Unit) {
    for (node in nodes) {
        if (node.isDirectory) {
            forEachWorkspaceFile(node.children, action)
        } else {
            action(node.file)
        }
    }
}

/** Cheap extension/heuristic filter so binaries stay out of the tree and searches. */
private fun isProbablyText(file: File): Boolean {
    val name = file.name.lowercase()
    if (name.endsWith(".png") || name.endsWith(".jpg") || name.endsWith(".jpeg") ||
        name.endsWith(".gif") || name.endsWith(".zip") || name.endsWith(".jar") ||
        name.endsWith(".so") || name.endsWith(".apk") || name.endsWith(".dex") ||
        name.endsWith(".bin") || name.endsWith(".aar") || name.endsWith(".pdf")
    ) {
        return false
    }
    return try {
        file.inputStream().use { input ->
            val buffer = ByteArray(512)
            var read = 0
            while (read < buffer.size) {
                val count = input.read(buffer, read, buffer.size - read)
                if (count < 0) break
                if (count == 0) continue
                read += count
            }
            (0 until read).none { buffer[it] == 0.toByte() }
        }
    } catch (_: Exception) {
        false
    }
}
