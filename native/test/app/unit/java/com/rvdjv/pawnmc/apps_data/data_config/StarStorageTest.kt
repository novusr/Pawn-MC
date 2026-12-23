package com.rvdjv.pawnmc.apps_data.data_config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * The encoded Star total: two per star, invalid names reset to zero, guard marker.
 */
class StarStorageTest {

    @get:Rule val temp = TemporaryFolder()

    @Test
    fun `total is encoded with two per star`() {
        assertEquals(482L, StarStorage.encodeTotal(241L))
        assertEquals(241L, StarStorage.decodeTotal(482L))
        assertEquals(0L, StarStorage.decodeTotal(0L))
    }

    @Test
    fun `plain and odd numbers are invalid and reset to zero`() {
        // A hand-renamed 241 or 999 is not a multiple of two: rejected.
        assertEquals(null, StarStorage.decodeTotal(241L))
        assertEquals(null, StarStorage.decodeTotal(999L))
        assertEquals(null, StarStorage.decodeTotal(483L))
        // A folder holding only an invalid name reads as zero.
        val dir = temp.newFolder("invalid")
        java.io.File(dir, "241").writeText("_")
        java.io.File(dir, "999").writeText("_")
        assertEquals(0L, StarStorage.readTotalFrom(dir))
    }

    @Test
    fun `sync writes the encoded name with underscore content and guard marker`() {
        val dir = temp.newFolder("store")
        assertTrue(StarStorage.syncTotalIn(dir, 241L))
        val encoded = java.io.File(dir, "482")
        assertTrue(encoded.isFile)
        assertEquals("_", encoded.readText())
        assertTrue(java.io.File(dir, StarStorage.DO_NOT_EDIT_FILE_NAME).isFile)
        assertEquals(241L, StarStorage.readTotalFrom(dir))
    }

    @Test
    fun `guard marker and staging files are ignored when reading`() {
        val dir = temp.newFolder("ignored")
        java.io.File(dir, StarStorage.DO_NOT_EDIT_FILE_NAME).writeText("")
        java.io.File(dir, ".star-1.tmp").writeText("_")
        java.io.File(dir, "20").writeText("_")
        assertEquals(10L, StarStorage.readTotalFrom(dir))
        assertFalse(java.io.File(dir, "20").name.isEmpty())
    }

    @Test
    fun `highest valid encoded total wins when several valid files exist`() {
        val dir = temp.newFolder("multi")
        java.io.File(dir, "20").writeText("_")
        java.io.File(dir, "40").writeText("_")
        assertEquals(20L, StarStorage.readTotalFrom(dir))
    }

    @Test
    fun `ensureInitialized creates the zero file and guard marker in an empty folder`() {
        val dir = temp.newFolder("fresh")
        assertEquals(0L, StarStorage.ensureInitializedIn(dir))
        assertTrue(java.io.File(dir, "0").isFile)
        assertEquals("_", java.io.File(dir, "0").readText())
        assertTrue(java.io.File(dir, StarStorage.DO_NOT_EDIT_FILE_NAME).isFile)
    }

    @Test
    fun `ensureInitialized resets an unfairly renamed folder to zero`() {
        val dir = temp.newFolder("renamed")
        java.io.File(dir, "241").writeText("_")
        java.io.File(dir, "999").writeText("_")
        assertEquals(0L, StarStorage.ensureInitializedIn(dir))
        assertTrue(java.io.File(dir, "0").isFile)
        assertFalse(java.io.File(dir, "241").exists())
        assertFalse(java.io.File(dir, "999").exists())
        assertEquals(0L, StarStorage.readTotalFrom(dir))
    }

    @Test
    fun `ensureInitialized keeps an existing valid total`() {
        val dir = temp.newFolder("valid")
        java.io.File(dir, "40").writeText("_")
        assertEquals(20L, StarStorage.ensureInitializedIn(dir))
        assertTrue(java.io.File(dir, "40").isFile)
        assertFalse(java.io.File(dir, "0").exists())
    }
}
