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

    @Test
    fun `finds pawno include next to gamemodes source`() {
        val root = gamemodesProject("pawno-include")
        val gm = File(root, "Gamemodes")
        val pawnoInc = File(gm, "pawno/include")
        pawnoInc.mkdirs()
        File(gm, "main.pwn").writeText("main() { return 0; }\n")

        val result = Compiler.discoverRelevantIncludePaths(File(gm, "main.pwn").absolutePath)

        assertEquals(1, result.size)
        assertTrue(result[0].trimEnd('/').endsWith("Gamemodes/pawno/include"))
        root.deleteRecursively()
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
    fun `falls back to projectRoot include when no conventional folder exists`() {
        val root = gamemodesProject("no-include")
        val gm = File(root, "Gamemodes")
        File(gm, "main.pwn").writeText("main() { return 0; }\n")

        val result = Compiler.discoverRelevantIncludePaths(File(gm, "main.pwn").absolutePath)

        assertEquals(1, result.size)
        assertTrue(result[0].trimEnd('/').endsWith("include"))
        root.deleteRecursively()
    }

    @Test
    fun `source outside gamemodes uses sourceDir as project root`() {
        val root = project("flat-source")
        root.mkdirs()
        val inc = File(root, "include")
        inc.mkdirs()
        File(root, "main.pwn").writeText("main() { return 0; }\n")

        val result = Compiler.discoverRelevantIncludePaths(File(root, "main.pwn").absolutePath)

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
    fun `compiler in pawno folder looks one level up for include`() {
        val root = gamemodesProject("compiler-in-pawno")
        val gm = File(root, "Gamemodes")
        val pawno = File(gm, "pawno")
        pawno.mkdirs()
        val includeUp = File(gm, "include")
        includeUp.mkdirs()
        File(gm, "main.pwn").writeText("main() { return 0; }\n")

        val result = Compiler.discoverRelevantIncludePaths(File(gm, "main.pwn").absolutePath)

        // candidateRoots includes gm (sourceDir), root (projectRoot), and gm's parent (root).
        // pawno/include is checked under gm first (candidateRoots order: projectRoot=root, sourceDir=gm).
        // Wait: sourceDir=gm (name "Gamemodes"), so projectRoot = root.
        // candidateRoots = {root, gm, root.parent}. pawno/include under gm should match first variant.
        assertEquals(1, result.size)
        assertTrue(result[0].trimEnd('/').endsWith("Gamemodes/pawno/include"))
        root.deleteRecursively()
    }

    @Test
    fun `missing source file returns empty list`() {
        val missing = File(System.getProperty("java.io.tmpdir"), "detection-missing-${System.nanoTime()}/nowhere.pwn")
        val result = Compiler.discoverRelevantIncludePaths(missing.absolutePath)
        assertEquals(0, result.size)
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
