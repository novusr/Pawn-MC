package com.rvdjv.pawnmc.apps_data.data_compiler

import com.rvdjv.pawnmc.apps_data.data_config.ContentConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Tests for [Detection.discoverRelevantIncludePaths] (exposed via [Compiler.discoverRelevantIncludePaths]).
 *
 * The automatic include-path discovery picks the first existing conventional include
 * folder next to the opened source, normalizes it, and skips paths already known to
 * the config. Every test builds its own temporary project tree and asserts the
 * resolved include path without ever invoking the native compiler.
 */
class DetectionTest {

    private fun project(name: String): File =
        File(System.getProperty("java.io.tmpdir"), "detection-$name-${System.nanoTime()}")

    private fun gamemodesProject(name: String): File {
        val root = project(name)
        val gm = File(root, "Gamemodes")
        gm.mkdirs()
        return root
    }

    /**
     * `Download/user_project/gamemodes/main.pwn` with the include tree the compiler is
     * supposed to find at the project root.
     */
    private fun userProject(name: String): File {
        val root = project(name)
        File(root, "gamemodes").mkdirs()
        File(root, "pawno/include").mkdirs()
        File(root, "gamemodes/main.pwn").writeText("#include <a_samp>\nmain() { return 0; }\n")
        File(root, "gamemodes/utils.pwn").writeText("Utils() { return 1; }\n")
        return root
    }

    @Test
    fun `finds pawno include at the project root of a gamemodes source`() {
        val root = userProject("pawno-root")

        val result = Compiler.discoverRelevantIncludePaths(File(root, "gamemodes/main.pwn").absolutePath)

        assertEquals(1, result.size)
        assertTrue(result[0].trimEnd('/').endsWith("pawno/include"))
        root.deleteRecursively()
    }

    @Test
    fun `a staged copy finds its own pawno include`() {
        // A project copy keeps the original layout below `cache/open/<project>-<nano>/`,
        // so discovery has to answer exactly like it does on the real folder.
        val source = userProject("staged-copy")
        val staging = File(project("staging"), "user_project-${System.nanoTime()}")
        source.copyRecursively(staging, overwrite = true)

        val result = Compiler.discoverRelevantIncludePaths(File(staging, "gamemodes/main.pwn").absolutePath)

        assertEquals(1, result.size)
        assertTrue(result[0].trimEnd('/').endsWith("pawno/include"))
        source.deleteRecursively()
        staging.deleteRecursively()
    }

    @Test
    fun `finds qawno include next to gamemodes source`() {
        val root = gamemodesProject("qawno-include")
        val gm = File(root, "Gamemodes")
        val qawnoInc = File(gm, "qawno/include")
        qawnoInc.mkdirs()
        File(gm, "main.pwn").writeText("main() { return 0; }\n")

        val result = Compiler.discoverRelevantIncludePaths(File(gm, "main.pwn").absolutePath)

        assertEquals(1, result.size)
        assertTrue(result[0].trimEnd('/').endsWith("Gamemodes/qawno/include"))
        root.deleteRecursively()
    }

    @Test
    fun `finds includes folder next to gamemodes source`() {
        val root = gamemodesProject("includes-folder")
        val gm = File(root, "Gamemodes")
        val includes = File(gm, "includes")
        includes.mkdirs()
        File(gm, "main.pwn").writeText("main() { return 0; }\n")

        val result = Compiler.discoverRelevantIncludePaths(File(gm, "main.pwn").absolutePath)

        assertEquals(1, result.size)
        assertTrue(result[0].trimEnd('/').endsWith("Gamemodes/includes"))
        root.deleteRecursively()
    }

    @Test
    fun `returns nothing when no conventional include folder exists`() {
        val root = gamemodesProject("no-include")
        val gm = File(root, "Gamemodes")
        File(gm, "main.pwn").writeText("main() { return 0; }\n")

        val result = Compiler.discoverRelevantIncludePaths(File(gm, "main.pwn").absolutePath)

        // No `include/`, no `pawno/include/`, nothing conventional: the old code answered
        // `projectRoot/include` even though it did not exist, and the caller created it.
        assertTrue(result.isEmpty())
        assertFalse(File(root, "include").exists())
        root.deleteRecursively()
    }

    @Test
    fun `source outside gamemodes uses sourceDir as project root`() {
        val root = project("flat-source")
        root.mkdirs()
        val inc = File(root, "include")
        inc.mkdirs()
        File(inc, "a_samp.inc").writeText("native GetTickCount();\n")
        File(root, "main.pwn").writeText("main() { return 0; }\n")

        val result = Compiler.discoverRelevantIncludePaths(File(root, "main.pwn").absolutePath)

        // Only real folders are reported: `include/` sits right next to the source, so it
        // is found through `sourceDir` even though there is no `gamemodes/` at all.
        assertEquals(1, result.size)
        assertTrue(result[0].trimEnd('/').endsWith("include"))
        root.deleteRecursively()
    }

    @Test
    fun `returns empty when path is already known`() {
        val root = gamemodesProject("known-path")
        val gm = File(root, "Gamemodes")
        val pawnoInc = File(gm, "pawno/include")
        pawnoInc.mkdirs()
        File(gm, "main.pwn").writeText("main() { return 0; }\n")

        val known = listOf(File(gm, "pawno/include").absolutePath)
        val result = Compiler.discoverRelevantIncludePaths(File(gm, "main.pwn").absolutePath, known)

        assertEquals(0, result.size)
        root.deleteRecursively()
    }

    @Test
    fun `include next to the gamemodes source is found`() {
        val root = gamemodesProject("compiler-in-pawno")
        val gm = File(root, "Gamemodes")
        val pawno = File(gm, "pawno")
        pawno.mkdirs()
        val includeUp = File(gm, "include")
        includeUp.mkdirs()
        File(includeUp, "a_samp.inc").writeText("native GetTickCount();\n")
        File(gm, "main.pwn").writeText("main() { return 0; }\n")

        val result = Compiler.discoverRelevantIncludePaths(File(gm, "main.pwn").absolutePath)

        // There is no `pawno/include` here, only `Gamemodes/include`, so that real folder is
        // the one reported - it is never invented, and nothing is created on disk.
        assertEquals(1, result.size)
        assertTrue(result[0].trimEnd('/').endsWith("Gamemodes/include"))
        root.deleteRecursively()
    }

    @Test
    fun `missing source file returns empty list`() {
        val missing = File(System.getProperty("java.io.tmpdir"), "detection-missing-${System.nanoTime()}/nowhere.pwn")
        val result = Compiler.discoverRelevantIncludePaths(missing.absolutePath)
        // Only folders that really exist are reported, so a missing source answers with
        // nothing instead of a made-up `include/` next to it.
        assertTrue(result.isEmpty())
        assertFalse(File(missing.parentFile, "include").exists())
    }

    @Test
    fun `normalizes backslashes to forward slashes`() {
        val root = gamemodesProject("normalize")
        val gm = File(root, "Gamemodes")
        val includes = File(gm, "includes")
        includes.mkdirs()
        File(gm, "main.pwn").writeText("main() { return 0; }\n")

        val result = Compiler.discoverRelevantIncludePaths(File(gm, "main.pwn").absolutePath)

        assertFalse(result[0].contains("\\"))
        root.deleteRecursively()
    }
}
