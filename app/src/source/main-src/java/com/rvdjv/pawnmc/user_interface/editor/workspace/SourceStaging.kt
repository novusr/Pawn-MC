package com.rvdjv.pawnmc.user_interface.editor.workspace
import com.rvdjv.pawnmc.apps_data.data_logging.fault
import com.rvdjv.pawnmc.apps_data.data_logging.PawnMcFault

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.rvdjv.pawnmc.apps_data.data_compiler.Names
import java.io.File

/**
 * Project-folder copies for documents that have no reachable local path.
 *
 * A single-file copy in the app cache used to be the only default for a document
 * behind a cloud / archive provider. That copy lived in `cache/open/main.pwn`, so the
 * compiler's own discovery (which only walks the parents of the opened file) found no
 * `pawno/include`, no `qawno/include` and none of the sibling `.pwn` files the
 * gamemode includes. Worse, the cache copy was sometimes treated as if it were the
 * real project location.
 *
 * The rules implemented here, in order:
 *
 *  1. A real local path is always preferred. When the document id maps back to shared
 *     storage the user's own file is opened in place and *nothing* is copied.
 *  2. Only when that fails is the project folder copied - the folder holding
 *     `include/`, `pawno/`, `qawno/`, `includes/` or the `gamemodes/` folder - into
 *     `cache/open/<project>-<nano>/` with the same relative layout. Discovery then runs
 *     against the copy exactly like it would against the original.
 *  3. If even the folder cannot be copied, the single document is copied, as before.
 *
 * The copies are marked by a [STAGED_MARKER] file, so the rest of the app can tell a
 * project copy from a folder the user actually owns.
 */
object SourceStaging {

    /** Folder holding every project copy. */
    const val STAGING_DIR_NAME = "open"

    /** File written at the root of a copied project; holds [ORIGINAL_ROOT_KEY]. */
    const val STAGED_MARKER = ".pawnmc-staged"

    /** Marker line naming the folder the copy was made from. */
    const val ORIGINAL_ROOT_KEY = "original-root="

    /** Conventional include trees; their presence makes a folder a project root. */
    private val PROJECT_MARKERS = Names.INCLUDE_PROJECT_DIR_NAMES

    /** Largest project folder that is copied, in bytes. */
    private const val MAX_STAGED_BYTES = 40L * 1024L * 1024L

    /** Cap on the number of copied files, for the same reason. */
    private const val MAX_STAGED_FILES = 3_000

    /** How many ancestors are inspected when looking for a project root. */
    private const val MAX_ROOT_DEPTH = 6

    private const val DIRECTORY_MIME = DocumentsContract.Document.MIME_TYPE_DIR

    /** Folder a project copy lives in: `<cache>/open`. */
    fun stagingRoot(context: Context): File = File(context.cacheDir, STAGING_DIR_NAME)

    /** True when [dir] is a project copy made by [stageProject]. */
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
     * Project folder that should be staged for [file], or null when [file] is not
     * inside anything project-like.
     *
     * A real include tree wins over the folder's name: the nearest ancestor holding an
     * `include/`, `pawno/`, `qawno/` or `includes/` child is the project root, so
     * `user_project/gamemodes/main.pwn` with `user_project/pawno/include` stages
     * `user_project/` - staging `gamemodes/` alone would drop the include tree again.
     * Only when no include tree exists anywhere is the `gamemodes/` folder used, and
     * failing that the document's own folder.
     */
    fun findProjectRoot(file: File): File? {
        val parent = file.parentFile ?: return null
        if (isStagedProject(parent)) return null

        var dir: File? = parent
        var depth = 0
        var gamemodesFolder: File? = null
        while (dir != null && depth < MAX_ROOT_DEPTH) {
            val children = runCatching { dir!!.list()?.toList() }.getOrNull().orEmpty()
            val holdsInclude = children.any { name ->
                PROJECT_MARKERS.any { it.equals(name, ignoreCase = true) }
            }
            if (holdsInclude) return dir
            if (gamemodesFolder == null && dir!!.name.equals("gamemodes", ignoreCase = true)) {
                gamemodesFolder = dir
            }
            dir = dir.parentFile
            depth += 1
        }
        // No include tree around the source: the gamemodes folder (which carries the
        // sibling sources) or, with neither, the document's own folder.
        return gamemodesFolder ?: parent
    }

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
     * Replacement for the old single-file copy in the app cache.
     *
     * The document is first looked up as a real file on shared storage; only when that
     * fails does the project folder around it get copied (and, as a last resort, the
     * document alone). Returns null when the content cannot be read at all.
     */
    fun stageDocumentForUri(context: Context, uri: Uri): Pair<File, String?>? {
        val displayName = documentDisplayName(context, uri)
        val direct = resolveRealFile(uri)
        if (direct != null) return direct to displayName
        val staged = stageProjectForUri(context, uri, displayName) ?: stageDocument(context, uri, displayName)
            ?: return null
        return staged to displayName
    }

