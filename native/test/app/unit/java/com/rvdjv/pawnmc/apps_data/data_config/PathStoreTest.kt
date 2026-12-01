package com.rvdjv.pawnmc.apps_data.data_config

import android.content.Context
import android.content.ContextWrapper
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * The `Documents/PawnMC/<surface>/<surface>.json` store.
 *
 * These tests pin the three rules that made a reinstall lose (or mis-target) the
 * remembered Xed workspace folders:
 *
 *  1. a store is never created in a fallback location - only in a folder that exists;
 *  2. a write merges, so an empty in-memory list cannot wipe the file;
 *  3. a folder the restore could not use is not silently dropped from the store, while
 *     an entry that can never work (gone, or under the app cache) is.
 */
class PathStoreTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private lateinit var documents: File
    private lateinit var external: File
    private lateinit var filesDir: File
    private lateinit var cacheDir: File
    private lateinit var context: PathStoreContext

    @Before
    fun setUp() {
        // Public Documents is the only root that survives an uninstall; the external and
        // private roots are the fallbacks that must never receive a store.
        documents = temporaryFolder.newFolder("documents")
        external = temporaryFolder.newFolder("external")
        filesDir = temporaryFolder.newFolder("files")
        cacheDir = temporaryFolder.newFolder("cache")
        context = PathStoreContext(filesDir, external, cacheDir)
        AppStorage.documentsRootOverride = { documents }
        AppStorage.publicWriteAccessOverride = { true }
    }

    @After
    fun tearDown() {
        AppStorage.documentsRootOverride = null
        AppStorage.publicWriteAccessOverride = null
    }

    @Test
    fun `a store is never created in a fallback location`() {
        // Neither Documents/PawnMC nor the app-scoped tree has a `workspace` folder yet:
        // exactly the state of a fresh install before anything was ever opened.
        assertNull("no folder to write into means no file handle", PathStore.fileFor(context, "workspace"))
        assertFalse(PathStore.isAvailable(context, "workspace"))

        val survived = PathStore.writePaths(context, "workspace", listOf(documents.absolutePath))

        assertEquals("nothing can be written", listOf(documents.absolutePath), survived)
        assertFalse(
            "a write must not create the store under Android/data",
            File(File(external, AppStorage.PUBLIC_DIR_NAME), "workspace/workspace.json").exists()
        )
        assertFalse(
            "a write must not create the store under files/.pawnmc",
            File(File(filesDir, ".pawnmc"), "workspace/workspace.json").exists()
        )
    }

    @Test
    fun `the public store is read even when the grant is not reported yet`() {
        val real = File(documents, AppStorage.PUBLIC_DIR_NAME).apply { mkdirs() }
        val shared = File(real, "projects").apply { mkdirs() }
        val store = File(File(real, "workspace"), "workspace.json").apply { parentFile?.mkdirs() }
        writeStore(store, listOf(shared.absolutePath))

        // The grant is reported missing. The store is still on disk and readable, and that is
        // exactly the case that must work: the restore runs on the next resume, when the
        // grant is back, and it should use the folders rather than report "nothing saved".
        AppStorage.publicWriteAccessOverride = { false }

        assertEquals(
            "a readable store is preferred over 'not available'",
            listOf(shared.absolutePath),
            PathStore.readPaths(context, "workspace")
        )
        assertTrue("reading never modifies the store", store.isFile)
    }

    @Test
    fun `an empty list never overwrites the store`() {
        val project = File(documents, "PawnMC/projects").apply { mkdirs() }
        val store = storeFile()
        writeStore(store, listOf(project.absolutePath))

        // This is the shape of the bug: a session that restored nothing writes its empty
        // list back and the file is gone for the next launch.
        val survivors = PathStore.writePaths(context, "workspace", emptyList())

        assertTrue("the file must still exist", store.isFile)
        assertEquals(
            "the remembered folder must survive an empty write",
            listOf(project.absolutePath),
            readStore(store)
        )
        assertEquals("the returns mirror what is stored", listOf(project.absolutePath), survivors)
    }

    @Test
    fun `cache folders are recognised and pruned by a write`() {
        // Documented reproduction: the JSON on the device held a shared Documents/Download
        // folder and the app cache folder (an ad-hoc workspace created for an outside file).
        val download = File(temporaryFolder.root, "Download").apply { mkdirs() }
        val cacheFolder = File(cacheDir, "open").apply { mkdirs() }
        writeStore(storeFile(), listOf(download.absolutePath, cacheFolder.absolutePath))

        assertTrue(PathStore.isAppCachePath(context, cacheFolder.absolutePath))
        assertFalse(PathStore.isAppCachePath(context, download.absolutePath))

        val survivors = PathStore.writePaths(
            context,
            "workspace",
            listOf(download.absolutePath, cacheFolder.absolutePath)
        )
        assertEquals(listOf(download.absolutePath), survivors)
        assertEquals(listOf(download.absolutePath), readStore(storeFile()))
    }

    @Test
    fun `a segment that merely shares a prefix with the cache folder is not cache`() {
        val neighbour = File(filesDir, "cache2").apply { mkdirs() }
        val nested = File(cacheDir, "nested").apply { mkdirs() }

        assertTrue("the fixture really has a cache folder", cacheDir.isDirectory)
        assertFalse(
            "`cache2` is a different folder from `cache`",
            PathStore.isAppCachePath(context, neighbour.absolutePath)
        )
        assertTrue(PathStore.isAppCachePath(context, nested.absolutePath))
        assertTrue(PathStore.isAppCachePath(context, cacheDir.absolutePath))
    }

    @Test
    fun `an entry that does not exist any more is dropped by a write`() {
        val alive = File(temporaryFolder.root, "alive").apply { mkdirs() }
        val gone = File(temporaryFolder.root, "gone")
        writeStore(storeFile(), listOf(alive.absolutePath, gone.absolutePath))

        val written = PathStore.writePaths(
            context,
            "workspace",
            listOf(alive.absolutePath, gone.absolutePath)
        )

        assertEquals("a dead entry is not reported as stored", listOf(alive.absolutePath), written)
        assertEquals("a dead entry is not kept in the store", listOf(alive.absolutePath), readStore(storeFile()))
    }

    @Test
    fun `removing one entry keeps every other entry`() {
        val first = File(temporaryFolder.root, "first").apply { mkdirs() }
        val second = File(temporaryFolder.root, "second").apply { mkdirs() }
        val store = storeFile()
        writeStore(store, listOf(first.absolutePath, second.absolutePath))

        val kept = PathStore.removePaths(context, "workspace", listOf(first.absolutePath))

        assertEquals(listOf(second.absolutePath), kept)
        assertEquals(
            "only the dead entry is removed, the other one stays readable",
            listOf(second.absolutePath),
            readStore(store)
        )
    }

    @Test
    fun `removing nothing rewrites nothing`() {
        val project = File(temporaryFolder.root, "project").apply { mkdirs() }
        val store = storeFile()
        writeStore(store, listOf(project.absolutePath))
        val before = store.readText()

        PathStore.removePaths(context, "workspace", emptyList())

        assertEquals(before, store.readText())
    }

    @Test
    fun `clearPaths is the only call that empties the store`() {
        val project = File(temporaryFolder.root, "project").apply { mkdirs() }
        val store = storeFile()
        writeStore(store, listOf(project.absolutePath))

        PathStore.clearPaths(context, "workspace")

        assertFalse(store.exists())
        assertEquals(emptyList<String>(), PathStore.readPaths(context, "workspace"))
    }

    @Test
    fun `an unreadable store is ignored instead of failing the restore`() {
        val store = storeFile()
        store.writeText("{ not json")

        assertEquals(emptyList<String>(), PathStore.readPaths(context, "workspace"))
        assertTrue("the corrupt file is left for a human to inspect", store.isFile)
    }

    @Test
    fun `every candidate root is searched, in preference order`() {
        val candidates = PathStore.candidateRoots(context, "workspace").map { it.absolutePath }

        assertEquals(
            "Documents first, then the app-scoped tree, then the private root",
            listOf(
                File(documents, AppStorage.PUBLIC_DIR_NAME).absolutePath,
                File(external, AppStorage.PUBLIC_DIR_NAME).absolutePath,
                File(filesDir, ".pawnmc").absolutePath
            ),
            candidates
        )
    }

    @Test
    fun `public Documents wins over the app-scoped copy of the same store`() {
        val shared = File(temporaryFolder.root, "shared-project").apply { mkdirs() }
        val legacyOnly = File(temporaryFolder.root, "legacy-project").apply { mkdirs() }
        val legacyStore = File(File(external, AppStorage.PUBLIC_DIR_NAME), "workspace/workspace.json")
            .apply { parentFile?.mkdirs() }
        writeStore(legacyStore, listOf(legacyOnly.absolutePath))
        writeStore(storeFile(), listOf(shared.absolutePath))

        assertEquals(
            "the store that survives an uninstall is authoritative",
            listOf(shared.absolutePath),
            PathStore.readPaths(context, "workspace")
        )
    }

    @Test
    fun `without shared storage the store is not available and nothing is written`() {
        val privateFiles = temporaryFolder.newFolder("private-only")
        AppStorage.documentsRootOverride = null
        AppStorage.publicWriteAccessOverride = { false }
        val privateContext = PrivateOnlyContext(privateFiles)

        assertFalse(PathStore.isAvailable(privateContext, "workspace"))
        // The app-private root has no `workspace` folder, so the write is skipped. The
        // return value is what the caller asked to store, filtered by the same rules; an
        // existing private file is not the assertion here - the absence of a *new* store is.
        assertEquals(
            listOf(privateFiles.absolutePath),
            PathStore.writePaths(privateContext, "workspace", listOf(privateFiles.absolutePath))
        )
        assertFalse(
            "no store may appear under files/.pawnmc without any surface folder",
            File(File(File(privateFiles, ".pawnmc"), "workspace"), "workspace.json").exists()
        )
    }

    @Test
    fun `a store that only exists in the app-scoped tree is still read`() {
        // Migration case: an older build wrote Android/data/.../PawnMC/workspace; the
        // folders must be recovered from there, not silently ignored.
        val project = File(temporaryFolder.root, "old-project").apply { mkdirs() }
        val legacyStore = File(File(external, AppStorage.PUBLIC_DIR_NAME), "workspace/workspace.json")
        legacyStore.parentFile?.mkdirs()
        writeStore(legacyStore, listOf(project.absolutePath))

        assertEquals(listOf(project.absolutePath), PathStore.readPaths(context, "workspace"))
    }

    // ------------------------------------------------------------------
    // helpers
    // ------------------------------------------------------------------

    private fun storeFile(): File =
        File(File(File(documents, AppStorage.PUBLIC_DIR_NAME), "workspace"), "workspace.json")
            .apply { parentFile?.mkdirs() }

    private fun writeStore(file: File, paths: List<String>) {
        val root = JSONObject()
        root.put("schema", 1)
        val array = org.json.JSONArray()
        paths.forEach(array::put)
        root.put("paths", array)
        file.writeText(root.toString(2))
    }

    private fun readStore(file: File): List<String> {
        val array = JSONObject(file.readText()).getJSONArray("paths")
        return (0 until array.length()).map(array::getString)
    }
}

/**
 * Context for `PathStore`: the three roots the store may live in.
 *
 * `getExternalFilesDir` is the app-scoped shared tree (`Android/data/<pkg>/files`) and
 * `cacheDir` is where an outside document is staged - the folder that must never be a
 * remembered workspace.
 */
private class PathStoreContext(
    private val files: File,
    private val externalFiles: File,
    private val cache: File
) : ContextWrapper(null) {
    override fun getFilesDir(): File = files
    override fun getExternalFilesDir(type: String?): File? = externalFiles
    override fun getCacheDir(): File = cache
    override fun getExternalCacheDir(): File? = File(externalFiles, "cache")
}

/** A context with no shared storage at all, used to prove the "not available" path. */
private class PrivateOnlyContext(private val files: File) : ContextWrapper(null) {
    override fun getFilesDir(): File = files
    override fun getExternalFilesDir(type: String?): File? = null
    override fun getCacheDir(): File = File(files, "cache").apply { mkdirs() }
}
