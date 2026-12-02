package com.rvdjv.pawnmc.apps_data.data_config

import java.io.File
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AppStorageProtectedTemplateTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @After
    fun tearDown() {
        AppStorage.sharedStorageRootOverride = null
    }

    @Test
    fun `only the canonical PocketSAMP template blank pawn is protected`() {
        val sharedStorage = temporaryFolder.newFolder("shared")
        val template = File(
            sharedStorage,
            "Download/.Pawn-MC/template/blank.pwn"
        )
        val normalizedAlias = File(
            sharedStorage,
            "Download/.Pawn-MC/template/gamemodes/../blank.pwn"
        )
        val otherBlank = File(
            sharedStorage,
            "Download/.Pawn-MC/template/examples/blank.pwn"
        )
        val oldLocation = File(
            sharedStorage,
            "Download/.Pawn-MC/template/gamemodes/blank.pwn"
        )
        template.parentFile?.mkdirs()
        template.writeText("")

        assertTrue(AppStorage.protectedBlankPawnTemplateFile(sharedStorage).canonicalFile == template.canonicalFile)
        assertTrue(AppStorage.isProtectedBlankPawnTemplate(template.path, sharedStorage))
        assertTrue(AppStorage.isProtectedBlankPawnTemplate(normalizedAlias.path, sharedStorage))
        assertFalse(AppStorage.isProtectedBlankPawnTemplate(otherBlank.path, sharedStorage))
        assertFalse(AppStorage.isProtectedBlankPawnTemplate(oldLocation.path, sharedStorage))

        AppStorage.sharedStorageRootOverride = { sharedStorage }
        assertTrue(AppStorage.isProtectedBlankPawnTemplate(template.path))
    }
}
