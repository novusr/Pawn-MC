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
    }

    @Test
    fun `default blank pawn template uses the shared Download template directory`() {
        val sharedStorage = temporaryFolder.newFolder("shared")
        val template = File(
            sharedStorage,
            "Download/.Pawn-MC/template/blank.pwn"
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
}
