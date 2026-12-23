package com.rvdjv.pawnmc.apps_data.data_compiler

import com.rvdjv.pawnmc.apps_data.data_config.ContentConfig
import com.rvdjv.pawnmc.user_interface.main.MainViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SuccessTest {
    @Test
    fun `testing success build`() {
        val output = """
            Exit code: 0
            source.pawn(10) : warning 217: "foo" is assigned a value but never used
        """.trimIndent()

        assertEquals(0, Compiler.extractErrorCount(output))
        assertFalse(Compiler.shouldRetryWithAlternative(output, 5))
    }

    @Test
    fun `address of detection only reacts to the older compiler`() {
        val output = "error 017: undefined symbol __addressof"
        assertTrue(Compiler.shouldRecoverAddressOf(output))
        assertFalse(Compiler.shouldRecoverAddressOf("undefined symbol _addressof"))
    }

    @Test
    fun `returns the other compiler version`() {
        assertEquals(ContentConfig.CompilerVersion.V31011, ContentConfig.CompilerVersion.V3107.other())
        assertEquals(ContentConfig.CompilerVersion.V3107, ContentConfig.CompilerVersion.V31011.other())
    }

    @Test
    fun `forced compiler keeps the configured version instead of detection or alternative`() {
        assertEquals(
            ContentConfig.CompilerVersion.V31011,
            Compiler.compilerVersionForMode(
                forcedMode = true,
                selectedVersion = ContentConfig.CompilerVersion.V31011,
                detectedVersion = ContentConfig.CompilerVersion.V3107
            )
        )
        // Auto mode keeps the stored selection when nothing was detected; it must
        // never drag a stored 3.10.11 back to the default 3.10.7.
        assertEquals(
            ContentConfig.CompilerVersion.V31011,
            Compiler.compilerVersionForMode(
                forcedMode = false,
                selectedVersion = ContentConfig.CompilerVersion.V31011,
                detectedVersion = null
            )
        )
    }

    @Test
    fun `matches detected compiler metadata by product version and size`() {
        assertTrue(ContentConfig.CompilerVersion.V31011.matchesDetected(ContentConfig.STR_V31011, 19_000L, null))
        assertTrue(ContentConfig.CompilerVersion.V31011.matchesDetected(null, null, "9044b9ef65658c79851b4e2e249e5c75"))
        assertTrue(ContentConfig.CompilerVersion.V3107.matchesDetected(null, 28_000L, "a48e04d28e8cb77e0361ecb4dced2501"))
        assertEquals(
            ContentConfig.CompilerVersion.V31011,
            ContentConfig.CompilerVersion.V3107.nearestSupportedEquivalent(null, 18_944L, null)
        )
        assertEquals(
            ContentConfig.CompilerVersion.V3107,
            ContentConfig.CompilerVersion.V31011.nearestSupportedEquivalent(null, 28_672L, null)
        )
    }

    @Test
    fun `detects product version and hashes a nearby pawncc exe`() {
        val root = File(System.getProperty("java.io.tmpdir"), "pawnmc-compiler-detection-${System.nanoTime()}")
        val pawnoDir = File(root, "pawno")
        val compilerFile = File(pawnoDir, "pawncc.exe")
        val sourceFile = File(root, "Server.pwn")
        val compilerBytes = ByteArray(18_944)
        ContentConfig.STR_V31011.toByteArray(Charsets.UTF_16LE).copyInto(compilerBytes)

        pawnoDir.mkdirs()
        compilerFile.writeBytes(compilerBytes)
        sourceFile.writeText("main() {}\n")

        try {
            val detected = Compiler.detectNearbyCompiler(sourceFile.absolutePath)
            val expectedMd5 = java.security.MessageDigest.getInstance("MD5")
                .digest(compilerBytes)
                .joinToString("") { "%02x".format(it) }

            assertEquals(ContentConfig.CompilerVersion.V31011, detected?.version)
            assertEquals(ContentConfig.STR_V31011, detected?.productVersion)
            assertEquals(compilerFile.absolutePath, detected?.filePath)
            assertEquals(expectedMd5, detected?.md5)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `build options include optimization level`() {
        val options = ContentConfig.buildOptionsFor(
            optimizationLevel = ContentConfig.OptimizationLevel.O2,
            mandatorySemicolons = true,
            mandatoryParentheses = true,
            customFlags = "-v=0",
            compilerVersion = ContentConfig.CompilerVersion.V31011
        )

        /*
         * 3.10.11 honours -O2. The assertion used to expect -O=0, which is the value
         * buildOptionsFor downgrades to for 3.10.7; the test asked for V31011, so the
         * old expectation contradicted the version it configured.
         */
        assertTrue(options.contains("-O=2"))
        assertTrue(options.contains("-v=0"))
        assertTrue(options.contains("-;+"))
    }

    @Test
    fun `optimization level two is restricted to pawn 3 10 11`() {
        val version3107Options = ContentConfig.buildOptionsFor(
            optimizationLevel = ContentConfig.OptimizationLevel.O2,
            customFlags = "-O2 -O=2 -v=0",
            compilerVersion = ContentConfig.CompilerVersion.V3107
        )
        assertTrue(version3107Options.contains("-O=1"))
        assertFalse(version3107Options.any { ContentConfig.isO2OptimizationFlag(it) })
        assertEquals(
            ContentConfig.OptimizationLevel.O1,
            ContentConfig.effectiveOptimizationLevel(
                ContentConfig.CompilerVersion.V3107,
                ContentConfig.OptimizationLevel.O2
            )
        )
        assertEquals(
            listOf(
                ContentConfig.OptimizationLevel.O0,
                ContentConfig.OptimizationLevel.O1
            ),
            ContentConfig.optimizationLevelsFor(ContentConfig.CompilerVersion.V3107)
        )
        assertEquals(
            ContentConfig.OptimizationLevel.O2,
            ContentConfig.effectiveOptimizationLevel(
                ContentConfig.CompilerVersion.V31011,
                ContentConfig.OptimizationLevel.O2
            )
        )
    }

    @Test
    fun `alternative argument normalization removes o2 for pawn 3 10 7`() {
        val options = Compiler.compilerOptionsForVersion(
            listOf("-O=2", "-O2", "-d=3"),
            ContentConfig.CompilerVersion.V3107
        )

        assertFalse(options.any { ContentConfig.isO2OptimizationFlag(it) })
        assertTrue(options.contains("-O=1"))
    }

    @Test
    fun `adds sscanf compatibility define as final compiler argument for pawn 3 10 7`() {
        val options = listOf("-d=3", "-i=/project/include", "-i=/project/gamemodes", "-v=0")

        val options3107 = Compiler.compilerOptionsForVersion(
            options,
            ContentConfig.CompilerVersion.V3107
        )
        assertEquals(
            options + "SSCANF_NO_NICE_FEATURES=1",
            options3107
        )

        val options31011 = Compiler.compilerOptionsForVersion(
            options,
            ContentConfig.CompilerVersion.V31011
        )
        assertEquals(options, options31011)

        val compilerArguments = Compiler.compilerArgumentsForVersion(
            "/project/main.pwn",
            options,
            ContentConfig.CompilerVersion.V3107
        )
        assertEquals("pawncc", compilerArguments.first())
        assertEquals("/project/main.pwn", compilerArguments[1])
        assertEquals("SSCANF_NO_NICE_FEATURES=1", compilerArguments.last())
    }

    @Test
    fun `manual console arguments pass through without GUI defaults`() {
        val options = listOf("-d=3", "-i=custom/includes", "-o=custom.amx")

        assertEquals(
            listOf("pawncc", "/workspace/mode.pwn") + options,
            Compiler.compilerArgumentsForManual("/workspace/mode.pwn", options)
        )
    }

    @Test
    fun `console-style options get the quiet verbosity behind the scenes`() {
        val options = Compiler.compilerOptionsForVersion(
            listOf("-d=3"),
            ContentConfig.CompilerVersion.V31011
        )

        assertTrue(options.contains("-v0"))

        val overridden = Compiler.compilerOptionsForVersion(
            listOf("-d=3", "-v1"),
            ContentConfig.CompilerVersion.V31011
        )

        assertTrue(overridden.contains("-v1"))
        assertFalse(overridden.contains("-v0"))
    }

    @Test
    fun `sscanf compatibility define is moved to the end without duplicates`() {
        val options = listOf(
            "-i=/project/include",
            "-DSSCANF_NO_NICE_FEATURES=1",
            "-v=0",
            "SSCANF_NO_NICE_FEATURES=1",
            "-DSSCANF_NO_NICE_FEATURES=1"
        )

        assertEquals(
            listOf("-i=/project/include", "-v=0", "SSCANF_NO_NICE_FEATURES=1"),
            Compiler.compilerOptionsForVersion(options, ContentConfig.CompilerVersion.V3107)
        )
        assertEquals(
            listOf("-i=/project/include", "SSCANF_NO_NICE_FEATURES=1", "-v=0"),
            Compiler.compilerOptionsForVersion(options, ContentConfig.CompilerVersion.V31011)
        )
    }

    @Test
    fun `case-insensitive workspace lowercases filenames and include statements`() {
        val root = File(System.getProperty("java.io.tmpdir"), "pawnmc-ignore-case-${System.nanoTime()}")
        val originalDir = File(root, "Gamemodes")
        val includeFile = File(originalDir, "Aaa.inc")
        val sourceFile = File(originalDir, "Main.PWN")

        originalDir.mkdirs()
        includeFile.writeText("stock foo() { return 1; }\n")
        sourceFile.writeText("#include \"Aaa.inc\"\n#include \"Other.Inc\"\n")

        try {
            val result = Compiler.convertFolderToLowerCase(sourceFile.absolutePath)
            val workingDir = result.workingDir

            assertEquals(CaseConversion.ConversionStatus.CONVERTED, result.status)
            assertTrue(File(workingDir, "Main.PWN").exists())
            assertTrue(File(workingDir, "aaa.inc").exists())
            assertTrue(File(workingDir, "Main.PWN").readText().contains("#include \"aaa.inc\""))
            assertTrue(File(workingDir, "Main.PWN").readText().contains("#include \"other.inc\""))
            assertTrue(Compiler.backupDirFor(workingDir).isDirectory)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `selects the first existing include convention and never invents one`() {
        val root = File(System.getProperty("java.io.tmpdir"), "pawnmc-include-discovery-${System.nanoTime()}")
        val sourceFile = File(root, "gamemodes/main.pwn")
        sourceFile.parentFile?.mkdirs()
        sourceFile.writeText("main() { return; }\n")
        File(root, "pawno/include").mkdirs()
        File(root, "qawno/include").mkdirs()
        File(root, "includes").mkdirs()

        try {
            assertEquals(
                listOf(ContentConfig.normalPath(File(root, "pawno/include").absolutePath)),
                Compiler.discoverRelevantIncludePaths(sourceFile.absolutePath)
            )

            File(root, "pawno/include").delete()
            assertEquals(
                listOf(ContentConfig.normalPath(File(root, "qawno/include").absolutePath)),
                Compiler.discoverRelevantIncludePaths(sourceFile.absolutePath)
            )

            File(root, "qawno/include").delete()
            assertEquals(
                listOf(ContentConfig.normalPath(File(root, "includes").absolutePath)),
                Compiler.discoverRelevantIncludePaths(sourceFile.absolutePath)
            )

            File(root, "includes").delete()
            // Nothing conventional is left: no folder is reported, and certainly no
            // `include/` is created for the caller to pick up.
            assertTrue(Compiler.discoverRelevantIncludePaths(sourceFile.absolutePath).isEmpty())
            assertFalse(File(root, "include").exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `skips include roots that are already registered`() {
        val root = File(System.getProperty("java.io.tmpdir"), "pawnmc-include-known-${System.nanoTime()}")
        val sourceFile = File(root, "gamemodes/main.pwn")
        sourceFile.parentFile?.mkdirs()
        sourceFile.writeText("main() { return; }\n")
        File(root, "qawno/include").mkdirs()

        try {
            val known = listOf(ContentConfig.normalPath(File(root, "qawno/include").absolutePath))
            val paths = Compiler.discoverRelevantIncludePaths(sourceFile.absolutePath, known)

            assertTrue(paths.isEmpty())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `creates a minimal compilable temporary pawn starter`() {
        val tempDir = File(System.getProperty("java.io.tmpdir"), "pawnmc-${System.nanoTime()}")
        require(tempDir.mkdirs()) { "Unable to create temp dir for test" }

        val tempFile = MainViewModel.createTemporaryPawnFile(tempDir)

        try {
            assertTrue(tempFile.exists())
            assertEquals(MainViewModel.TEMPORARY_FILE_NAME, tempFile.name)
            // The starter lives in `workspace/` under the app data root rather than in the
            // old private `TMP/` folder, so it can be opened and edited outside PawnMC.
            assertEquals(MainViewModel.WORKSPACE_DIR_NAME, tempFile.parentFile?.name)
            val content = tempFile.readText()
            assertTrue(content.contains("main()"))
            assertTrue(content.contains("return;"))
            assertFalse(content.contains("native print"))
        } finally {
            tempFile.delete()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `starter workspace is reused instead of an extra nesting level`() {
        val tempDir = File(System.getProperty("java.io.tmpdir"), "pawnmc-ws-${System.nanoTime()}")
        val workspaceDir = File(tempDir, MainViewModel.WORKSPACE_DIR_NAME)
        require(workspaceDir.mkdirs()) { "Unable to create workspace dir for test" }

        val tempFile = MainViewModel.createTemporaryPawnFile(workspaceDir)

        try {
            // Passing the workspace directory itself must not produce
            // `workspace/workspace/main.pwn`; that would silently create a second copy
            // the next time the editor opened.
            assertEquals(workspaceDir.absolutePath, tempFile.parentFile?.absolutePath)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `temporary starter falls back to private workspace when the selected root cannot be written`() {
        val tempDir = File(System.getProperty("java.io.tmpdir"), "pawnmc-backup-${System.nanoTime()}")
        require(tempDir.mkdirs()) { "Unable to create temp dir for test" }
        val blockedRoot = File(tempDir, "not-a-directory").apply { writeText("block") }
        val backupRoot = File(tempDir, "private")

        val tempFile = MainViewModel.createTemporaryPawnFile(blockedRoot, backupRoot)

        try {
            assertEquals(
                File(backupRoot, MainViewModel.WORKSPACE_DIR_NAME).absolutePath,
                tempFile.parentFile?.absolutePath
            )
            assertTrue(tempFile.readText().contains("main()"))
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