    /**
     * Name the provider reports for [uri], cut to a single path component.
     *
     * Kept here as well as in `FolderPicker` so a copy is always named after the
     * document, never after a provider's whole path.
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
     * Copies [projectRoot] into [stagingRoot] and returns the copy of [documentName].
     *
     * Same rules as the URI-based copy ([stageProjectForUri]) without the storage
     * framework: used when the folder is already readable through the file APIs, and by
     * the tests that pin the copy layout.
     */
    internal fun stageProject(projectRoot: File, documentName: String, stagingRoot: File): File? {
        if (!projectRoot.isDirectory) return null
        val baseName = projectRoot.name
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .ifBlank { "project" }
        val target = File(stagingRoot, "$baseName-${System.nanoTime()}")
        if (!copyDirectory(projectRoot, target)) {
            runCatching { target.deleteRecursively() }
            return null
        }
        runCatching {
            File(target, STAGED_MARKER).writeText("$ORIGINAL_ROOT_KEY${projectRoot.absolutePath}\n")
        }
        return findInTree(target, documentName)
    }

    /**
     * Copies the project folder that owns [uri] and returns the copy of the document
     * inside it, or null when no project root could be found/copied.
     *
     * Two copy strategies are used: a direct file copy when the folder is readable
     * through the file APIs, and a SAF child-document walk otherwise. The second is
     * what lets a document whose plain path is not readable still bring its whole
     * folder along.
     *
     * Public so the pickers can use it directly: they already run on the IO dispatcher,
     * and the copy has to be attempted before the single-document default.
     */
    fun stageProjectForUri(context: Context, uri: Uri, displayName: String?): File? {
        val resolver = context.contentResolver
        val documentId = runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull() ?: return null
        val projectId = findProjectDocumentId(resolver, uri, documentId) ?: return null

        val baseName = projectId.substringAfterLast('/', projectId.substringAfterLast(':'))
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .ifBlank { "project" }
        val target = File(stagingRoot(context), "$baseName-${System.nanoTime()}")
        val copied = copyProjectViaFile(projectId, target) ||
            copyProjectViaResolver(context, resolver, uri, projectId, target)
        if (!copied) {
            runCatching { target.deleteRecursively() }
            return null
        }
        runCatching {
            File(target, STAGED_MARKER).writeText(
                "$ORIGINAL_ROOT_KEY${plainPathForDocumentId(projectId)?.absolutePath ?: projectId}\n"
            )
        }
        return findInTree(target, displayName ?: uri.lastPathSegment.orEmpty())
    }

    /**
     * Document id of the project folder that owns [documentId], or null.
     *
     * Same rule as [findProjectRoot]: the nearest ancestor that lists an `include`,
     * `pawno`, `qawno` or `includes` child wins, and a `gamemodes` folder is only used when
     * no include tree exists anywhere above it. Children are listed through the resolver,
     * so this works for a provider even when its plain path is not readable.
     */
    private fun findProjectDocumentId(resolver: ContentResolver, uri: Uri, documentId: String): String? {
        val prefix = documentId.substringBefore(':', "")
        val relative = documentId.substringAfter(':', "")
        val segments = relative.split('/').filter { it.isNotEmpty() }
        if (segments.isEmpty()) return null

        val treeUri = runCatching {
            DocumentsContract.buildTreeDocumentUri(uri.authority, "$prefix:${segments.first()}")
        }.getOrNull() ?: return null

        var gamemodesCandidate: String? = null
        var depth = segments.size
        while (depth >= 1) {
            val candidate = "$prefix:" + segments.take(depth).joinToString("/")
            val name = segments[depth - 1]
            val children = listChildNames(resolver, treeUri, candidate)
            val holdsInclude = children.any { child ->
                PROJECT_MARKERS.any { it.equals(child, ignoreCase = true) }
            }
            if (holdsInclude) return candidate
            if (gamemodesCandidate == null && name.equals("gamemodes", ignoreCase = true)) {
                gamemodesCandidate = candidate
            }
            depth -= 1
        }
        return gamemodesCandidate
    }

