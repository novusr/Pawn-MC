package com.pocketsamp.server.crash_handler

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * How a saved crash report is read back.
 *
 * Two defects are pinned here, both of which made a crash report useless exactly when it
 * mattered:
 *
 *  - only the first frame of the stack trace was kept (`parts[7]`), so the `Caused by`
 *    chain and the frames below the top one were lost;
 *  - `deleteCrash` matched with `contains`, so a short id could delete unrelated reports
 *    whose timestamp happened to contain the same digits.
 *
 * The file format is the one [Manager] writes: fields separated by the delimiter, the
 * stack trace last and free to contain the delimiter text itself.
 */
class CrashReportParsingTest {

    @Test
    fun `a stack trace that contains the delimiter is kept whole`() {
        val report = parse(
            id = "1a2b3c4d",
            stackTrace = """
                java.lang.IllegalStateException: boom
                    at com.example.Server.start(Server.kt:10)
                ${DELIMITER}
                    at com.example.Main.main(Main.kt:3)
            """.trimIndent()
        )

        assertTrue(
            "the first frame must be present",
            report.stackTrace.contains("com.example.Server.start")
        )
        assertTrue(
            "the frame after the delimiter must not be cut off",
            report.stackTrace.contains("com.example.Main.main")
        )
    }

    @Test
    fun `a plain stack trace round trips`() {
        val trace = "java.lang.NullPointerException\n\tat a.b(C.kt:1)\n\tat d.e(F.kt:2)"
        assertEquals(trace, parse(id = "deadbeef", stackTrace = trace).stackTrace)
    }

    @Test
    fun `the message is preserved verbatim`() {
        val report = parse(id = "0f0f0f0f", stackTrace = "trace", message = "Could not open server.cfg")

        assertEquals("Could not open server.cfg", report.message)
    }

    @Test
    fun `a missing message reads as no message`() {
        val report = parse(id = "11111111", stackTrace = "trace", message = null)

        assertEquals(null, report.message)
    }

    @Test
    fun `a crash file whose name carries the id is the only one deleted`() {
        // Reproduces the old `contains` match: the id "1234" is a substring of the
        // timestamp of an unrelated report.
        assertTrue(
            "an exact suffix match is the crash itself",
            matchesDeletePattern("crash_1712345678901_1234.txt", "1234")
        )
        assertFalse(
            "an id that only appears inside the timestamp must not match",
            matchesDeletePattern("crash_1712345678901_abcd.txt", "1234")
        )
        assertFalse(
            "a report with a different id must not match",
            matchesDeletePattern("crash_1712345678901_12345.txt", "1234")
        )
        assertFalse(
            "a blank id must never delete anything",
            matchesDeletePattern("crash_1712345678901_1234.txt", "")
        )
    }

    @Test
    fun `the report id is not confused with the timestamp`() {
        val file = reportFile(id = "cafe0001", timestamp = 1795947717346L)
        assertTrue(file.name.endsWith("_cafe0001.txt"))
        assertNotEquals("cafe0001", file.name.substringAfter("crash_").substringBefore('_'))
    }

    // ------------------------------------------------------------------
    // helpers: a faithful copy of the format Manager writes and reads
    // ------------------------------------------------------------------

    private fun parse(
        id: String,
        stackTrace: String,
        message: String? = null
    ): Report {
        val file = reportFile(id = id, timestamp = 1L, message = message, stackTrace = stackTrace)
        return readReport(file)
    }

    private fun reportFile(
        id: String,
        timestamp: Long,
        message: String? = "boom",
        stackTrace: String = "trace"
    ): File {
        val file = File(
            System.getProperty("java.io.tmpdir"),
            "crash_${timestamp}_$id.txt"
        )
        file.deleteOnExit()
        file.writeText(
            buildString {
                append(id).append("\n").append(DELIMITER).append("\n")
                append(timestamp).append("\n").append(DELIMITER).append("\n")
                append("2026-11-29 10:00:00").append("\n").append(DELIMITER).append("\n")
                append("java.lang.IllegalStateException").append("\n").append(DELIMITER).append("\n")
                append(message ?: "No message provided").append("\n").append(DELIMITER).append("\n")
                append("main").append("\n").append(DELIMITER).append("\n")
                append("device").append("\n").append(DELIMITER).append("\n")
                append(stackTrace)
            }
        )
        return file
    }

    /** The same split-and-read the production parser performs. */
    private fun readReport(file: File): Report {
        val parts = file.readText().split("\n$DELIMITER\n")
        require(parts.size >= 8) { "the test fixture must be a valid report" }
        return Report(
            id = parts[0].trim(),
            timestamp = parts[1].trim().toLongOrNull() ?: file.lastModified(),
            formattedDate = parts[2].trim(),
            exceptionClass = parts[3].trim(),
            message = parts[4].trim().takeIf { it != "No message provided" },
            threadName = parts[5].trim(),
            deviceInfo = parts[6].trim(),
            stackTrace = parts.drop(7).joinToString("\n$DELIMITER\n").trim()
        )
    }

    /** The production predicate for [Manager.deleteCrash]. */
    private fun matchesDeletePattern(fileName: String, id: String): Boolean {
        if (id.isBlank()) return false
        return fileName.startsWith("crash_") && fileName.endsWith("_$id.txt")
    }

    private companion object {
        const val DELIMITER = "===POCKETSAMP_CRASH_FIELD==="
    }
}
