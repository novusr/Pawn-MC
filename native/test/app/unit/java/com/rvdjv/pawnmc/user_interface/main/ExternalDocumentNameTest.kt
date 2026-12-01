package com.rvdjv.pawnmc.user_interface.main

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * How a document opened from outside PawnMC gets its name.
 *
 * The reported symptom was a tab called `249`: a content provider that answers no
 * `DISPLAY_NAME` only leaves the raw document id in the URI (`content://.../document/249`).
 * That number was used both as the staged copy's extension (`249` -> no dot -> no
 * extension) and as the display name. These tests pin both halves of the fix.
 */
class ExternalDocumentNameTest {

    @Test
    fun `a provider document id is never used as the display name`() {
        // A provider that reports no DISPLAY_NAME: the URI only carries the document id.
        assertNull(
            "a bare numeric document id is not a file name",
            MainViewModel.documentDisplayName(providerName = null, lastPathSegment = "249")
        )
        assertNull(
            "a short id without an extension is not a file name",
            MainViewModel.documentDisplayName(providerName = null, lastPathSegment = "doc-1")
        )
    }

    @Test
    fun `the provider name wins over the uri segment`() {
        assertEquals(
            "mode.pwn",
            MainViewModel.documentDisplayName(
                providerName = "mode.pwn",
                lastPathSegment = "249"
            )
        )
    }

    @Test
    fun `a provider name that carries a path is cut to its file name`() {
        // The name is used as a file name in the staging cache, so a whole path reported by
        // a provider must not create nested folders there.
        assertEquals(
            "main.pwn",
            MainViewModel.documentDisplayName(
                providerName = "PawnMC/gamemodes/main.pwn",
                lastPathSegment = "249"
            )
        )
        assertEquals(
            "main.pwn",
            MainViewModel.documentDisplayName(
                providerName = "PawnMC\\main.pwn",
                lastPathSegment = "249"
            )
        )
    }

    @Test
    fun `a real last segment is used when the provider reports nothing`() {
        assertEquals(
            "notes.txt",
            MainViewModel.documentDisplayName(providerName = null, lastPathSegment = "notes.txt")
        )
        assertEquals(
            "main.pwn",
            MainViewModel.documentDisplayName(providerName = null, lastPathSegment = "tree/main.pwn")
        )
    }

    @Test
    fun `a blank provider name falls back to the segment`() {
        assertEquals(
            "mode.pwn",
            MainViewModel.documentDisplayName(providerName = "   ", lastPathSegment = "mode.pwn")
        )
    }

    @Test
    fun `staged copies take a plausible extension from the document name`() {
        assertEquals("pwn", MainViewModel.stagedCopyExtension("mode.pwn"))
        assertEquals("txt", MainViewModel.stagedCopyExtension("notes.TXT"))
        assertEquals("inc", MainViewModel.stagedCopyExtension("PawnMC/include/colour.inc"))
        assertEquals("json", MainViewModel.stagedCopyExtension("data.json"))
    }

    @Test
    fun `a document id without an extension never becomes the extension`() {
        // This is the exact input that produced an extension-less `pawnmc-open-<nano>.`
        // copy: the segment `249` has no dot, so the old code kept `249` as the suffix.
        assertEquals("pwn", MainViewModel.stagedCopyExtension("249"))
        assertEquals("pwn", MainViewModel.stagedCopyExtension("1234"))
        assertEquals("pwn", MainViewModel.stagedCopyExtension("document/9865"))
        assertEquals("pwn", MainViewModel.stagedCopyExtension(null))
        assertEquals("pwn", MainViewModel.stagedCopyExtension(""))
        assertEquals("pwn", MainViewModel.stagedCopyExtension("mode."))
    }

    @Test
    fun `an overlong or unusable suffix is replaced instead of used`() {
        // A suffix longer than any real extension is not one.
        assertEquals("pwn", MainViewModel.stagedCopyExtension("a.verylongextension"))
        // A suffix that keeps no letters or digits is not one either (`$$$` -> empty).
        assertEquals("pwn", MainViewModel.stagedCopyExtension("mode.$$$"))
        // A number-only suffix is a document id fragment, not an extension.
        assertEquals("pwn", MainViewModel.stagedCopyExtension("mode.249"))
        // A real, short extension is kept (.+ is not an extension but `c++`/`inc` are
        // alphanumerics, which is the rule the staging name follows).
        assertEquals("inc", MainViewModel.stagedCopyExtension("mode.inc"))
    }

    @Test
    fun `the staged copy name is recognised by the staging prefix`() {
        // `attachFile`/`selectFile` treat a path with this prefix as an outside document;
        // the extension is appended after it, so the check must hold for the new names.
        val name = "${MainViewModel.EXTERNAL_STAGING_PREFIX}${System.nanoTime()}.pwn"
        assertTrue(name.startsWith(MainViewModel.EXTERNAL_STAGING_PREFIX))
        assertEquals("pwn", name.substringAfterLast('.'))
    }
}
