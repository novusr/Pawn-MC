package com.rvdjv.pawnmc.apps_data.data_config

import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * The open-tab and active-tab lists in the settings mirror.
 *
 * After a reinstall the prefs copy of those lists is gone while
 * `Documents/PawnMC/config/content_config.json` is not. Before this was mirrored, a
 * recovered workspace came back as an empty editor: the folder was restored from
 * `workspace.json`, but nothing remembered which files had been open in it.
 */
class WorkspaceTabsMirrorTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private lateinit var documents: File
    private lateinit var filesDir: File

    @Before
    fun setUp() {
        documents = temporaryFolder.newFolder("documents")
        filesDir = temporaryFolder.newFolder("files")
        AppStorage.documentsRootOverride = { documents }
        AppStorage.publicWriteAccessOverride = { true }
    }

    @After
    fun tearDown() {
        AppStorage.documentsRootOverride = null
        AppStorage.publicWriteAccessOverride = null
        // `ContentConfigFile.mirror()` is called directly here, but a JSON mirror left behind
        // would be picked up by a later test that builds the config singleton.
        runCatching { ContentConfig.resetInstanceForTest() }
    }

    @Test
    fun `open and active tabs are written into the mirror`() {
        val prefs = InMemoryPrefs()
        prefs.all[ContentConfig.KEY_WORKSPACE_OPEN_TABS] = "/proj|/proj/main.pwn|/proj/data.pwn"
        prefs.all[ContentConfig.KEY_WORKSPACE_ACTIVE] = "/proj|/proj/data.pwn"
        prefs.all[ContentConfig.KEY_WORKSPACE_FOLDERS] = "/proj"

        ContentConfigFile.mirror(context(), prefs)

        val json = JSONObject(ContentConfigFile.file(context()).readText())
        assertEquals(
            "/proj|/proj/main.pwn|/proj/data.pwn",
            json.getString(ContentConfig.KEY_WORKSPACE_TABS)
        )
        assertEquals(
            "/proj|/proj/data.pwn",
            json.getString(ContentConfig.KEY_WORKSPACE_ACTIVE)
        )
    }

    @Test
    fun `tabs survive a restore into an empty preferences store`() {
        val prefs = InMemoryPrefs()
        prefs.all[ContentConfig.KEY_WORKSPACE_OPEN_TABS] = "/proj|/proj/main.pwn"
        prefs.all[ContentConfig.KEY_WORKSPACE_ACTIVE] = "/proj|/proj/main.pwn"
        ContentConfigFile.mirror(context(), prefs)

        // A reinstall: a brand new prefs store, same Documents tree.
        val afterReinstall = InMemoryPrefs()
        assertTrue(ContentConfigFile.restore(context(), afterReinstall))

        assertEquals(
            "/proj|/proj/main.pwn",
            afterReinstall.all[ContentConfig.KEY_WORKSPACE_TABS]
        )
        assertEquals(
            "/proj|/proj/main.pwn",
            afterReinstall.all[ContentConfig.KEY_WORKSPACE_ACTIVE]
        )
    }

    @Test
    fun `a mirror without tab keys does not invent them`() {
        val json = File(
            File(File(documents, AppStorage.PUBLIC_DIR_NAME), "config"), "content_config.json"
        ).apply { parentFile?.mkdirs() }
        json.writeText("{\"schema\":2,\"workspace_folders\":\"/proj\"}")

        val restored = InMemoryPrefs()
        assertTrue(ContentConfigFile.restore(context(), restored))

        assertFalse(restored.all.containsKey(ContentConfig.KEY_WORKSPACE_TABS))
        assertFalse(restored.all.containsKey(ContentConfig.KEY_WORKSPACE_ACTIVE))
        assertEquals("/proj", restored.all[ContentConfig.KEY_WORKSPACE_FOLDERS])
    }

    @Test
    fun `a tab list with a wrong shape is reset instead of crashing`() {
        val json = File(
            File(File(documents, AppStorage.PUBLIC_DIR_NAME), "config"), "content_config.json"
        ).apply { parentFile?.mkdirs() }
        // Every key the validator knows is valid here; only the two tab lists are the wrong
        // type, so anything that changes is caused by them.
        json.writeText(
            "{" +
                "\"schema\":2," +
                "\"debug_level\":0," +
                "\"optimization_level\":0," +
                "\"ignore_case\":false," +
                "\"explain_output\":true," +
                "\"semicolons\":true," +
                "\"parentheses\":true," +
                "\"app_language_set\":false," +
                "\"forced_compiler_mode\":false," +
                "\"forced_include_path_auto\":false," +
                "\"editor_quote_close\":false," +
                "\"include_paths\":[]," +
                "\"${ContentConfig.KEY_WORKSPACE_TABS}\":42," +
                "\"${ContentConfig.KEY_WORKSPACE_ACTIVE}\":false}"
        )

        assertTrue("the invalid values are reported as corrected", ContentConfigFile.validateAndCorrect(json))

        val corrected = JSONObject(json.readText())
        assertTrue(
            "a non-string tab list is replaced by null so the restore skips it",
            corrected.isNull(ContentConfig.KEY_WORKSPACE_TABS)
        )
        assertTrue(corrected.isNull(ContentConfig.KEY_WORKSPACE_ACTIVE))
    }

    private fun context(): TestFilesContext = TestFilesContext(filesDir)
}

