package com.rvdjv.pawnmc.user_interface.editor

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import com.rvdjv.pawnmc.apps_data.data_config.AppStorage
import com.rvdjv.pawnmc.apps_data.data_config.ContentConfig
import com.rvdjv.pawnmc.apps_data.data_config.ContentConfigFile
import com.rvdjv.pawnmc.user_interface.editor.workspace.MAX_OPEN_WORKSPACES
import com.rvdjv.pawnmc.user_interface.editor.workspace.WorkspaceSession
import com.rvdjv.pawnmc.user_interface.editor.workspace.WorkspaceNode
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.lang.reflect.Proxy

/**
 * What the Xed workspace panel does after a reinstall.
 *
 * The reported behaviour: `Documents/PawnMC/workspace/workspace.json` still listed the
 * folders, the prefs copy was gone (a reinstall wipes it), and the panel came up empty -
 * or, in the intermediate attempt, opened `Documents/PawnMC/workspace` itself, the
 * bookkeeping folder that holds `workspace.json`.
 *
 * These tests drive the real restore logic against real temporary folders, with the
 * "reinstall" modelled by an empty prefs list and a store that carries the paths.
 */
class WorkspaceRestoreTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private lateinit var documents: File
    private lateinit var external: File
    private lateinit var filesDir: File
    private lateinit var cacheDir: File
    private lateinit var context: RestoreContext

    /** What the reinstall left behind in Documents/PawnMC. */
    private lateinit var pawnRoot: File

    @Before
    fun setUp() {
        documents = temporaryFolder.newFolder("documents")
        external = temporaryFolder.newFolder("external")
        filesDir = temporaryFolder.newFolder("files")
        cacheDir = temporaryFolder.newFolder("cache")
        context = RestoreContext(filesDir, external, cacheDir)
        AppStorage.documentsRootOverride = { documents }
        AppStorage.publicWriteAccessOverride = { true }
        pawnRoot = File(documents, AppStorage.PUBLIC_DIR_NAME).apply { mkdirs() }
        // A fresh install: the config singleton has not been built yet and its JSON mirror
        // does not exist, so the restore really starts from an empty preference store.
        ContentConfig.resetInstanceForTest()
        SharedPreferencesProxy.reset()
        ContentConfigFile.candidateFiles(context).forEach { it.delete() }
        // The folder the bookkeeping lives in - the one that must never be opened as a
        // project folder.
        File(pawnRoot, "workspace").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        AppStorage.documentsRootOverride = null
        AppStorage.publicWriteAccessOverride = null
        SharedPreferencesProxy.reset()
        // The config singleton is built from the first context that asks for it; dropping it
        // keeps the next test from writing into this test's temporary folders.
        ContentConfig.resetInstanceForTest()
    }

    // ------------------------------------------------------------------
    // The core promise: a store with live paths reopens those paths
    // ------------------------------------------------------------------

    @Test
    fun `a reinstall reopens the folders listed in workspace json`() {
        val gamemode = project("Download/gamemode")
        writeStore(listOf(gamemode.absolutePath))

        // Empty prefs list: the app was just reinstalled.
        val session = session()
        session.restoreWorkspacesForTest(rememberedFolders = emptyList(), storeContext = context)

        assertEquals(
            "the remembered project must be the workspace the panel shows",
            1,
            session.openWorkspaces.size
        )
        assertEquals(gamemode.absolutePath, session.activeWorkspace?.root?.absolutePath)
        assertEquals(gamemode.absolutePath, session.openWorkspaces.single().root.absolutePath)
        assertFalse(
            "the bookkeeping folder must not be opened instead",
            session.openWorkspaces.any { it.root.absolutePath == File(pawnRoot, "workspace").absolutePath }
        )
    }

    @Test
    fun `the documented file with two paths opens the shared one and ignores the cache folder`() {
        val download = project("Download")
        val cacheFolder = File(cacheDir, "open").apply { mkdirs() }
        assertTrue(cacheFolder.isDirectory)

        // The exact shape the device held: a shareable folder and an app cache folder
        // (the ad-hoc workspace created for a document opened from outside).
        writeStore(listOf(download.absolutePath, cacheFolder.absolutePath))

        val session = session()
        session.restoreWorkspacesForTest(rememberedFolders = emptyList(), storeContext = context)

        assertEquals(
            "only the folder that will still exist after the next reinstall is opened",
            listOf(download.absolutePath),
            session.openWorkspaces.map { it.root.absolutePath }
        )
        assertEquals(
            "the cache entry is pruned from the store, the shared one is kept",
            listOf(download.absolutePath),
            readStore()
        )
    }

    @Test
    fun `the full reinstall flows ends with the project folder and its file in the tree`() {
        val project = project("Download/gamemode")
        val serverSource = File(project, "gamemodes/server.pwn")
        serverSource.parentFile?.mkdirs()
        serverSource.writeText("main() {}")
        writeStore(listOf(project.absolutePath))

        val session = session()
        session.restoreWorkspacesForTest(emptyList(), context)

        val workspace = session.activeWorkspace
        assertNotNull("a workspace must be open after the restore", workspace)
        assertEquals(project.absolutePath, workspace!!.root.absolutePath)

        // The scan is asynchronous; wait for it the way the existing editor tests do and
        // assert the tree actually contains the user's files, not just an empty root.
        val scanned = waitForTree(session, workspace)
        assertTrue(
            "the panel must list the project's folders: ${scanned.map { it.file.name }}",
            scanned.any { it.isDirectory && it.file.name == "gamemodes" }
        )
        assertTrue(
            "the folder must show the source inside it",
            scanned.first { it.file.name == "gamemodes" }
                .children.any { it.file.name == "server.pwn" }
        )
    }

    // ------------------------------------------------------------------
    // The intermediate bug: the bookkeeping folder was opened as a project
    // ------------------------------------------------------------------

    @Test
    fun `a store pointing at the bookkeeping folder opens nothing`() {
        val bookkeeping = File(pawnRoot, "workspace")
        writeStore(listOf(bookkeeping.absolutePath))

        val session = session()
        session.restoreWorkspacesForTest(emptyList(), context)

        assertFalse(
            "Documents/PawnMC/workspace holds workspace.json, it is not a project",
            session.isWorkspaceOpen
        )
        assertEquals(emptyList<String>(), readStore())
    }

    @Test
    fun `the bookkeeping folder is refused even when the app cannot see Documents`() {
        // The grant is reported missing, so `documentsRoot()` answers null and the guard
        // used to compare against the private fallback only. The bookkeeping folder of the
        // public tree is still known by path and must be recognised.
        val bookkeeping = File(pawnRoot, "workspace")
        AppStorage.publicWriteAccessOverride = { false }
        writeStore(listOf(bookkeeping.absolutePath))

        val session = session()
        session.restoreWorkspacesForTest(emptyList(), context)

        assertFalse(session.isWorkspaceOpen)
    }

    @Test
    fun `the bookkeeping folder is refused when opened by hand`() {
        val session = session()
        session.openWorkspace(File(pawnRoot, "workspace"))

        assertFalse(session.isWorkspaceOpen)
        assertTrue(
            "the user is told why instead of getting a silent no-op",
            session.statusMessage?.contains("own data") == true
        )
    }

    // ------------------------------------------------------------------
    // Never erasing a store because one launch opened only part of it
    // ------------------------------------------------------------------

    @Test
    fun `a restore that only opens part of the store keeps the rest`() {
        val projects = (1..MAX_OPEN_WORKSPACES + 2).map { project("proj$it") }
        writeStore(projects.map { it.absolutePath })

        val session = session()
        session.restoreWorkspacesForTest(emptyList(), context)

        assertEquals(MAX_OPEN_WORKSPACES, session.openWorkspaces.size)
        assertEquals(
            "folders beyond the open limit are not attempted and must not be erased",
            projects.map { it.absolutePath },
            readStore()
        )
    }

    @Test
    fun `a dead entry is pruned while a live one is kept`() {
        val alive = project("alive")
        val dead = File(temporaryFolder.root, "deleted-project")
        writeStore(listOf(alive.absolutePath, dead.absolutePath))

        val session = session()
        session.restoreWorkspacesForTest(emptyList(), context)

        assertEquals(listOf(alive.absolutePath), session.openWorkspaces.map { it.root.absolutePath })
        assertEquals(listOf(alive.absolutePath), readStore())
    }

    @Test
    fun `an empty in-memory list never wipes the store`() {
        val alive = project("alive")
        writeStore(listOf(alive.absolutePath))

        // Nothing in prefs and nothing to open: the pre-permission restore used to write
        // its empty result back and the next launch had nothing to restore at all.
        val session = session()
        session.restoreWorkspacesForTest(emptyList(), context)

        assertEquals(listOf(alive.absolutePath), readStore())
    }

    @Test
    fun `restoring twice does not duplicate a workspace`() {
        val project = project("gamemode")
        writeStore(listOf(project.absolutePath))

        val session = session()
        session.restoreWorkspacesForTest(emptyList(), context)
        session.restoreWorkspacesForTest(emptyList(), context)

        assertEquals(1, session.openWorkspaces.size)
    }

    // ------------------------------------------------------------------
    // Tabs
    // ------------------------------------------------------------------

    @Test
    fun `restored folders reopen their remembered tabs`() {
        val project = project("gamemode")
        val main = File(project, "gamemodes/main.pwn").apply {
            parentFile?.mkdirs()
            writeText("main() {}")
        }
        val data = File(project, "gamemodes/data.pwn").apply {
            parentFile?.mkdirs()
            writeText("data() {}")
        }
        writeStore(listOf(project.absolutePath))

        val session = session()
        session.restoreWorkspacesForTest(emptyList(), context)
        val tabs = listOf(
            listOf(project.absolutePath, main.absolutePath, data.absolutePath)
        )
        session.restoreTabsForTest(
            rememberedFolders = listOf(project.absolutePath),
            storeContext = context,
            tabsSource = tabs,
            activeSource = listOf(listOf(project.absolutePath, data.absolutePath))
        )

        val workspace = session.activeWorkspace
        assertNotNull(workspace)
        // The active tab is applied before the queue drains, so it is observable right away.
        assertEquals(
            "the remembered active file becomes the active tab",
            data.absolutePath,
            workspace!!.activePath
        )
        // Either still queued or already loaded - never more, never fewer, than the two
        // remembered files.
        assertEquals(
            "both remembered tabs are reopened exactly once",
            2,
            workspace.documents.size + session.queuedTabCountForTest()
        )
    }

    @Test
    fun `tabs of a deleted file are skipped instead of blocking the queue`() {
        val project = project("gamemode")
        val alive = File(project, "main.pwn").apply { writeText("main() {}") }
        val gone = File(project, "gone.pwn")
        writeStore(listOf(project.absolutePath))

        val session = session()
        session.restoreWorkspacesForTest(emptyList(), context)
        session.restoreTabsForTest(
            rememberedFolders = listOf(project.absolutePath),
            storeContext = context,
            tabsSource = listOf(listOf(project.absolutePath, gone.absolutePath, alive.absolutePath)),
            activeSource = listOf(listOf(project.absolutePath, gone.absolutePath))
        )

        assertEquals(
            "only the file that still exists is queued",
            1,
            session.queuedTabCountForTest()
        )
        assertEquals(
            "a deleted active file does not become the active tab",
            null,
            session.activeWorkspace?.activePath
        )
    }

    // ------------------------------------------------------------------
    // helpers
    // ------------------------------------------------------------------

    private fun project(relative: String): File =
        File(temporaryFolder.root, relative).apply { mkdirs() }

    private fun storeFile(): File =
        File(File(pawnRoot, "workspace"), "workspace.json")

    private fun writeStore(paths: List<String>) {
        val root = org.json.JSONObject()
        root.put("schema", 1)
        root.put("updated", 1L)
        val array = org.json.JSONArray()
        paths.forEach(array::put)
        root.put("paths", array)
        storeFile().writeText(root.toString(2))
    }

    private fun readStore(): List<String> {
        val file = storeFile()
        if (!file.isFile) return emptyList()
        val array = org.json.JSONObject(file.readText()).getJSONArray("paths")
        return (0 until array.length()).map(array::getString)
    }

    /**
     * Builds a `WorkspaceSession` with a real [ContentConfig] bound to the test's storage
     * roots.
     *
     * The config is injected instead of using the process-wide singleton: the singleton
     * would keep the first test's temporary folders forever, and every later test would
     * then read and write the wrong prefs and JSON mirror.
     */
    private fun session(): WorkspaceSession =
        WorkspaceSession(context, ContentConfig.getInstance(context))

    private fun waitForTree(
        session: WorkspaceSession,
        workspace: com.rvdjv.pawnmc.user_interface.editor.workspace.Workspace
    ): List<WorkspaceNode> {
        repeat(200) {
            if (workspace.tree.isNotEmpty()) return workspace.tree
            Thread.sleep(10)
        }
        session.refreshTree(workspace)
        repeat(200) {
            if (workspace.tree.isNotEmpty()) return workspace.tree
            Thread.sleep(10)
        }
        return workspace.tree
    }
}