    /** Names of the direct children of [documentId], or empty when it cannot be listed. */
    private fun listChildNames(resolver: ContentResolver, treeUri: Uri, documentId: String): List<String> {
        val childrenUri = runCatching {
            DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, documentId)
        }.getOrNull() ?: return emptyList()
        return runCatching {
            resolver.query(
                childrenUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null, null, null
            )?.use { cursor ->
                val index = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                if (index < 0) return@use emptyList()
                buildList {
                    while (cursor.moveToNext()) add(cursor.getString(index))
                }
            } ?: emptyList()
        }.getOrDefault(emptyList())
    }

    /**
     * Copies the project with plain file APIs when [projectId] maps to a readable
     * directory, otherwise returns false so the resolver walk can take over.
     */
    private fun copyProjectViaFile(projectId: String, target: File): Boolean {
        val source = plainPathForDocumentId(projectId) ?: return false
        if (!runCatching { source.isDirectory }.getOrDefault(false)) return false
        return copyDirectory(source, target)
    }

    /** Copies the project by walking child documents; used when the path is not readable. */
    private fun copyProjectViaResolver(
        context: Context,
        resolver: ContentResolver,
        uri: Uri,
        projectId: String,
        target: File
    ): Boolean {
        val treeUri = runCatching {
            DocumentsContract.buildTreeDocumentUri(uri.authority, projectId)
        }.getOrNull() ?: return false
        val counter = intArrayOf(0)
        val bytes = longArrayOf(0L)

        fun copyChildren(documentId: String, dir: File): Boolean {
            val childrenUri = runCatching {
                DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, documentId)
            }.getOrNull() ?: return false
            if (!dir.exists() && !dir.mkdirs()) return false
            return runCatching {
                resolver.query(
                    childrenUri,
                    arrayOf(
                        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                        DocumentsContract.Document.COLUMN_MIME_TYPE
                    ),
                    null, null, null
                )?.use { cursor ->
                    val idIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val mimeIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                    if (idIndex < 0 || nameIndex < 0 || mimeIndex < 0) return@use false
                    while (cursor.moveToNext()) {
                        val childId = cursor.getString(idIndex)
                        val name = cursor.getString(nameIndex)?.takeIf { it.isNotBlank() } ?: continue
                        val mime = cursor.getString(mimeIndex)
                        if (mime == DIRECTORY_MIME) {
                            if (!copyChildren(childId, File(dir, name))) return@use false
                        } else {
                            counter[0] += 1
                            if (counter[0] > MAX_STAGED_FILES) return@use false
                            val documentUri = runCatching {
                                DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                            }.getOrNull() ?: continue
                            val input = runCatching { resolver.openInputStream(documentUri) }
                                .getOrNull() ?: continue
                            input.use { source ->
                                File(dir, name).outputStream().use { sink ->
                                    bytes[0] += source.copyTo(sink)
                                }
                            }
                            if (bytes[0] > MAX_STAGED_BYTES) return@use false
                        }
                    }
                    true
                } ?: false
            }.getOrDefault(false)
        }

        return copyChildren(projectId, target)
    }

    /**
     * Copies only [uri] into the staging folder, as a last resort.
     *
     * Used when the project folder cannot be located (a zip entry, a virtual document)
     * or cannot be copied (too large). The copy is named after the document so
     * `main.pwn` keeps its name.
     */
    private fun stageDocument(context: Context, uri: Uri, displayName: String?): File? {
        val resolver = context.contentResolver
        val name = displayName
            ?.substringAfterLast('/')
            ?.substringAfterLast('\\')
            ?.replace(Regex("[^A-Za-z0-9._-]"), "_")
            ?.takeIf { it.isNotBlank() }
            ?: "document"
        val extension = name.substringAfterLast('.', "").lowercase()
        val safeName = if (extension.isBlank()) "$name.txt" else
            "${name.substringBeforeLast('.')}.${extension.take(8)}"
        return runCatching {
            val target = File(stagingRoot(context), safeName)
            target.parentFile?.mkdirs()
            val input = resolver.openInputStream(uri) ?: fault("Cannot open the selected document")
            input.use { source -> target.outputStream().use { sink -> source.copyTo(sink) } }
            target
        }.getOrNull()
    }

    /** Recursive file copy that refuses a runaway folder (see the size caps). */
    private fun copyDirectory(source: File, target: File): Boolean {
        val counter = intArrayOf(0)
        val bytes = longArrayOf(0L)
        fun copyDir(from: File, to: File): Boolean {
            if (!to.exists() && !to.mkdirs()) return false
            val children = from.listFiles() ?: return true
            for (child in children) {
                val destination = File(to, child.name)
                if (child.isDirectory) {
                    if (!copyDir(child, destination)) return false
                } else if (child.isFile) {
                    counter[0] += 1
                    bytes[0] += child.length()
                    if (counter[0] > MAX_STAGED_FILES || bytes[0] > MAX_STAGED_BYTES) return false
                    if (!runCatching { child.copyTo(destination, overwrite = true) }.isSuccess) return false
                }
            }
            return true
        }
        return copyDir(source, target)
    }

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

    /** First file named [name] anywhere below [root], case-insensitively. */
    private fun findInTree(root: File, name: String): File? {
        val wanted = File(name).name
        if (wanted.isBlank()) return null
        val queue = ArrayDeque<File>()
        queue += root
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            val children = runCatching { current.listFiles()?.toList() }.getOrNull().orEmpty()
            val hit = children.firstOrNull { it.isFile && it.name.equals(wanted, ignoreCase = true) }
            if (hit != null) return hit
            children.filter { it.isDirectory && !it.name.startsWith(".") }.forEach { queue += it }
        }
        return null
    }
}
