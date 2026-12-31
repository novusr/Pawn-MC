package com.rvdjv.pawnmc.user_interface.main

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The Inspector's `@error:` / `@path:` / `@suggestion:` lines must read orange on
 * every surface that prints compiler output: the main panel, the Developer Portal
 * and the Workspace panel.
 *
 * All three render through `explainHighlightedText`, which paints a line orange when
 * [isInspectorMarkerLine] matches it. This pins the predicate itself and the wiring
 * of the two secondary panels so the colour cannot silently drop out of one of them.
 */
class InspectorMarkerColorTest {

    @Test
    fun inspectorFindingsAreRecognisedRegardlessOfIndent() {
        assertTrue(isInspectorMarkerLine("@error: Fatal error 100: cannot read from file: \"x\""))
        assertTrue(isInspectorMarkerLine("@path: not found"))
        assertTrue(isInspectorMarkerLine("@suggestion: the file is truly missing"))
        assertTrue(isInspectorMarkerLine("    @error: indented"))
        assertTrue(isInspectorMarkerLine("\t@path: indented"))
    }

    @Test
    fun ordinaryCompilerOutputIsNotAnInspectorLine() {
        assertFalse(isInspectorMarkerLine("/Download/gamemodes/x.pwn(12) : error 017: undefined symbol"))
        assertFalse(isInspectorMarkerLine("    <<error>> undefined symbol"))
        assertFalse(isInspectorMarkerLine(""))
    }

    @Test
    fun developerPortalAndWorkspacePanelShareTheHighlightedOutput() {
        val root: File = generateSequence(File(System.getProperty("user.dir").orEmpty())) { it.parentFile }
            .firstOrNull { File(it, "app/src/source/main-src").isDirectory }
            ?: File(System.getProperty("user.dir").orEmpty())
        val portal = File(
            root,
            "app/src/source/main-src/java/com/rvdjv/pawnmc/user_interface/editor/portal/PortalMain.kt"
        ).readText()
        val workspace = File(
            root,
            "app/src/source/main-src/java/com/rvdjv/pawnmc/user_interface/editor/workspace/Panel.kt"
        ).readText()

        assertTrue("Developer Portal output must use explainHighlightedText", portal.contains("explainHighlightedText("))
        assertTrue("Workspace panel output must use explainHighlightedText", workspace.contains("explainHighlightedText("))
    }
}
