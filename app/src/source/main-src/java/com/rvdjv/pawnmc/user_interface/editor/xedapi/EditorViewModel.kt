package com.rvdjv.pawnmc.user_interface.editor.xedapi
import com.rvdjv.pawnmc.apps_data.data_logging.fault
import com.rvdjv.pawnmc.apps_data.data_logging.PawnMcFault

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.rvdjv.pawnmc.apps_data.data_config.AppStorage
import com.rvdjv.pawnmc.apps_data.data_config.ContentConfig
import com.rvdjv.pawnmc.user_interface.editor.workspace.WorkspaceSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

internal fun resolveEditorActiveFilePath(
    workspaceFilePath: String?,
    standaloneFilePath: String,
    standaloneFileVisible: Boolean,
    workspaceOpen: Boolean
): String? = workspaceFilePath
    ?: standaloneFilePath.takeIf { standaloneFileVisible || !workspaceOpen }

class EditorViewModel(
    initialFilePath: String,
    context: Context? = null,
    initialFileUri: Uri? = null,
    initialIsTemporaryFile: Boolean = initialFileUri == null &&
        context?.let { AppStorage.isInternalTemporaryPawnFile(it, initialFilePath) } == true
) : ViewModel() {

    private val appContext = context?.applicationContext
    private val config = appContext?.let {
        // A context without working storage (a bare test wrapper, a provider that is gone)
        // must not take the editor down: without a config the session simply remembers
        // nothing, which is exactly what a fresh install looks like.
        runCatching { ContentConfig.getInstanceOrNull() ?: ContentConfig.getInstance(it) }.getOrNull()
    }

    /** Single file opened from the app, outside any workspace. */
    var filePath by mutableStateOf(initialFilePath)
        private set

    private var activeDocumentUri: Uri? = initialFileUri
    var isTemporaryFile by mutableStateOf(initialIsTemporaryFile)
        private set

    val file: File get() = File(filePath)
    val fileName: String get() = file.name

    /**
     * Name shown for the open file when it differs from the path on disk.
     *
     * A document opened from outside PawnMC ("Open with" / PocketSAMP File Manager)
     * is shown under the name the provider reported, so the tab, the title bar and
     * the workspace list read like the file the user actually opened instead of the
     * path tail.
     */
    var displayName by mutableStateOf<String?>(null)
        private set

    /** Name to render for the single file: [displayName] when set, else the file name. */
    val visibleFileName: String get() = displayName ?: fileName

    /** Path currently held in [fileContent], used to skip redundant reloads. */
    private var loadedFilePath: String? = null

    //
    // Observation counters, read only through [showsStandaloneFile].
    //
    // Whether the open file belongs to a workspace is answered by walking every workspace
    // and its documents. That answer is read during composition at least four times per
    // `EditorScreen` pass, on *every* recomposition. Keeping it as a plain getter meant the
    // snapshot system never saw it: a workspace document being registered (or a workspace
    // opening) did not invalidate the screen, so the tab strip followed the click while
    // the canvas kept rendering the old file. Reading these counters inside the getter
    // subscribes the composition to the exact changes that can flip the answer.
    //
    /** Bumped whenever the list of open workspaces may have changed. */
    private var workspaceListRevision by mutableIntStateOf(0)
    /** Bumped whenever any workspace may have gained, dropped or activated a document. */
    private var workspaceDocumentsRevision by mutableIntStateOf(0)

    /** Re-marks the standalone question as recomposition-worthy. */
    fun invalidateWorkspaceObservation() {
        workspaceListRevision++
        workspaceDocumentsRevision++
        // Keep the process-wide open-editor snapshot in sync: workspace tabs plus the
        // standalone file. The CompileBracketScan candidate is picked from it.
        workspace.publishOpenedEditors(filePath.takeIf { it.isNotBlank() }?.let(::File))
    }

    private var latestEditorContent: String = ""
    private var loadGeneration = 0
    private var activeSaveJob: kotlinx.coroutines.Job? = null

    /** Workspace opened from the editor; empty until the user picks a folder. */
    val workspace = WorkspaceSession(context)

    var isLoading by mutableStateOf(true)
        private set

    var loadError by mutableStateOf<String?>(null)
        private set

    var fileContent by mutableStateOf<String?>(null)
        private set

    var lastSavedContent by mutableStateOf<String?>(null)
        private set

    var hasUnsavedChanges by mutableStateOf(false)
        private set

    var isSaving by mutableStateOf(false)
        private set

    var statusMessage by mutableStateOf<String?>(null)
        private set

    init {
        // A restored session keeps the remembered display name beside the path so the
        // tab keeps reading naturally.
        displayName = config?.n_last_selected_file_display_name
        // `workspace.isWorkspaceOpen` is already settled here: WorkspaceSession fills its
        // list synchronously in its own init and only hands the folder scans to the IO
        // dispatcher. Reading it up front keeps this constructor free of any deferred
        // work, which is what makes the view model constructible without a context.
        //
        // Defensive: `config` is nullable (built without a context via
        // `EditorViewModel(filePath)`), so every read through it uses a safe call.
        // Never call methods on `config` or on any interface-typed field directly in
        // this init block without a null check - doing so risks an NPE during
        // construction, which crashes the first frame of composition.
        val initialFile = file.takeIf { filePath.isNotBlank() && it.isFile }
        val alreadyTabbed = initialFile?.let { file ->
            workspace.openWorkspaces.any { it.documentFor(file) != null }
        } == true
        if (initialFile != null && !alreadyTabbed) {
            // A remembered standalone path can outlive its workspace root. Register it
            // as a real tab now so "No file open" cannot coexist with an editable buffer
            // that has no tab to represent it.
            workspace.openExternalFile(initialFile, displayName)
            isLoading = false
        } else if (filePath.isNotBlank() && !workspace.isWorkspaceOpen) loadFile()
        else isLoading = false
    }

    /**
     * Points the editor at [path], the file the main screen has selected.
     *
     * [reopen] is the host saying "the user just opened this again" (a fresh announcement),
     * as opposed to the editor merely re-reading its current file. Only that clears a
     * previous close: a name-only re-attach must leave a closed tab closed.
     */
    fun attachFile(path: String, name: String? = null, reopen: Boolean = false) {
        if (reopen && path.isNotBlank() && path == closedStandalonePath) {
            closedStandalonePath = null
            invalidateWorkspaceObservation()
        }
        if (path.isBlank() || (path == filePath && loadedFilePath == path)) {
            // A pure name change (the same buffer shown under its real document name)
            // must not reload the file.
            if (path.isNotBlank() && path == filePath) displayName = name
            return
        }
        displayName = name
        if (path != filePath) {
            activeDocumentUri = null
            config?.n_last_selected_file_uri = null
        }
        filePath = path
        isTemporaryFile =
            activeDocumentUri == null &&
                appContext?.let { AppStorage.isInternalTemporaryPawnFile(it, path) } == true
        // Load unconditionally: when a workspace already holds this file, the editor
        // renders it from that document's buffer, and otherwise from this one. Loading
        // only "when no workspace is open" left the file empty whenever a workspace had
        // been restored in the background.
        if (!workspace.openWorkspaces.any { it.documentFor(file) != null }) loadFile()
    }

    /**
     * True when the open file belongs to no workspace - an outside document, or a single
     * file the main screen selected - so the editor renders it as a lone buffer.
     *
     * `isWorkspaceOpen` alone is not enough: an unrelated workspace restored in the
     * background used to mask the file just opened from another app, which showed up as
     * an empty editor even though the document content had been read.
     */
    val showsStandaloneFile: Boolean
        get() {
            // Snapshot reads first: they are what makes the composition re-evaluate the
            // answer when a workspace opens or a document is registered (see the counters
            // above). The plain scan below is not observed by Compose.
            if (workspaceListRevision < 0 || workspaceDocumentsRevision < 0) return false
            // Closed buffers are not shown again: the host keeps announcing the file the
            // main screen selected, and that stale path used to put a closed document
            // straight back on the canvas (the "tab closes, file stays" report).
            if (closedStandalonePath == filePath) return false
            return filePath.isNotBlank() &&
                !workspace.openWorkspaces.any { it.documentFor(file) != null }
        }

    /**
     * A standalone buffer the user closed while its path stayed the host's current file.
     *
     * Only that buffer is suppressed; [attachFile] or a new selection clears it, so the
     * same file can be opened again afterwards.
     */
    private var closedStandalonePath by mutableStateOf<String?>(null)

    /**
     * The user closed this document's tab; stop rendering it as the standalone buffer.
     *
     * The close must be complete: the tab leaves its workspace, a closed standalone
     * buffer is never shown again, and the host's remembered path is cleared when it
     * pointed at this file so the next launch (or the "Open a file" flow) cannot bring
     * the closed document back. The old close only removed the tab while the canvas
     * kept editing the same buffer, and the remembered file path kept re-opening it,
     * which is why a closed file stayed editable and survived a restart.
     */
    fun closeDocument(file: File) {
        val closedPath = file.absolutePath
        val wasStandalone = closedPath == filePath
        workspace.closeDocument(file)
        if (wasStandalone || closedStandalonePath == closedPath) {
            closedStandalonePath = closedPath
        }
        // Closing the last document must leave nothing editable behind: with no active
        // document left, the standalone path is suppressed too (closed marker), so a
        // stale `filePath` from an earlier selection can never reappear on the canvas as
        // an editable buffer after the tabs were all closed. The marker keeps the old
        // "name-only re-announcement does not reopen a closed tab" rule intact.
        if (workspace.activeDocument == null && filePath.isNotBlank()) {
            closedStandalonePath = filePath
        }
        // Forget the host's selection when it was this file: a closed document must
        // not be re-announced as "the current file" on the next launch or resume.
        if (config?.n_last_selected_file_path == closedPath) {
            config.n_last_selected_file_path = null
            config.n_last_selected_file_uri = null
        }
        // Persist right here so every close path (tab strip, explorer row, menu) removes
        // the file from the remembered tab list - otherwise a closed file came back on
        // the next restart.
        workspace.persistOpenTabs()
        invalidateWorkspaceObservation()
    }

    /**
     * Drops the standalone buffer state so the editor shows "No file open".
     *
     * Clearing [filePath] makes [showsStandaloneFile] false, which also stops the
     * canvas from editing a closed file (the "closed file still editable" report).
     */
    fun clearStandaloneBuffer() {
        filePath = ""
        displayName = null
        activeDocumentUri = null
        closedStandalonePath = null
        fileContent = null
        lastSavedContent = null
        latestEditorContent = ""
        hasUnsavedChanges = false
        isTemporaryFile = false
        isLoading = false
        loadError = null
        if (config?.n_last_selected_file_path != null) {
            config.n_last_selected_file_path = null
            config.n_last_selected_file_uri = null
            config.n_last_selected_file_display_name = null
        }
        invalidateWorkspaceObservation()
    }

    fun loadFile() {
        val n_path = filePath
        if (n_path.isBlank()) {
            isLoading = false
            return
        }
        loadedFilePath = n_path
        val generation = ++loadGeneration
        isLoading = true
        loadError = null
        // Edits made while the read is in flight are newer than the file.
        val contentAtLoadStart = latestEditorContent
        viewModelScope.launch {
            try {
                if (!file.exists() && activeDocumentUri == null) {
                    loadError = "File not found: $n_path"
                    return@launch
                }
                val content = withContext(Dispatchers.IO) {
                    activeDocumentUri?.let { uri ->
                        val context = appContext ?: fault("File access is unavailable")
                        val input = context.contentResolver.openInputStream(uri)
                            ?: fault("Unable to open the saved destination")
                        input.bufferedReader().use { it.readText() }.also { text ->
                            ensureParentDirectory(file)
                            file.writeText(text)
                        }
                    } ?: readTextWithRetry(file)
                }
                if (generation != loadGeneration || n_path != filePath) return@launch
                val editedDuringLoad = latestEditorContent != contentAtLoadStart
                if (!editedDuringLoad) {
                    fileContent = content
                    lastSavedContent = content
                    latestEditorContent = content
                    hasUnsavedChanges = false
                }
            } catch (e: Exception) {
                if (generation == loadGeneration) {
                    loadError = "Failed to open file: ${e.localizedMessage ?: "Unknown error"}"
                }
            } finally {
                if (generation == loadGeneration) isLoading = false
            }
        }
    }

    fun onContentChanged(newContent: String) {
        latestEditorContent = newContent
        val original = lastSavedContent ?: ""
        hasUnsavedChanges = !isTemporaryFile && newContent != original
    }

    /**
     * Reads [file], retrying a few times before failing.
     *
     * Same rationale as the workspace reader: a read from shared storage can fail
     * with `EACCES (Permission denied)` for one attempt while the grant is valid,
     * and a retry immediately after succeeds (the reported case was the freshly
     * written `error.pwn` demo template).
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
        throw lastError ?: PawnMcFault("Read failed without an exception")
    }

    fun saveFile(contentToSave: String, onSaved: (Boolean) -> Unit = {}) {
        if (isTemporaryFile) {
            statusMessage = "The internal temporary file cannot be saved. Use Save As to create a Pawn file."
            onSaved(false)
            return
        }
        if (isSaving) {
            statusMessage = "Save already in progress"
            return
        }
        isSaving = true
        statusMessage = "Saving..."
        activeSaveJob = viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    writeContent(contentToSave)
                }
                lastSavedContent = contentToSave
                hasUnsavedChanges = latestEditorContent != contentToSave
                isSaving = false
                activeSaveJob = null
                statusMessage = "Saved successfully"
                onSaved(true)
            } catch (e: Exception) {
                isSaving = false
                activeSaveJob = null
                statusMessage = "Save failed: ${e.localizedMessage}"
                onSaved(false)
            }
        }
    }

    suspend fun saveFileSync(currentContent: String): Boolean {
        if (isTemporaryFile) {
            statusMessage = "The internal temporary file cannot be saved. Use Save As to create a Pawn file."
            return false
        }
        activeSaveJob?.join()
        if (isSaving) return false
        isSaving = true
        return try {
            withContext(Dispatchers.IO) {
                writeContent(currentContent)
            }
            lastSavedContent = currentContent
            hasUnsavedChanges = latestEditorContent != currentContent
            statusMessage = "Saved successfully"
            isSaving = false
            true
        } catch (e: Exception) {
            statusMessage = "Save failed: ${e.localizedMessage}"
            isSaving = false
            false
        }
    }

    fun saveAs(
        uri: Uri,
        content: String,
        displayName: String,
        onSaved: (Boolean) -> Unit = {}
    ) {
        if (isSaving) {
            statusMessage = "Save already in progress"
            onSaved(false)
            return
        }
        val context = appContext
        if (context == null) {
            statusMessage = "Save As failed: file access is unavailable"
            onSaved(false)
            return
        }
        // No extension gate: the user is free to pick any filename/format in the picker.
        // Rejecting a name the picker accepted (and reported as a failure) left the
        // destination empty while the provider still created the file, which is the
        // reported "failed choose file format" shown after a successful pick.

        isSaving = true
        statusMessage = "Saving..."
        viewModelScope.launch {
            try {
                // Unikkan nama bila file dengan nama yang sama sudah ada: "nama - copy1",
                // "nama - copy2", dst. Berlaku pada nama tampilan sekaligus nama mirror.
                val n_original = displayName
                    .substringAfterLast('/')
                    .replace(Regex("[^A-Za-z0-9._-]"), "_")
                    .ifBlank { "untitled.pwn" }
                val saveAsRoot = File(File(context.filesDir, "PawnMC"), "SaveAs")
                val uniqueName = uniqueSaveAsName(n_original, saveAsRoot)
                val mirrorFile = File(
                    saveAsRoot.resolve(Integer.toHexString(uri.toString().hashCode())),
                    uniqueName
                )
                withContext(Dispatchers.IO) {
                    writeDocumentText(context, uri, content)
                    ensureParentDirectory(mirrorFile)
                    mirrorFile.writeText(content)
                }

                activeDocumentUri = uri
                filePath = mirrorFile.absolutePath
                loadedFilePath = filePath
                this@EditorViewModel.displayName = uniqueName
                isTemporaryFile = false
                fileContent = content
                latestEditorContent = content
                lastSavedContent = content
                hasUnsavedChanges = false
                config?.n_last_selected_file_path = filePath
                config?.n_last_selected_file_display_name = uniqueName
                config?.n_last_selected_file_uri = uri.toString()
                statusMessage = "Saved successfully"
                isSaving = false
                onSaved(true)
            } catch (e: Exception) {
                isSaving = false
                statusMessage = "Save As failed: ${e.localizedMessage ?: "Unknown error"}"
                onSaved(false)
            }
        }
    }

    /**
     * Returns [name] unchanged when no existing file uses it; otherwise returns
     * `base - copy1`, `base - copy2`, ... stopping at the first free index.
     *
     * The base keeps its extension: `main.pwn` -> `main - copy1.pwn`. A name without a
     * dot has no extension to preserve and becomes `name - copy1`. Detection is done on the
     * already-sanitised names, so it behaves the same for every provider.
     */
    internal fun uniqueSaveAsName(name: String, directory: File): String {
        val clean = name.substringAfterLast('/').ifBlank { "untitled.pwn" }
        // Every Save As gets its own hash folder under `PawnMC/SaveAs`; the existing names
        // are collected across the whole tree so a second save of the same name sees the
        // first one and becomes `name - copy1`.
        val existing = if (directory.isDirectory) {
            directory.walkTopDown().filter { it.isFile }.map { it.name.lowercase() }.toSet()
        } else emptySet()
        if (clean.lowercase() !in existing) return clean
        val dot = clean.lastIndexOf('.')
        val base = if (dot > 0) clean.substring(0, dot) else clean
        val ext = if (dot > 0) clean.substring(dot) else ""
        var index = 1
        while (true) {
            val candidate = "$base - copy$index$ext"
            if (candidate.lowercase() !in existing) return candidate
            index++
        }
    }

    private fun writeContent(content: String) {
        activeDocumentUri?.let { uri ->
            val context = appContext ?: fault("File access is unavailable")
            writeDocumentText(context, uri, content)
        }
        ensureParentDirectory(file)
        file.writeText(content)
    }

    /**
     * Writes [content] to a SAF [uri] and verifies the provider kept it.
     *
     * `"wt"` truncates before writing, so a provider that opens the stream but drops
     * the bytes left the destination empty while the save reported success. `"w"`
     * truncates and writes in one step, and a provider that refuses `"w"` falls back to
     * `"rwt"` / `"wt"`. Every path re-reads the destination once to confirm the bytes
     * actually landed; a mismatch throws so the caller reports the failure instead of
     * claiming "Saved successfully" over an empty file.
     */
    internal fun writeDocumentText(context: Context, uri: Uri, content: String) {
        val bytes = content.toByteArray(Charsets.UTF_8)
        val modes = listOf("w", "rwt", "wt")
        var lastError: Exception? = null
        for (mode in modes) {
            try {
                val output = context.contentResolver.openOutputStream(uri, mode)
                if (output == null) {
                    lastError = PawnMcFault("Unable to open the saved destination")
                    continue
                }
                output.use { stream ->
                    stream.write(bytes)
                    stream.flush()
                }
                val written = runCatching {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        input.readBytes()
                    }
                }.getOrNull()
                if (written == null || written.contentEquals(bytes)) return
                lastError = PawnMcFault(
                    "The destination did not keep the saved text (" +
                        "wrote ${bytes.size} bytes, read back ${written.size})"
                )
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw lastError ?: PawnMcFault("Unable to write the saved destination")
    }

    private fun ensureParentDirectory(target: File) {
        val parent = target.parentFile ?: return
        if (!parent.isDirectory && !parent.mkdirs()) {
            fault("Unable to create directory: ${parent.absolutePath}")
        }
    }

    fun clearStatusMessage() {
        statusMessage = null
    }
}

class EditorViewModelFactory(private val filePath: String) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(EditorViewModel::class.java)) {
            // `Class.cast` is the checked form of `as T`, so a mismatched model class
            // fails at the factory instead of leaving an unchecked warning behind.
            return modelClass.cast(EditorViewModel(filePath))
                ?: throw PawnMcFault("Unknown ViewModel class")
        }
        throw PawnMcFault("Unknown ViewModel class")
    }
}
/**
 * Builds the editor view model once for the whole activity.
 */
class EditorViewModelFactoryForActivity(context: Context) : ViewModelProvider.Factory {

    private val appContext: Context = context.applicationContext ?: context

    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(EditorViewModel::class.java)) {
            val config = ContentConfig.getInstanceOrNull() ?: ContentConfig.getInstance(appContext)
            val path = config.n_last_selected_file_path.orEmpty()
            val uri = config.n_last_selected_file_uri?.let { Uri.parse(it) }
            return modelClass.cast(EditorViewModel(path, appContext, uri))
                ?: throw PawnMcFault("Unknown ViewModel class")
        }
        throw PawnMcFault("Unknown ViewModel class")
    }
}
