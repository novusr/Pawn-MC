package com.rvdjv.pawnmc.user_interface.editor

import androidx.lifecycle.ViewModelStore
import com.rvdjv.pawnmc.apps_data.data_config.AppStorage
import com.rvdjv.pawnmc.user_interface.editor.xedapi.EditorViewModel
import kotlinx.coroutines.Dispatchers as CoroutineDispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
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
 * What the editor does with a tab the user closes, and with a file the host announces.
 *
 * Two reported behaviours are covered here:
 *
 *  - a closed tab left the file on the canvas ("seolah menolak tertutup"), because the
 *    editor kept rendering it as the standalone buffer;
 *  - every back press threw the user back into the editor, because the host re-announced
 *    the current file each time it came back.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class EditorClosedTabTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var viewModel: EditorViewModel
    private val viewModelStore = ViewModelStore()

    @Before
    fun setUp() {
        // `setMain` is an extension on the `Dispatchers` *object*, so the receiver has to be
        // that exact static type; importing the extension without the alias made the
        // compiler try to resolve `setMain(dispatcher)` as a member and report "No value
        // passed for parameter 'dispatcher'". The alias is what EditorTest uses as well.
        CoroutineDispatchers.setMain(CoroutineDispatchers.Unconfined)
        AppStorage.sharedStorageRootOverride = { tempFolder.root }
        viewModel = EditorViewModel("")
        viewModelStore.put("editor", viewModel)
        viewModelStore.put("workspace", viewModel.workspace)
    }

    @After
    fun tearDown() {
        viewModelStore.clear()
        runCatching { CoroutineDispatchers.resetMain() }
        runCatching { com.rvdjv.pawnmc.apps_data.data_config.ContentConfig.resetInstanceForTest() }
        AppStorage.sharedStorageRootOverride = null
    }

    @Test
    fun `a closed document stops being the standalone buffer`() {
        val file = tempFolder.newFile("closed.pwn").apply { writeText("main() {}") }
        viewModel.attachFile(file.absolutePath)

        assertTrue(
            "with no workspace owning it, the file is rendered standalone",
            viewModel.showsStandaloneFile
        )

        viewModel.closeDocument(file)

        assertFalse(
            "after the tab is closed the canvas must not render the file again",
            viewModel.showsStandaloneFile
        )
    }

    @Test
    fun `reopening the same file after closing it shows it again`() {
        val file = tempFolder.newFile("reopen.pwn").apply { writeText("main() {}") }
        walkToLoaded(file)
        assertTrue("baseline: the file is shown", viewModel.showsStandaloneFile)

        viewModel.closeDocument(file)
        assertFalse("the close hides it", viewModel.showsStandaloneFile)

        // A fresh announcement clears the close marker. This is the bug report: before the
        // fix the marker survived because the path was already loaded, so the file the user
        // had closed could never be reopened.
        viewModel.attachFile(file.absolutePath, "reopen.pwn", reopen = true)

        assertTrue("reopening has to win over the closed marker", viewModel.showsStandaloneFile)
    }

    /**
     * Puts [file] on screen the way the host does, and waits for the load to land.
     *
     * `attachFile` starts an asynchronous read; the marker logic is about the path, but a
     * test that raced the read would intermittently observe the pre-load state.
     */
    private fun walkToLoaded(file: File) {
        viewModel.attachFile(file.absolutePath)
        repeat(200) {
            if (!viewModel.isLoading) return
            Thread.sleep(5)
        }
    }

    @Test
    fun `a name-only announcement does not reopen a closed tab`() {
        val file = tempFolder.newFile("renamed.pwn").apply { writeText("main() {}") }
        viewModel.attachFile(file.absolutePath)
        viewModel.closeDocument(file)

        // `attachFile(path, name)` for the path already on screen is a pure rename; it does
        // not re-announce, so the tab the user closed stays closed.
        viewModel.attachFile(file.absolutePath, "other.pwn", reopen = false)

        assertFalse("a rename must not revive a closed tab", viewModel.showsStandaloneFile)
    }

    @Test
    fun `closing a document from a workspace removes its tab and keeps the others`() {
        val session = viewModel.workspace
        val root = tempFolder.newFolder("project")
        val first = File(root, "first.pwn").apply { writeText("first() {}") }
        val second = File(root, "second.pwn").apply { writeText("second() {}") }
        session.openWorkspace(root)
        session.openFile(first, session.activeWorkspace)
        session.openFile(second, session.activeWorkspace)

        val workspace = session.activeWorkspace!!
        assertEquals(2, workspace.documents.size)

        viewModel.closeDocument(second)

        assertEquals(
            "only the closed tab is gone",
            listOf(first.absolutePath),
            workspace.documents.map { it.file.absolutePath }
        )
        assertEquals(
            "the remaining tab becomes active so the canvas is never left blank",
            first.absolutePath,
            workspace.activePath
        )
    }

    @Test
    fun `closing every tab one by one leaves no document behind`() {
        val session = viewModel.workspace
        val root = tempFolder.newFolder("empty-after-close")
        val files = listOf("a.pwn", "b.pwn", "c.pwn").map { name ->
            File(root, name).apply { writeText("stock $name() {}") }
        }
        session.openWorkspace(root)
        files.forEach { session.openFile(it, session.activeWorkspace) }

        val workspace = session.activeWorkspace!!
        files.forEach { viewModel.closeDocument(it) }

        assertTrue("no tab may survive its close", workspace.documents.isEmpty())
        assertEquals(null, workspace.activePath)
        assertTrue(
            "the workspace folder itself stays open, only its editors are closed",
            session.isWorkspaceOpen
        )
    }

    @Test
    fun `closing a file that is not open does nothing`() {
        val session = viewModel.workspace
        val root = tempFolder.newFolder("untouched")
        val kept = File(root, "kept.pwn").apply { writeText("kept() {}") }
        val neverOpened = File(root, "never.pwn").apply { writeText("never() {}") }
        session.openWorkspace(root)
        session.openFile(kept, session.activeWorkspace)

        viewModel.closeDocument(neverOpened)

        val workspace = session.activeWorkspace!!
        assertEquals(listOf(kept.absolutePath), workspace.documents.map { it.file.absolutePath })
        assertEquals(kept.absolutePath, workspace.activePath)
    }

    @Test
    fun `the standalone buffer is only hidden while it is the closed path`() {
        val closed = tempFolder.newFile("closed-only.pwn").apply { writeText("closed() {}") }
        val other = tempFolder.newFile("other.pwn").apply { writeText("other() {}") }

        viewModel.attachFile(closed.absolutePath)
        viewModel.closeDocument(closed)
        assertFalse(viewModel.showsStandaloneFile)

        // A different file is unaffected by the closed marker of the first one.
        viewModel.attachFile(other.absolutePath)
        assertTrue(viewModel.showsStandaloneFile)
    }

    @Test
    fun `document names in tabs come from the display name, not the staging path`() {
        val session = viewModel.workspace
        val root = tempFolder.newFolder("naming")
        val staged = File(root, "pawnmc-open-249.pwn").apply { writeText("main() {}") }
        session.openWorkspace(root)

        // The host hands the document's real name together with the staged copy.
        session.openFile(staged, session.activeWorkspace, displayName = "gamemode.pwn")

        val document = session.activeDocument
        assertEquals("gamemode.pwn", document?.name)
        assertEquals(
            "the tab identity still follows the real path on disk",
            staged.absolutePath,
            document?.file?.absolutePath
        )
    }
}
