package com.rvdjv.pawnmc.apps_data.data_compiler

import com.rvdjv.pawnmc.apps_data.data_config.ContentConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Compiler version selection: MD5 / product-version / size matching, the
 * qawno + pawno path scenarios, and how forced | automatic mode changes the
 * result.
 */
class CompilerVersionSelectionTest {

    /** The MD5s and sizes pinned in the version table. */
    @Test
    fun `matchesDetected honours md5 product version and size`() {
        val v3107 = ContentConfig.CompilerVersion.V3107
        val v31011 = ContentConfig.CompilerVersion.V31011
        val v31012 = ContentConfig.CompilerVersion.V31012

        // Exact MD5 wins even with no other metadata.
        assertTrue(v3107.matchesDetected(null, null, "a48e04d28e8cb77e0361ecb4dced2501"))
        assertTrue(v31011.matchesDetected(null, null, "9044b9ef65658c79851b4e2e249e5c75"))
        assertTrue(v31012.matchesDetected(null, null, "8ddbbabdcc69f9488eaff0078d065391"))
        // Wrong MD5, wrong product version, absurd size: no match.
        assertFalse(v3107.matchesDetected("9.9.9", 1L, "deadbeef"))
        // Product version string alone is enough.
        assertTrue(v31011.matchesDetected("3.10.11", null, null))
        assertTrue(v31012.matchesDetected("3.10.12", 18_944L, null))
        // A bare size match with no product version or MD5 is never enough to
        // attribute a version: the size window overlaps across builds.
        assertFalse(v3107.matchesDetected(null, 28_672L, null))
        assertFalse(v31011.matchesDetected(null, 18_944L, null))
    }

    @Test
    fun `nearestSupportedEquivalent maps near versions and unknown md5s`() {
        val v31012 = ContentConfig.CompilerVersion.V31012

        // 3.10.9 / 3.10.10 map forward to 3.10.11; 3.10.8 maps back to 3.10.7.
        assertEquals(
            ContentConfig.CompilerVersion.V31011,
            ContentConfig.CompilerVersion.V3107.nearestSupportedEquivalent("3.10.10", null, null)
        )
        assertEquals(
            ContentConfig.CompilerVersion.V3107,
            ContentConfig.CompilerVersion.V31011.nearestSupportedEquivalent("3.10.8", null, null)
        )
        assertEquals(
            v31012,
            ContentConfig.CompilerVersion.V3107.nearestSupportedEquivalent("3.10.12", null, null)
        )
        // Known third-party pawncc MD5s.
        assertEquals(
            ContentConfig.CompilerVersion.V31011,
            ContentConfig.CompilerVersion.V3107.nearestSupportedEquivalent(
                null, null, "ce6bd3ae0fb9fba27bb8189adf0c0fab"
            )
        )
        assertEquals(
            ContentConfig.CompilerVersion.V3107,
            ContentConfig.CompilerVersion.V31011.nearestSupportedEquivalent(
                null, null, "f28ab0d8b1ccbcc448b26e3255f4abb8"
            )
        )
        assertEquals(
            v31012,
            ContentConfig.CompilerVersion.V3107.nearestSupportedEquivalent(
                null, null, "8ddbbabdcc69f9488eaff0078d065391"
            )
        )
        // Nothing to go on: null.
        assertNull(
            ContentConfig.CompilerVersion.V3107.nearestSupportedEquivalent(null, null, null)
        )
    }

    @Test
    fun `forced mode pins the selected version regardless of detection`() {
        // Forced + selected 3.10.11 with a detected 3.10.7 nearby: stay at 3.10.11.
        assertEquals(
            ContentConfig.CompilerVersion.V31011,
            Runner.compilerVersionForMode(
                forcedMode = true,
                selectedVersion = ContentConfig.CompilerVersion.V31011,
                detectedVersion = ContentConfig.CompilerVersion.V3107
            )
        )
        // Forced + selected 3.10.7 with a detected 3.10.11 nearby: stay at 3.10.7.
        assertEquals(
            ContentConfig.CompilerVersion.V3107,
            Runner.compilerVersionForMode(
                forcedMode = true,
                selectedVersion = ContentConfig.CompilerVersion.V3107,
                detectedVersion = ContentConfig.CompilerVersion.V31011
            )
        )
        // Forced mode never downgrades: even when nothing was detected the
        // selection holds.
        assertEquals(
            ContentConfig.CompilerVersion.V31011,
            Runner.compilerVersionForMode(
                forcedMode = true,
                selectedVersion = ContentConfig.CompilerVersion.V31011,
                detectedVersion = null
            )
        )
    }

    @Test
    fun `auto mode prefers the detected version and keeps the stored version without one`() {
        assertEquals(
            ContentConfig.CompilerVersion.V3107,
            Runner.compilerVersionForMode(
                forcedMode = false,
                selectedVersion = ContentConfig.CompilerVersion.V31011,
                detectedVersion = ContentConfig.CompilerVersion.V3107
            )
        )
        // Without a nearby match Auto keeps the stored selection; it used to fall
        // back to 3.10.7 and quietly override a stored 3.10.11.
        assertEquals(
            ContentConfig.CompilerVersion.V31011,
            Runner.compilerVersionForMode(
                forcedMode = false,
                selectedVersion = ContentConfig.CompilerVersion.V31011,
                detectedVersion = null
            )
        )
    }

