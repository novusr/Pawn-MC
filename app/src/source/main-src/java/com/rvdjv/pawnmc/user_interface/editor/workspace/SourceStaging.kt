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
