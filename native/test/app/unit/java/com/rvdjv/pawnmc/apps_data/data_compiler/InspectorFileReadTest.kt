package com.rvdjv.pawnmc.apps_data.data_compiler

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The `Fatal error 100: cannot read from file` name extraction: the file name must be
 * captured in full (a lazy capture with an optional quote once returned only the first
 * letter, "Another" -> "A").
 */
class InspectorFileReadTest {

    private fun nameOf(line: String): String? {
        val match = Regex(
            """(?i)fatal\s+error\s+100\s*:\s*cannot\s+read\s+from\s+file\s*:\s*(?:"([^"\r\n]+)"|([^\r\n]+))"""
        ).find(line) ?: return null
        return Inspector.capturedFileName(match)
    }

    @Test
    fun `a quoted file name is captured completely`() {
        val line = "/storage/emulated/0/Download/2/preload/Server.pwn(1) : fatal error 100: cannot read from file: \"Another\""
        assertEquals("Another", nameOf(line))
    }

    @Test
    fun `an unquoted file name is captured from the tail`() {
        val line = "Server.pwn(1) : fatal error 100: cannot read from file: Another.inc"
        assertEquals("Another.inc", nameOf(line))
    }

    @Test
    fun `a non matching line yields no name`() {
        assertNull(nameOf("Server.pwn(1) : error 017: undefined symbol"))
    }

    @Test
    fun `the original name is tried first then the other Pawn extensions`() {
        val candidates = Inspector.candidateNames("name.pwn")
        assertEquals("name.pwn", candidates.first())
        assertEquals(
            listOf("name.pwn", "name.inc", "name.p", "name.pawn"),
            candidates.filter { it != "name.pwn" || candidates.indexOf(it) == 0 }.distinct()
        )
    }

    @Test
    fun `a trailing dot is removed before trying the Pawn extensions`() {
        val candidates = Inspector.candidateNames("name.pwn.")
        assert(candidates.contains("name.pwn."))
        assert(candidates.contains("name.pwn"))
        assert(candidates.contains("name.inc"))
        assert(candidates.contains("name.p"))
        assert(candidates.contains("name.pawn"))
    }

    @Test
    fun `a bare name gets every Pawn extension`() {
        val candidates = Inspector.candidateNames("name")
        assertEquals(listOf("name", "name.pwn", "name.inc", "name.p", "name.pawn"), candidates)
    }
}