package com.rvdjv.pawnmc.user_interface.editor.workspace

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import java.io.File

/**
 * Real-path resolution for documents picked through a content provider.
 *
 * A document that maps back to shared storage is opened in place, so edits, saves and
 * compiles all touch the user's own file. Documents that only exist behind an archive or
 * cloud provider (no local path) are refused instead of copied into `cache/open`: the old
 * project copy left the original file untouched on save and compile, which looked like
 * "compile matches the buffer but the file never changes".
 *
 * The `.pawnmc-staged` marker helpers are kept so a leftover copy from an older build is
 * still recognised as a copy rather than mistaken for a folder the user owns.
 */
object SourceStaging {

    /** Folder holding project copies made by older builds. */
    const val STAGING_DIR_NAME = "open"

    /** File written at the root of a copied project; holds [ORIGINAL_ROOT_KEY]. */
    const val STAGED_MARKER = ".pawnmc-staged"

    /** Marker line naming the folder the copy was made from. */
    const val ORIGINAL_ROOT_KEY = "original-root="

    /** Folder a project copy lives in: `<cache>/open`. */
    fun stagingRoot(context: Context): File = File(context.cacheDir, STAGING_DIR_NAME)

    /** True when [dir] is a project copy made by an older build. */
    fun isStagedProject(dir: File?): Boolean {
        if (dir == null) return false
        return runCatching { File(dir, STAGED_MARKER).isFile }.getOrDefault(false)
    }

    /** Original folder a staged project was copied from, or null when [dir] is not one. */
    fun originalRootOf(dir: File?): File? {
        if (dir == null) return null
        val marker = runCatching { File(dir, STAGED_MARKER).readText() }.getOrNull() ?: return null
        val path = marker.lineSequence()
            .map { it.trim() }
            .firstOrNull { it.startsWith(ORIGINAL_ROOT_KEY) }
            ?.removePrefix(ORIGINAL_ROOT_KEY)
            ?.takeIf { it.isNotBlank() }
            ?: return null
        return File(path)
    }

    /**
     * The nearest ancestor folder of [file] that carries the staged marker, or null.
     * Walks up so a document inside a copied project is found as well.
     */
    fun stagedRootOf(file: File?): File? {
        var dir = file?.parentFile
        var depth = 0
        while (dir != null && depth < 8) {
            if (isStagedProject(dir)) return dir
            dir = dir.parentFile
            depth += 1
        }
        return null
    }

    /**
     * Real destination for a file inside a staged project copy, or null when [file] is
     * not a staged copy or the original folder is not reachable/readable.
     *
     * The copy keeps the project layout, so the relative path under the copy's root maps
     * straight back onto the same relative path under `original-root=`. This is what lets
     * Save resurrect a copy from an older build instead of silently writing into the
     * app cache while the user checks the original file.
     */
    fun originalFileFor(file: File): File? {
        val stagedRoot = stagedRootOf(file) ?: return null
        val originalRoot = originalRootOf(stagedRoot) ?: return null
        if (!originalRoot.isDirectory) return null
        val relative = runCatching { file.canonicalFile.toRelativeString(stagedRoot.canonicalFile) }
            .getOrNull() ?: return null
        if (relative.startsWith("..")) return null
        return File(originalRoot, relative)
    }

    /** True when [file] lives inside the app's own cache staging area or a staged project. */
    fun isStagedCopy(file: File): Boolean =
        file.name.startsWith("pawnmc-open-") || stagedRootOf(file) != null

    /**
     * The document's own file on shared storage, or null when its id names no local path.
     *
     * Tries the document id first and the tree id second (some providers hand the tree id
     * to `ACTION_VIEW`), and only ever returns an existing, readable file.
     */
    fun resolveRealFile(uri: Uri): File? {
        val ids = listOfNotNull(
            runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull(),
            runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull()
        ).distinct()
        return ids.asSequence()
            .mapNotNull { id -> plainPathForDocumentId(id) }
            .firstOrNull { file -> runCatching { file.isFile && file.canRead() }.getOrDefault(false) }
    }