/**
 * Context used by the restore tests: files dir, app-scoped external dir, cache.
 *
 * It also answers `getSharedPreferences`, so `ContentConfig` can be constructed on the
 * JVM (it will write its JSON mirror into the temp Documents tree).
 */
private class RestoreContext(
    private val files: File,
    private val externalFiles: File,
    private val cache: File
) : ContextWrapper(null) {
    override fun getFilesDir(): File = files
    override fun getExternalFilesDir(type: String?): File? = externalFiles
    override fun getCacheDir(): File = cache
    override fun getExternalCacheDir(): File? = File(externalFiles, "cache")
    override fun getSharedPreferences(name: String, mode: Int): SharedPreferences =
        SharedPreferencesProxy.forName(name)
}

/**
 * One in-memory `SharedPreferences` shared by every context that asks for the same name,
 * which is how the platform behaves within a process.
 */
private object SharedPreferencesProxy {
    private val stores = mutableMapOf<String, SharedPreferences>()

    fun forName(name: String): SharedPreferences = stores.getOrPut(name) { create() }

    fun reset() = stores.clear()

    private fun create(): SharedPreferences {
        val backing = MapPreferences()
        return Proxy.newProxyInstance(
            SharedPreferences::class.java.classLoader,
            arrayOf(SharedPreferences::class.java)
        ) { proxy, method, args ->
            when (method.name) {
                "equals" -> proxy === args?.firstOrNull()
                "hashCode" -> System.identityHashCode(backing)
                "toString" -> "MapPreferences"
                else -> method.invoke(backing, *(args ?: emptyArray()))
            }
        } as SharedPreferences
    }
}

