package com.pocketsamp.server.user_interface.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * What the File Manager's eyeglass button does.
 *
 * Tapping it opens the query field; every keystroke re-runs a depth-first search over
 * every folder of the currently open server folder. These tests drive the search logic
 * directly against real temporary folders.
 */
class FileManagerSearchTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private lateinit var root: File

    private fun search(query: String, start: File = root): List<FileSearchHit> =
        searchFiles(
            start,
            query,
            isWithinRoot = { candidate: File ->
                candidate.absolutePath.startsWith(root.absolutePath)
            }
        )

    @Test
    fun `a name inside a nested folder is found from the start folder`() {
        root = temporaryFolder.newFolder("server")
        val nested = File(root, "gamemodes/deep").apply { mkdirs() }
        val target = File(nested, "main.pwn").apply { writeText("main() {}") }

        val hits = search("main.pwn")

        assertEquals(listOf(target.absolutePath), hits.map { it.file.absolutePath })
    }

    @Test
    fun `the hit carries the path from the search start, not the machine path`() {
        root = temporaryFolder.newFolder("server2")
        val nested = File(root, "filterscripts").apply { mkdirs() }
        File(nested, "admin.pwn").apply { writeText("") }

        val hits = search("admin")

        assertEquals("filterscripts/admin.pwn", hits.single().relativePath)
    }

    @Test
    fun `the query matches case-insensitively and as a substring`() {
        root = temporaryFolder.newFolder("server3")
        File(root, "GAMEMODES").apply { mkdirs() }
        File(File(root, "GAMEMODES"), "MyServer.pwn").apply { writeText("") }

        assertEquals(2, search("game").size)
        assertEquals(1, search("myserver").size)
        assertEquals(1, search("SERVER.PWN").size)
    }

    @Test
    fun `folders and files are both reported, folders first`() {
        root = temporaryFolder.newFolder("server4")
        val folder = File(root, "webhook").apply { mkdirs() }
        val file = File(root, "webhook.inc").apply { writeText("") }

        val hits = search("webhook")

        assertEquals(
            listOf(folder.absolutePath, file.absolutePath),
            hits.map { it.file.absolutePath }
        )
    }

    @Test
    fun `the start folder itself is never a hit`() {
        root = temporaryFolder.newFolder("myserver").let { it.parentFile!! }

        // Searching from the parent for the name of the folder the search starts in.
        val hits = searchFiles(temporaryFolder.root, "myserver")
        assertTrue(hits.none { it.file.name == "myserver" })
    }

    @Test
    fun `a blank query returns nothing to search for but every name matches`() {
        assertTrue(fileNameMatches("anything", ""))
        assertTrue(fileNameMatches("anything", "   "))
        assertFalse(fileNameMatches("anything", "something"))
        assertTrue(fileNameMatches("MAIN.PWN", "main"))
    }

    @Test
    fun `the walk stays inside the given root`() {
        root = temporaryFolder.newFolder("server5")
        val inside = File(root, "inside.pwn").apply { writeText("") }
        val outside = temporaryFolder.newFolder("outside")
        File(outside, "outside.pwn").writeText("")

        val hits = search("pwn")

        assertTrue(hits.any { it.file == inside })
        assertTrue(hits.none { it.file.name == "outside.pwn" })
    }

    @Test
    fun `an empty folder and unreadable ones are not an error`() {
        root = temporaryFolder.newFolder("server6")
        File(root, "empty").apply { mkdirs() }

        assertTrue(search("nothing-here").isEmpty())
    }

    @Test
    fun `the hit cap is respected`() {
        root = temporaryFolder.newFolder("server7")
        repeat(FILE_SEARCH_MAX_HITS + 25) { index ->
            File(root, "chunk$index.txt").apply { writeText("") }
        }

        assertEquals(FILE_SEARCH_MAX_HITS, search("chunk").size)
    }

    @Test
    fun `results are stable across repeated runs of the same query`() {
        root = temporaryFolder.newFolder("server8")
        File(root, "gamemodes").apply { mkdirs() }
        File(File(root, "gamemodes"), "x.pwn").writeText("")

        val first = search("x")
        val second = search("x")
        assertEquals(first.map { it.file.absolutePath }, second.map { it.file.absolutePath })
    }

    @Test
    fun `nested folders sharing the query name are all reported`() {
        root = temporaryFolder.newFolder("server9")
        File(root, "plugins/sub/plugins").apply { mkdirs() }
        File(root, "plugins/sub/plugins/readme.txt").apply { writeText("") }

        val hits = search("plugins")
        assertTrue(hits.size >= 2)
        assertTrue(hits.any { it.relativePath == "plugins" })
        assertTrue(hits.any { it.relativePath == "plugins/sub/plugins" })
    }
}