    /**
     * Resolves a picked document to its real file, with a fallback for providers whose
     * document id is not a plain path.
     *
     * The system picker hands back ids like `msf:123` (DownloadsProvider), `image:456`
     * (MediaStore) or `content://com.zarchiver/...` for a file the user picked from
     * another manager. Those ids carry no path, so [resolveRealFile] cannot map them;
     * the document is then looked up by the name the provider reports under primary
     * storage (the same way the files used to be found when they were staged).
     */
    fun resolveRealFile(context: Context, uri: Uri): File? {
        resolveRealFile(uri)?.let { return it }
        if (uri.scheme == "file") {
            val path = uri.path ?: return reportUnresolved(uri)
            val file = File(path)
            if (runCatching { file.isFile && file.canRead() }.getOrDefault(false)) return file
        }
        val name = documentDisplayName(context, uri)?.takeIf { it.isNotBlank() } ?: return reportUnresolved(uri)
        return findByNameOnPrimaryStorage(name) ?: reportUnresolved(uri)
    }

    /** A picked document that has no real file is a handled fault worth a crash-log row. */
    private fun reportUnresolved(uri: Uri): File? {
        runCatching {
            com.rvdjv.pawnmc.apps_data.data_logging.HandledFaults.record(
                com.rvdjv.pawnmc.apps_data.data_logging.PawnMcFault(
                    "Cannot open the selected document (${uri})"
                )
            )
        }
        return null
    }

    /**
     * Finds a file named [name] under primary storage, Download and Documents first.
     *
     * Bounded breadth-first walk so a single bad pick can never scan a whole large
     * volume; hidden folders are skipped.
     */
    private fun findByNameOnPrimaryStorage(name: String): File? {
        val wanted = File(name).name
        if (wanted.isBlank()) return null
        val root = primaryStorageRoot()
        val queue = ArrayDeque<File>()
        listOf(
            File(root, android.os.Environment.DIRECTORY_DOWNLOADS),
            File(root, android.os.Environment.DIRECTORY_DOCUMENTS)
        ).forEach { if (it.isDirectory) queue += it }
        if (!root.isDirectory) return null
        queue += root
        var visited = 0
        while (queue.isNotEmpty() && visited < MAX_LOOKUP_ENTRIES) {
            val current = queue.removeFirst()
            val children = runCatching { current.listFiles()?.toList() }.getOrNull().orEmpty()
            visited += children.size
            val hit = children.firstOrNull { it.isFile && it.name.equals(wanted, ignoreCase = true) }
            if (hit != null && runCatching { hit.isFile && hit.canRead() }.getOrDefault(false)) return hit
            children.filter { it.isDirectory && !it.name.startsWith(".") }.forEach { queue += it }
        }
        return null
    }

    /** Upper bound on entries inspected while resolving a provider document by name. */
    private const val MAX_LOOKUP_ENTRIES = 20_000

    /**
     * Name the provider reports for [uri], cut to a single path component.
     */
    fun documentDisplayName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver
            .query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
            }
            ?.substringAfterLast('/')
            ?.substringAfterLast('\\')
            ?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment
                ?.substringAfterLast('/')
                ?.takeIf { segment -> segment.contains('.') && segment.length > 2 }
    }.getOrNull()

    /**
     * Plain file path behind a `primary:` / `emulated:` / `home:` / removable-volume
     * document id, or null when the id names no path this app can express.
     */
    private fun plainPathForDocumentId(documentId: String): File? {
        val prefix = documentId.substringBefore(':', "").lowercase()
        val relative = documentId.substringAfter(':', "")
        // `raw:` ids are an absolute path (DownloadProvider hands these out for files
        // it cannot express as a numeric row).
        if (prefix == "raw" && relative.startsWith("/")) {
            val raw = runCatching { File(relative).canonicalFile }.getOrNull() ?: return null
            return raw
        }
        val segments = relative.split('/').filter { it.isNotEmpty() }
        if (segments.any { it == ".." || it == "." }) return null
        val root = when (prefix) {
            "primary", "emulated" -> primaryStorageRoot()
            "home" -> File(primaryStorageRoot(), "Documents")
            else -> File("/storage", prefix).takeIf { it.isDirectory } ?: return null
        }
        if (segments.isEmpty()) return root
        return File(root, segments.joinToString(File.separator))
    }
}