private class MapPreferences : SharedPreferences {
    private val values = mutableMapOf<String, Any?>()

    fun raw(key: String): Any? = values[key]

    override fun getAll(): MutableMap<String, *> = HashMap(values)
    override fun getString(key: String, defValue: String?): String? = values[key] as? String ?: defValue
    override fun getStringSet(key: String, defValues: MutableSet<String>?): MutableSet<String>? {
        @Suppress("UNCHECKED_CAST")
        return values[key] as? MutableSet<String> ?: defValues
    }
    override fun getInt(key: String, defValue: Int): Int = values[key] as? Int ?: defValue
    override fun getLong(key: String, defValue: Long): Long = values[key] as? Long ?: defValue
    override fun getFloat(key: String, defValue: Float): Float = values[key] as? Float ?: defValue
    override fun getBoolean(key: String, defValue: Boolean): Boolean = values[key] as? Boolean ?: defValue
    override fun contains(key: String): Boolean = values.containsKey(key)
    override fun edit(): SharedPreferences.Editor = Editor()
    override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit

    private inner class Editor : SharedPreferences.Editor {
        private val pending = linkedMapOf<String, Any?>()
        private val removals = mutableSetOf<String>()
        override fun putString(key: String, value: String?) = apply { pending[key] = value }
        override fun putStringSet(key: String, values: MutableSet<String>?) = apply { pending[key] = values }
        override fun putInt(key: String, value: Int) = apply { pending[key] = value }
        override fun putLong(key: String, value: Long) = apply { pending[key] = value }
        override fun putFloat(key: String, value: Float) = apply { pending[key] = value }
        override fun putBoolean(key: String, value: Boolean) = apply { pending[key] = value }
        override fun remove(key: String) = apply { removals += key }
        override fun clear() = apply { removals += values.keys }
        override fun commit(): Boolean = apply().let { true }
        override fun apply() {
            removals.forEach(values::remove)
            values.putAll(pending)
        }
    }
}