/** Minimal context: the mirror only needs a files dir when Documents is overridden. */
private class TestFilesContext(private val files: File) : android.content.ContextWrapper(null) {
    override fun getFilesDir(): File = files
    override fun getExternalFilesDir(type: String?): File? = null
}

/** In-memory preferences; kept private to this file so the test reads on their own. */
private class InMemoryPrefs : android.content.SharedPreferences {
    val all = linkedMapOf<String, Any?>()
    override fun getAll(): MutableMap<String, *> = all
    override fun getString(key: String, defValue: String?): String? = all[key] as? String ?: defValue
    override fun getStringSet(key: String, defValues: MutableSet<String>?): MutableSet<String>? {
        @Suppress("UNCHECKED_CAST")
        return all[key] as? MutableSet<String> ?: defValues
    }
    override fun getInt(key: String, defValue: Int): Int = all[key] as? Int ?: defValue
    override fun getLong(key: String, defValue: Long): Long = all[key] as? Long ?: defValue
    override fun getFloat(key: String, defValue: Float): Float = all[key] as? Float ?: defValue
    override fun getBoolean(key: String, defValue: Boolean): Boolean = all[key] as? Boolean ?: defValue
    override fun contains(key: String): Boolean = all.containsKey(key)
    override fun edit(): android.content.SharedPreferences.Editor = Editor()
    override fun registerOnSharedPreferenceChangeListener(l: android.content.SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    override fun unregisterOnSharedPreferenceChangeListener(l: android.content.SharedPreferences.OnSharedPreferenceChangeListener?) = Unit

    private inner class Editor : android.content.SharedPreferences.Editor {
        private val pending = linkedMapOf<String, Any?>()
        private val removals = mutableSetOf<String>()
        override fun putString(key: String, value: String?) = apply { pending[key] = value }
        override fun putStringSet(key: String, values: MutableSet<String>?) = apply { pending[key] = values }
        override fun putInt(key: String, value: Int) = apply { pending[key] = value }
        override fun putLong(key: String, value: Long) = apply { pending[key] = value }
        override fun putFloat(key: String, value: Float) = apply { pending[key] = value }
        override fun putBoolean(key: String, value: Boolean) = apply { pending[key] = value }
        override fun remove(key: String) = apply { removals += key }
        override fun clear() = apply { removals += all.keys }
        override fun commit(): Boolean = apply().let { true }
        override fun apply() {
            removals.forEach(all::remove)
            all.putAll(pending)
        }
    }
}