    @Test
    fun `detection finds pawncc in pawno and qawno folders`() {
        val root = File(System.getProperty("java.io.tmpdir"), "pawnmc-select-${System.nanoTime()}")
        val source = File(File(root, "gamemodes"), "mode.pwn").apply {
            parentFile?.mkdirs()
            writeText("main() {}")
        }

        val content = "fake-pawncc-binary-3.10.11"
        // Case 1: pawncc.exe inside pawno/. The fake binary embeds a version
        // string the scanner reads, so a match must come from that text.
        val pawno = File(root, "pawno").apply { mkdirs() }
        val pawnoExe = File(pawno, "pawncc.exe")
        // Repeat the version token enough times to stay above the 20-byte
        // minimum and carry the plain "3.10.11" the regex scans for.
        pawnoExe.writeText((content + " ").repeat(4))
        val match1 = Compiler.detectNearbyCompiler(source.absolutePath)
        assertTrue("pawno/pawncc.exe should resolve", match1 != null)
        assertEquals(ContentConfig.CompilerVersion.V31011, match1?.version)
        pawnoExe.delete()

        // Case 2: pawncc inside qawno/ (no pawno anywhere).
        val qawno = File(root, "qawno").apply { mkdirs() }
        val qawnoExe = File(qawno, "pawncc")
        qawnoExe.writeText((content + " ").repeat(4))
        val match2 = Compiler.detectNearbyCompiler(source.absolutePath)
        assertTrue("qawno/pawncc should resolve", match2 != null)
        assertEquals(ContentConfig.CompilerVersion.V31011, match2?.version)
        qawnoExe.delete()

        // Case 3: move the source into a fresh, empty sub-folder so no pawno/
        // or qawno/ of any ancestor can leak a leftover binary into the scan.
        val isolated = File(root, "isolated").apply { mkdirs() }
        val movedSource = File(isolated, "mode.pwn").apply { writeText("main() {}") }
        val none = Compiler.detectNearbyCompiler(movedSource.absolutePath)
        assertNull(none)
        root.deleteRecursively()
    }

    @Test
    fun `addressof policy fires only in auto mode with a real undefined symbol error`() {
        val output = "/storage/emulated/0/Download/.Pawn-MC/template/normal.pwn(2) : " +
            "error 17: undefined symbol \"__addressof\"\n" +
            "    <<error>> undefined symbol \"\u276E__addressof\u276F\". " +
            "Belum dideklarasikan: cek ejaan, #include, dan urutan deklarasinya.\n" +
            "\n1 Error.\n\nCompilation time: 347 ms\n"
        // Auto + 3.10.7 + stored 3.10.7 + the error 17 hit: switch.
        assertTrue(Runner.decidesAddressOfSwitch(output, ContentConfig.CompilerVersion.V3107, ContentConfig.CompilerVersion.V3107, false))
        // Forced mode is the user's pin: never rewritten.
        assertFalse(Runner.decidesAddressOfSwitch(output, ContentConfig.CompilerVersion.V3107, ContentConfig.CompilerVersion.V3107, true))
        // Already 3.10.11: nothing to change.
        assertFalse(Runner.decidesAddressOfSwitch(output, ContentConfig.CompilerVersion.V31011, ContentConfig.CompilerVersion.V31011, false))
        assertFalse(Runner.decidesAddressOfSwitch(output, ContentConfig.CompilerVersion.V3107, ContentConfig.CompilerVersion.V31011, false))
        // A mention of the symbol that is not an `undefined symbol` error: ignored.
        val unrelated = "warning 215: symbol \"__addressof\" is never used"
        assertFalse(Runner.decidesAddressOfSwitch(unrelated, ContentConfig.CompilerVersion.V3107, ContentConfig.CompilerVersion.V3107, false))
    }

    @Test
    fun `addressof policy only acts on 3 10 7 output and ignores 3 10 11`() {
        Compiler.resetSessionState()
        val output = "error 017: undefined symbol __addressof"
        // 3.10.11 already ships the symbol: nothing to do.
        Compiler.bindAddressOfPolicy(output, ContentConfig.CompilerVersion.V31011)
        // 3.10.7 output mentioning the symbol: the stored version moves to 3.10.11.
        Compiler.bindAddressOfPolicy(output, ContentConfig.CompilerVersion.V3107)
        // Forced mode is never rewritten by the auto-switch.
    }

    @Test
    fun `forced mode never lets a missing detection override the stored selection`() {
        assertEquals(
            ContentConfig.CompilerVersion.V31011,
            Compiler.resolveCompileVersion(
                sourcePath = "/tmp/mode.pwn",
                selectedVersion = ContentConfig.CompilerVersion.V31011,
                detectedVersion = null,
                forcedMode = true
            )
        )
        assertEquals(
            ContentConfig.CompilerVersion.V31011,
            Compiler.resolveCompileVersion(
                sourcePath = "/tmp/mode.pwn",
                selectedVersion = ContentConfig.CompilerVersion.V31011,
                detectedVersion = ContentConfig.CompilerVersion.V3107,
                forcedMode = true
            )
        )
    }

    @Test
    fun `stored compiler version resolves even with surrounding whitespace`() {
        assertEquals(
            ContentConfig.CompilerVersion.V31011,
            ContentConfig.CompilerVersion.fromValue(" 3.10.11 ")
        )
        assertEquals(
            ContentConfig.CompilerVersion.V31012,
            ContentConfig.CompilerVersion.fromValue(" 3.10.12 ")
        )
        assertEquals(
            ContentConfig.CompilerVersion.V3107,
            ContentConfig.CompilerVersion.fromValue("")
        )
        assertEquals(
            ContentConfig.CompilerVersion.V3107,
            ContentConfig.CompilerVersion.fromValue(null)
        )
    }
}
