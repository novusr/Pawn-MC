package com.pocketsamp.server.user_interface.screens

import com.pocketsamp.server.AppTab
import com.pocketsamp.server.Locales
import com.pocketsamp.server.user_interface._Icons
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Test

/** Verifies the new PocketSAMP File Manager icons, folder open/closed selection logic,
 * and the floating-action-bar circled-letter icon family (B, i, I).
 * The rail buttons now use the plain circle glyph with no letters or numbers inside. */
class FileManagerIconTest {

    @Test
    fun searchMagnifyIconIsNotNull() {
        assertNotNull("_Icons.SearchMagnify should be created", _Icons.SearchMagnify)
        assertEquals("_Icons.SearchMagnify", _Icons.SearchMagnify.name)
    }

    @Test
    fun filePaperIconIsNotNull() {
        assertNotNull("_Icons.FilePaper should be created", _Icons.FilePaper)
        assertEquals("_Icons.FilePaper", _Icons.FilePaper.name)
    }

    @Test
    fun folderRectIconIsNotNull() {
        assertNotNull("_Icons.FolderRect should be created", _Icons.FolderRect)
        assertEquals("_Icons.FolderRect", _Icons.FolderRect.name)
    }

    @Test
    fun folderRectOpenIconIsNotNull() {
        assertNotNull("_Icons.FolderRectOpen should be created", _Icons.FolderRectOpen)
        assertEquals("_Icons.FolderRectOpen", _Icons.FolderRectOpen.name)
    }

    @Test
    fun folderIconSelectionMatchesExpandedState() {
        // Simulates the selection expression used in FileEntry.
        fun iconFor(entryIsDirectory: Boolean, expanded: Boolean): String =
            if (entryIsDirectory) if (expanded) "_Icons.FolderRectOpen" else "_Icons.FolderRect" else "_Icons.FilePaper"

        assertEquals("_Icons.FolderRectOpen", iconFor(true, true))
        assertEquals("_Icons.FolderRect", iconFor(true, false))
        assertEquals("_Icons.FilePaper", iconFor(false, true))
        assertEquals("_Icons.FilePaper", iconFor(false, false))
    }

    @Test
    fun circledBIconsIsNotNull() {
        assertNotNull("_Icons.CircledB should be created", _Icons.CircledB)
        assertEquals("_Icons.CircledB", _Icons.CircledB.name)
    }

    @Test
    fun railTabsUseThePlainCircleIconWithoutLabels() {
        assertNotNull("_Icons.CirclePlain should be created", _Icons.CirclePlain)
        assertEquals("_Icons.CirclePlain", _Icons.CirclePlain.name)
        AppTab.values().forEach { tab ->
            assertSame("${tab.name} rail button should use the plain circle", _Icons.CirclePlain, tab.icon)
        }
    }

    @Test
    fun circledSeriesIconsExistForEveryRailTab() {
        val series = listOf(
            _Icons.CircledX1, _Icons.CircledX2, _Icons.CircledX3,
            _Icons.CircledX4, _Icons.CircledX5, _Icons.CircledX6
        )
        series.forEachIndexed { index, icon ->
            assertNotNull("_Icons.CircledX${index + 1} should be created", icon)
            assertEquals("_Icons.CircledX${index + 1}", icon.name)
        }
    }

    @Test
    fun circledHAndXIconsAreNotNull() {
        assertNotNull("_Icons.CircledH should be created", _Icons.CircledH)
        assertEquals("_Icons.CircledH", _Icons.CircledH.name)
        assertNotNull("_Icons.CircledX should be created", _Icons.CircledX)
        assertEquals("_Icons.CircledX", _Icons.CircledX.name)
    }

    @Test
    fun circledIIconsIsNotNull() {
        assertNotNull("_Icons.CircledI should be created", _Icons.CircledI)
        // CircledLetter("i") builds name "_Icons.Circledi" (lowercase i from string interpolation).
        assertEquals("_Icons.Circledi", _Icons.CircledI.name)
    }

    @Test
    fun circledBigIIconsIsNotNull() {
        assertNotNull("_Icons.CircledBigI should be created", _Icons.CircledBigI)
        // CircledLetter("I") builds name "_Icons.CircledI" (uppercase I from string interpolation).
        assertEquals("_Icons.CircledI", _Icons.CircledBigI.name)
    }

    @Test
    fun searchReplaceLabelIsLocalizedForEverySupportedLanguage() {
        val expectedLabels = mapOf(
            Locales.Lang.ID to "Ganti dengan",
            Locales.Lang.EN to "Replace with",
            Locales.Lang.TL to "Palitan ng",
            Locales.Lang.ES to "Reemplazar con",
            Locales.Lang.RU to "Zamenit na"
        )

        expectedLabels.forEach { (language, expected) ->
            assertEquals(expected, Locales.text(language, "files.search.replace"))
        }
    }
}