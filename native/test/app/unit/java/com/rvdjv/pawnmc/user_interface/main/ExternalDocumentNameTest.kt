package com.rvdjv.pawnmc.user_interface.main

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
}
