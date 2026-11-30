package com.rvdjv.pawnmc.user_interface.editor

import com.rvdjv.pawnmc.user_interface.editor.xedapi.EditorViewModel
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

    /** Main dispatcher for this test; see [setUp] for why it is an instance. */
    private val testDispatcher = kotlinx.coroutines.test.TestCoroutineDispatcher()

    private lateinit var viewModel: EditorViewModel

    @Before
    fun setUp() {
        // `setMain` is an extension on the *dispatcher instance* from kotlinx-coroutines-test,
        // not on the `Dispatchers` object - the alias `Dispatchers.setMain` targets the
        // `Dispatchers` singleton's receiver type and does not apply here. `TestCoroutineDispatcher`
        // executes queued work eagerly, which is what the synchronous assertions below need.
        testDispatcher.setMain()
        viewModel = EditorViewModel("")
    }

    @After
    fun tearDown() {
        runCatching { testDispatcher.resetMain() }
        runCatching { com.rvdjv.pawnmc.apps_data.data_config.ContentConfig.resetInstanceForTest() }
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
        viewModel.attachFile(file.absolutePath)
        viewModel.closeDocument(file)
        assertFalse("the closed buffer is hidden", viewModel.showsStandaloneFile)

        // A new "open this file" announcement must bring it back; otherwise a closed tab
        // could never be reopened from the main screen.
        viewModel.attachFile(file.absolutePath, "reopen.pwn")

        assertTrue(
            "reopening has to win over the closed marker",
            viewModel.showsStandaloneFile
        )
    }

    @Test
    fun `a name-only announcement does not reopen a closed tab`() {
        val file = tempFolder.newFile("renamed.pwn").apply { writeText("main() {}") }
        viewModel.attachFile(file.absolutePath)
        viewModel.closeDocument(file)

        // `attachFile(path, name)` for the path already on screen is a pure rename; it does
        // not re-announce, so the tab the user closed stays closed.
        viewModel.attachFile(file.absolutePath, "other.pwn")

        assertFalse(viewModel.showsStandaloneFile)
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
