package com.rvdjv.pawnmc.user_interface.editor

import android.content.ContextWrapper
import com.rvdjv.pawnmc.apps_data.data_config.AppStorage
import com.rvdjv.pawnmc.user_interface.editor.syntax.SyntaxHighlightState
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SyntaxHighlightStateTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private lateinit var documents: File
    private val context = ContextWrapper(null)

    @Before
    fun setUp() {
        documents = temporaryFolder.newFolder("Documents")
        AppStorage.documentsRootOverride = { documents }
        AppStorage.publicWriteAccessOverride = { true }
    }

    @After
    fun tearDown() {
        // Reset the cached flag while the test override is still active; calling
        // refresh() after the override is cleared would hit real Android storage
        // APIs, which are not mocked in a plain JVM unit test.
        val marker = File(File(documents, "PawnMC"), "_noSyntaxH")
        if (marker.exists()) marker.delete()
        SyntaxHighlightState.refresh(context)
        AppStorage.documentsRootOverride = null
        AppStorage.publicWriteAccessOverride = null
    }

    @Test
    fun `marker absent means highlighting is enabled and cached flag follows`() {
        val disabled = SyntaxHighlightState.refresh(context)
        assertFalse(disabled)
        assertFalse(SyntaxHighlightState.isCachedDisabled())
        assertFalse(File(File(documents, "PawnMC"), "_noSyntaxH").exists())
    }

    @Test
    fun `toggle creates and removes the _noSyntaxH marker and updates the cached state`() {
        assertTrue(SyntaxHighlightState.toggle(context))
        val marker = File(File(documents, "PawnMC"), "_noSyntaxH")
        assertTrue(marker.isFile)
        assertTrue(SyntaxHighlightState.isDisabled(context))
        assertTrue(SyntaxHighlightState.isCachedDisabled())

        assertFalse(SyntaxHighlightState.toggle(context))
        assertFalse(marker.exists())
        assertFalse(SyntaxHighlightState.isDisabled(context))
        assertFalse(SyntaxHighlightState.isCachedDisabled())
    }

    @Test
    fun `refresh re-reads the marker written on disk, not just transient state`() {
        val marker = File(File(documents, "PawnMC"), "_noSyntaxH")
        marker.parentFile?.mkdirs()
        marker.writeText("")
        assertEquals(true, SyntaxHighlightState.refresh(context))

        marker.delete()
        assertEquals(false, SyntaxHighlightState.refresh(context))
    }
}