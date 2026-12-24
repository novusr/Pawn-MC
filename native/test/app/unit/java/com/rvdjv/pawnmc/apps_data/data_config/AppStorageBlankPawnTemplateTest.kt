package com.rvdjv.pawnmc.apps_data.data_config

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AppStorageBlankPawnTemplateTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @After
    fun tearDown() {
        AppStorage.sharedStorageRootOverride = null
        AppStorage.documentsRootOverride = null
    }

    @Test
    fun `default blank pawn template uses the shared Download template directory`() {
        val sharedStorage = temporaryFolder.newFolder("shared")
        val template = File(
            sharedStorage,
            "Download/.Pawn-MC/template/normal.pwn"
        )

        assertEquals(template.canonicalFile, AppStorage.blankPawnTemplateFile(sharedStorage).canonicalFile)

        AppStorage.sharedStorageRootOverride = { sharedStorage }
        assertEquals(template.canonicalFile, AppStorage.blankPawnTemplateFile().canonicalFile)
        assertTrue(AppStorage.isBlankPawnTemplateFile(template.path))
        assertFalse(
            AppStorage.isBlankPawnTemplateFile(
                File(sharedStorage, "PawnMC/workspace/blank.pwn").path
            )
        )
    }

    @Test
    fun `default include is written beside the starter templates`() {
        val sharedStorage = temporaryFolder.newFolder("shared-default-inc")
        val templateDir = File(sharedStorage, "Download/.Pawn-MC/template").apply { mkdirs() }
        AppStorage.sharedStorageRootOverride = { sharedStorage }

        val written = AppStorage.ensureDefaultInclude()

        assertTrue(written?.isFile == true)
        val file = File(templateDir, "default.inc")
        assertEquals(File(templateDir, "default.inc").canonicalFile, written?.canonicalFile)
        assertTrue(file.readText().contains("native print(const string[]);"))
        assertTrue(file.readText().contains("native printf(const format[], {Float,_}:...);"))

        // An existing default.inc is never overwritten by the starter writer.
        file.writeText("// keep me\n")
        AppStorage.ensureDefaultInclude()
        assertEquals("// keep me\n", file.readText())
    }

    @Test
    fun `disnotify marker toggles button help on and off in Documents PawnMC`() {
        val pawnMcRoot = temporaryFolder.newFolder("documents").resolve("PawnMC")

        assertTrue(AppStorage.toggleButtonHelpNotificationsAtRoot(pawnMcRoot.apply { mkdirs() }))
        assertTrue(File(pawnMcRoot, "._DISABLE_BUTTON_INFO").isFile)
        assertFalse(AppStorage.toggleButtonHelpNotificationsAtRoot(pawnMcRoot))
        assertFalse(File(pawnMcRoot, "._DISABLE_BUTTON_INFO").exists())
    }
}
