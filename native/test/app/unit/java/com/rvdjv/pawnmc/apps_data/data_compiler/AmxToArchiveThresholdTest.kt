package com.rvdjv.pawnmc.apps_data.data_compiler

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The two size rules of the `.amx` archive flow:
 *  - the main "Amx to Archive" action needs at least 4 MB,
 *  - a `.amx` left behind by a failed compile and smaller than 2 KB is forced away.
 */
class AmxToArchiveThresholdTest {

    private fun tempAmx(size: Int): File {
        val dir = File(System.getProperty("java.io.tmpdir"), "pawnmc-amx-test-${System.nanoTime()}")
        dir.mkdirs()
        val file = File(dir, "test.amx")
        file.writeBytes(ByteArray(size))
        return file
    }

    @Test
    fun `an amx below 4 MB is not archiveable`() {
        val small = tempAmx(1024)
        try {
            assertTrue(AmxToArchive.isValidOutput(small))
            assertFalse(AmxToArchive.isArchiveableOutput(small))
        } finally {
            small.delete()
            small.parentFile?.delete()
        }
    }

    @Test
    fun `an amx of at least 4 MB is archiveable`() {
        val big = tempAmx(AmxToArchive.MIN_ARCHIVE_BYTES.toInt())
        try {
            assertTrue(AmxToArchive.isArchiveableOutput(big))
        } finally {
            big.delete()
            big.parentFile?.delete()
        }
    }

    @Test
    fun `a failed compile remnant under 2 KB is deleted`() {
        val remnant = tempAmx(0)
        try {
            assertTrue(remnant.exists())
            assertTrue(AmxToArchive.discardFailedOutput(remnant.absolutePath, emptyList()))
            assertFalse(remnant.exists())
        } finally {
            remnant.delete()
            remnant.parentFile?.delete()
        }
    }

    @Test
    fun `a failed compile remnant of 2 KB or more is kept`() {
        val notTiny = tempAmx(AmxToArchive.FAILED_OUTPUT_REMNANT_BYTES.toInt())
        try {
            assertFalse(AmxToArchive.discardFailedOutput(notTiny.absolutePath, emptyList()))
            assertTrue(notTiny.exists())
        } finally {
            notTiny.delete()
            notTiny.parentFile?.delete()
        }
    }
}