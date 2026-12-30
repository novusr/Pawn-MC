package com.rvdjv.pawnmc.user_interface.editor.workspace

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Tests for [SourceStaging]: the leftover marker helpers and the write-back resolution
 * that lets Save reach the original file of an old cache copy.
 */
class SourceStagingTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun `a plain folder is not reported as a staged project`() {
        val root = temporaryFolder.newFolder("user_project")

        assertFalse(SourceStaging.isStagedProject(root))
        assertNull(SourceStaging.originalRootOf(root))
        assertNull(SourceStaging.stagedRootOf(File(root, "gamemodes/main.pwn")))
    }

    @Test
    fun `a marker folder reports its original root`() {
        val root = temporaryFolder.newFolder("copy")
        val original = temporaryFolder.newFolder("original")
        File(root, SourceStaging.STAGED_MARKER).writeText(
            "${SourceStaging.ORIGINAL_ROOT_KEY}${original.absolutePath}\n"
        )

        assertTrue(SourceStaging.isStagedProject(root))
        assertEquals(original.absolutePath, SourceStaging.originalRootOf(root)?.absolutePath)
    }

    @Test
    fun `a file inside a staged copy resolves back to the original file`() {
        val original = temporaryFolder.newFolder("original")
        File(original, "gamemodes").mkdirs()
        File(original, "gamemodes/main.pwn").writeText("main() {}")

        val copy = temporaryFolder.newFolder("cache", "open", "project-1")
        File(copy, "gamemodes").mkdirs()
        val copied = File(copy, "gamemodes/main.pwn").apply { writeText("main() {}") }
        File(copy, SourceStaging.STAGED_MARKER).writeText(
            "${SourceStaging.ORIGINAL_ROOT_KEY}${original.absolutePath}\n"
        )

        assertEquals(
            File(original, "gamemodes/main.pwn").canonicalPath,
            SourceStaging.originalFileFor(copied)?.canonicalPath
        )
        assertTrue(SourceStaging.isStagedCopy(copied))
    }

    @Test
    fun `a plain file is not a staged copy and has no write-back target`() {
        val root = temporaryFolder.newFolder("plain")
        val file = File(root, "main.pwn").apply { writeText("main() {}") }

        assertNull(SourceStaging.originalFileFor(file))
        assertFalse(SourceStaging.isStagedCopy(file))
    }
}
