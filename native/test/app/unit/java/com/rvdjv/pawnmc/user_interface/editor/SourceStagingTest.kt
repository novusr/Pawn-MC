package com.rvdjv.pawnmc.user_interface.editor.workspace

import com.rvdjv.pawnmc.apps_data.data_compiler.Compiler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Tests for [SourceStaging]: which folder is copied for a document that has no local
 * path, and that the copy keeps the layout the compiler's discovery relies on.
 */
class SourceStagingTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    /** `Download/user_project/gamemodes/main.pwn` next to `pawno/include` and `utils.pwn`. */
    private fun userProject(): File {
        val root = temporaryFolder.newFolder("Download", "user_project")
        File(root, "gamemodes").mkdirs()
        File(root, "pawno/include/a_samp.inc").apply {
            parentFile?.mkdirs()
            writeText("native Float:GetTickCount();\n")
        }
        File(root, "gamemodes/main.pwn").writeText(
            "#include <a_samp>\n#include \"utils\"\nmain() { return 0; }\n"
        )
        File(root, "gamemodes/utils.pwn").writeText("Utils() { return 1; }\n")
        return root
    }

    @Test
    fun `the project root that owns pawno include is staged`() {
        val root = userProject()
        val document = File(root, "gamemodes/main.pwn")

        val projectRoot = SourceStaging.findProjectRoot(document)

        assertEquals(root.absolutePath, projectRoot?.absolutePath)
        root.deleteRecursively()
    }

    @Test
    fun `a gamemodes folder that holds its own includes is the project root`() {
        val root = userProject()
        File(root, "gamemodes/include").mkdirs()

        val projectRoot = SourceStaging.findProjectRoot(File(root, "gamemodes/main.pwn"))

        assertEquals(File(root, "gamemodes").absolutePath, projectRoot?.absolutePath)
        root.deleteRecursively()
    }

    @Test
    fun `a staged project keeps the sibling sources and the include tree`() {
        val root = userProject()
        val staging = temporaryFolder.newFolder("cache", "open")

        val staged = SourceStaging.stageProject(
            projectRoot = root,
            documentName = "main.pwn",
            stagingRoot = staging
        )

        // The entry point, the utils it includes and the include tree all travelled.
        assertTrue(staged != null && staged.name == "main.pwn")
        val stagedRoot = staged!!.parentFile!!.parentFile!!
        assertTrue(File(stagedRoot, "gamemodes/utils.pwn").isFile)
        assertTrue(File(stagedRoot, "pawno/include").isDirectory)
        assertTrue(SourceStaging.isStagedProject(stagedRoot))
        assertEquals(root.absolutePath, SourceStaging.originalRootOf(stagedRoot)?.absolutePath)

        // Discovery runs on the copy exactly like it runs on the original: the resolved
        // folder is the copy's own `pawno/include`, which is the same relative location
        // the original project uses. The absolute paths differ by design (copy vs
        // original root), so the comparison is on the tail, not the whole path.
        val includePaths = Compiler.discoverRelevantIncludePaths(staged.absolutePath)
        val originalPaths = Compiler.discoverRelevantIncludePaths(File(root, "gamemodes/main.pwn").absolutePath)
        assertEquals(1, includePaths.size)
        assertEquals(1, originalPaths.size)
        assertTrue(includePaths[0].trimEnd('/').endsWith("pawno/include"))
        assertTrue(originalPaths[0].trimEnd('/').endsWith("pawno/include"))
        assertTrue(includePaths[0].startsWith(stagedRoot.absolutePath.replace('\\', '/')))
        assertTrue(originalPaths[0].startsWith(root.absolutePath.replace('\\', '/')))
        root.deleteRecursively()
    }

    @Test
    fun `a plain folder is not reported as a staged project`() {
        val root = userProject()

        assertFalse(SourceStaging.isStagedProject(root))
        assertNull(SourceStaging.originalRootOf(root))
        root.deleteRecursively()
    }
}
