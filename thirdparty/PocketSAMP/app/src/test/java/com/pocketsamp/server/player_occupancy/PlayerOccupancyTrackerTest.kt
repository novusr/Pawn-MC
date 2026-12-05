package com.pocketsamp.server.player_occupancy

import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Simulates the PocketSAMP console: lines are appended to `server_log.txt`
 * exactly like the running engine does, then [PlayerOccupancyTracker.inspect]
 * is invoked (the same call the 120-second poller makes) and the test checks
 * how many grid cells turned blue or back to grey.
 */
class PlayerOccupancyTrackerTest {

    private lateinit var root: File
    private lateinit var serverDir: File
    private lateinit var stateFile: File
    private lateinit var logFile: File
    private lateinit var tracker: PlayerOccupancyTracker

    @Before
    fun setUp() {
        root = Files.createTempDirectory("pocketsamp-occupancy").toFile()
        serverDir = File(root, "server").apply { mkdirs() }
        stateFile = File(root, "state.json")
        logFile = File(serverDir, "server_log.txt")
        tracker = PlayerOccupancyTracker(serverDir, stateFile)
    }

    @After
    fun tearDown() {
        root.deleteRecursively()
    }

    // ----- console simulation helpers -------------------------------------

    /** The engine writes one line + newline each time; exactly how the console appends. */
    private fun consoleAppend(line: String) {
        RandomAccessFile(logFile, "rw").use { raf ->
            raf.seek(raf.length())
            raf.write((line + "\n").toByteArray(Charsets.UTF_8))
        }
    }

    /** Several console lines in one burst, like a busy connection wave. */
    private fun consoleAppendAll(lines: List<String>) {
        lines.forEach { consoleAppend(it) }
    }

    private fun writeConfig(maxPlayers: Int?) {
        val content = buildString {
            appendLine("# generated server.cfg")
            appendLine("hostname Squirrel Server")
            appendLine("port 7777")
            if (maxPlayers != null) appendLine("maxplayers $maxPlayers")
            appendLine("gamemode0 blank")
        }
        File(serverDir, "server.cfg").writeText(content)
    }

    // ----- JOIN increments the blue cells ----------------------------------

    @Test
    fun `one join event turns exactly one grey cell blue`() {
        writeConfig(maxPlayers = 20)
        val first = tracker.inspect()
        assertEquals(0, first.active)
        assertEquals(20, first.max)
        assertEquals(0, first.occupiedCells)
        assertEquals(20, first.freeCells)

        consoleAppend("[join] Socket has joined the server (0:127.0.0.1)")
        val after = tracker.inspect()

        assertEquals(1, after.active)
        assertEquals(1, after.occupiedCells)
        assertEquals(19, after.freeCells)
        // First cell blue, the other nineteen still grey.
        assertTrue(after.slots[0])
        assertEquals(19, after.slots.count { !it })
    }

    @Test
    fun `five joins and two valid parts show three blue cells as in the spec example`() {
        writeConfig(maxPlayers = 20)
        consoleAppendAll(
            listOf(
                "[join] A has joined the server (0:1)",
                "[join] B has joined the server (0:2)",
                "[part] A has left the server (0:1)",
                "[join] C has joined the server (0:3)",
                "[join] D has joined the server (0:4)",
                "[part] B has left the server (0:2)",
                "[join] E has joined the server (0:5)"
            )
        )
        val snapshot = tracker.inspect()

        assertEquals(3, snapshot.active)
        assertEquals(3, snapshot.occupiedCells)
        assertEquals(17, snapshot.freeCells)
        assertEquals(3, snapshot.slots.count { it })
        assertEquals(20, snapshot.slots.size)
        // Chronology respected: exactly the first three cells are blue.
        assertTrue(snapshot.slots.take(3).all { it })
        assertTrue(snapshot.slots.drop(3).none { it })
    }

    @Test
    fun `subsequent joins keep adding cells one by one`() {
        writeConfig(maxPlayers = 20)
        consoleAppend("[join] A has joined the server (0:1)")
        assertEquals(1, tracker.inspect().active)
        consoleAppend("[join] B has joined the server (0:2)")
        assertEquals(2, tracker.inspect().active)
        consoleAppend("[join] C has joined the server (0:3)")
        val third = tracker.inspect()
        assertEquals(3, third.active)
        assertEquals(3, third.occupiedCells)
        assertEquals(17, third.freeCells)
    }

    // ----- PART decrements the blue cells ----------------------------------

    @Test
    fun `part event turns one blue cell back to grey`() {
        writeConfig(maxPlayers = 20)
        consoleAppendAll(listOf("[join] A has joined the server (0:1)", "[join] B has joined the server (0:2)"))
        assertEquals(2, tracker.inspect().active)

        consoleAppend("[part] A has left the server (0:1)")
        val after = tracker.inspect()

        assertEquals(1, after.active)
        assertEquals(1, after.occupiedCells)
        assertEquals(19, after.freeCells)
        assertTrue(after.slots[0])
        assertFalse(after.slots[1])
    }

    @Test
    fun `part without has left is never counted`() {
        writeConfig(maxPlayers = 20)
        consoleAppendAll(
            listOf(
                "[join] A has joined the server (0:1)",
                "[join] B has joined the server (0:2)"
            )
        )
        assertEquals(2, tracker.inspect().active)

        // Unrelated [part] messages must not remove any blue cell.
        consoleAppend("[part] kick reason: ban list refreshed")
        consoleAppend("[part] something else entirely")

        val after = tracker.inspect()
        assertEquals(2, after.active)
        assertEquals(2, after.occupiedCells)
    }

    @Test
    fun `active count never becomes negative even with more parts than joins`() {
        writeConfig(maxPlayers = 20)
        consoleAppend("[part] A has left the server (0:1)")
        consoleAppend("[part] B has left the server (0:2)")
        consoleAppend("[part] C has left the server (0:3)")

        val snapshot = tracker.inspect()
        assertEquals(0, snapshot.active)
        assertEquals(0, snapshot.occupiedCells)
        assertEquals(20, snapshot.freeCells)
    }

    @Test
    fun `random join noise such as other tags or kick lines is ignored`() {
        writeConfig(maxPlayers = 20)
        consoleAppendAll(
            listOf(
                "I couldn't load the gamemode script",
                "[join2] fake doubled tag",
                "[Part] wrong case without bracket start",
                "joining player 3",
                "partially related text"
            )
        )
        assertEquals(0, tracker.inspect().active)
    }

    // ----- maxplayers from server.cfg --------------------------------------

    @Test
    fun `grid follows the configured maxplayers value`() {
        writeConfig(maxPlayers = 5)
        val snapshot = tracker.inspect()
        assertEquals(5, snapshot.slots.size)
        assertEquals(5, snapshot.max)
    }

    @Test
    fun `maxplayers with extra whitespace between key and value is accepted`() {
        val config = File(serverDir, "server.cfg")
        config.writeText("maxplayers      20\n")
        assertEquals(20, tracker.readMaxPlayers())
    }

    @Test
    fun `maxplayers comments and duplicate keys keep the last valid value`() {
        val config = File(serverDir, "server.cfg")
        config.writeText(
            """
            # maxplayers 99
            maxplayers 10
            maxplayers 20
            """.trimIndent()
        )
        assertEquals(20, tracker.readMaxPlayers())
    }

    @Test
    fun `missing maxplayers falls back to zero cells and never crashes`() {
        writeConfig(maxPlayers = null)
        consoleAppend("[join] A has joined the server (0:1)")
        val snapshot = tracker.inspect()
        assertEquals(0, snapshot.max)
        assertTrue(snapshot.slots.isEmpty())
    }

    @Test
    fun `invalid maxplayers text is ignored gracefully`() {
        File(serverDir, "server.cfg").writeText("maxplayers abc\n")
        assertNull(tracker.readMaxPlayers())
        // Even with joins the grid stays empty rather than crashing.
        consoleAppend("[join] A has joined the server (0:1)")
        assertTrue(tracker.inspect().slots.isEmpty())
    }

    @Test
    fun `unreadable server cfg is handled gracefully`() {
        // Point the tracker at a folder without the file at all.
        val empty = File(root, "no-config").apply { mkdirs() }
        val t = PlayerOccupancyTracker(empty, stateFile)
        assertNull(t.readMaxPlayers())
    }

    // ----- capacity clamping ------------------------------------------------

    @Test
    fun `join count never exceeds the configured capacity`() {
        writeConfig(maxPlayers = 2)
        consoleAppendAll(
            listOf(
                "[join] A has joined the server (0:1)",
                "[join] B has joined the server (0:2)",
                "[join] C has joined the server (0:3)",
                "[join] D has joined the server (0:4)"
            )
        )
        val snapshot = tracker.inspect()
        assertEquals(2, snapshot.active)
        assertEquals(2, snapshot.occupiedCells)
        assertEquals(0, snapshot.freeCells)
        assertEquals(2, snapshot.slots.size)
    }

    @Test
    fun `shrinking capacity clamps the existing count`() {
        writeConfig(maxPlayers = 10)
        consoleAppendAll(
            listOf(
                "[join] A has joined the server (0:1)",
                "[join] B has joined the server (0:2)",
                "[join] C has joined the server (0:3)"
            )
        )
        assertEquals(3, tracker.inspect().active)

        // Server configuration reduced: capacity refresh happens on next inspect.
        writeConfig(maxPlayers = 2)
        val snapshot = tracker.inspect()
        assertEquals(2, snapshot.max)
        assertEquals(2, snapshot.active)
        assertEquals(2, snapshot.occupiedCells)
        assertEquals(2, snapshot.slots.size)
    }

    @Test
    fun `growing capacity grows the grid and keeps the count`() {
        writeConfig(maxPlayers = 2)
        consoleAppend("[join] A has joined the server (0:1)")
        assertEquals(2, tracker.inspect().slots.size)

        writeConfig(maxPlayers = 20)
        val snapshot = tracker.inspect()
        assertEquals(20, snapshot.max)
        assertEquals(20, snapshot.slots.size)
        assertEquals(1, snapshot.active)
        assertEquals(1, snapshot.occupiedCells)
    }

    // ----- incremental reading and persistence -------------------------------

    @Test
    fun `already processed lines are never counted twice`() {
        writeConfig(maxPlayers = 20)
        consoleAppendAll(listOf("[join] A has joined the server (0:1)", "[join] B has joined the server (0:2)"))
        assertEquals(2, tracker.inspect().active)

        // No new console output: repeated inspections keep the same count.
        assertEquals(2, tracker.inspect().active)
        assertEquals(2, tracker.inspect().active)
        assertEquals(2, tracker.inspect().occupiedCells)
    }

    @Test
    fun `state file stores count offset capacity and inspection time`() {
        writeConfig(maxPlayers = 20)
        consoleAppend("[join] A has joined the server (0:1)")
        tracker.inspect()

        val state = tracker.loadState()
        assertNotNull(state)
        assertEquals(1, state!!.active)
        assertEquals(20, state.maxPlayers)
        assertTrue("offset must cover the appended line", state.offset > 0L)
        assertTrue(state.lastInspectionMs > 0L)
    }

    @Test
    fun `resume from persisted offset does not recount history`() {
        writeConfig(maxPlayers = 20)
        consoleAppendAll(listOf("[join] A has joined the server (0:1)", "[join] B has joined the server (0:2)"))
        assertEquals(2, tracker.inspect().active)

        // Simulate an application restart: a brand-new tracker over the same
        // folder with the same state file must resume, not recount.
        val restarted = PlayerOccupancyTracker(serverDir, stateFile)
        assertEquals(2, restarted.inspect().active)
        assertEquals(2, restarted.inspect().occupiedCells)
    }

    @Test
    fun `reconstruction on first initialization replays history chronologically`() {
        writeConfig(maxPlayers = 20)
        consoleAppendAll(
            listOf(
                "[join] A has joined the server (0:1)",
                "[join] B has joined the server (0:2)",
                "[part] A has left the server (0:1)"
            )
        )
        // A fresh tracker with no state file at all reconstructs from history.
        val fresh = PlayerOccupancyTracker(serverDir, File(root, "fresh-state.json"))
        val snapshot = fresh.inspect()
        assertEquals(1, snapshot.active)
        assertEquals(1, snapshot.occupiedCells)
        assertEquals(19, snapshot.freeCells)
    }

    // ----- incomplete trailing line ------------------------------------------

    @Test
    fun `incomplete trailing line is not processed until the newline arrives`() {
        writeConfig(maxPlayers = 20)

        // The engine is mid-write: a join without its newline yet.
        RandomAccessFile(logFile, "rw").use { raf ->
            raf.seek(raf.length())
            raf.write("[join] Socket has joined the serv".toByteArray(Charsets.UTF_8))
        }
        assertEquals(0, tracker.inspect().active)
        assertEquals(0, tracker.inspect().occupiedCells)

        // The console finishes the line.
        RandomAccessFile(logFile, "rw").use { raf ->
            raf.seek(raf.length())
            raf.write("er (0:127.0.0.1)\n".toByteArray(Charsets.UTF_8))
        }
        val snapshot = tracker.inspect()
        assertEquals(1, snapshot.active)
        assertEquals(1, snapshot.occupiedCells)
    }

    @Test
    fun `offset never advances past an incomplete line`() {
        writeConfig(maxPlayers = 20)
        // First write a complete line so a baseline state with a real offset exists.
        consoleAppend("[join] A has joined the server (0:1)")
        tracker.inspect()
        val before = tracker.loadState()
        assertNotNull(before)
        assertTrue(before!!.offset > 0L)

        // The engine is mid-write on the next line.
        RandomAccessFile(logFile, "rw").use { raf ->
            raf.seek(raf.length())
            raf.write("[join] B has joined the serv".toByteArray(Charsets.UTF_8))
        }
        val after = tracker.inspect()

        // The partial line stays unprocessed: count unchanged, offset unchanged.
        assertEquals(1, after.active)
        assertEquals(1, after.occupiedCells)
        assertEquals(before.offset, tracker.loadState()!!.offset)
    }

    // ----- missing, empty and failing files ----------------------------------

    @Test
    fun `missing log file keeps state and does not crash`() {
        writeConfig(maxPlayers = 20)
        consoleAppend("[join] A has joined the server (0:1)")
        assertEquals(1, tracker.inspect().active)

        logFile.delete()
        val snapshot = tracker.inspect()
        assertEquals(1, snapshot.active)
        assertEquals(1, snapshot.occupiedCells)
    }

    @Test
    fun `empty log file is handled gracefully`() {
        writeConfig(maxPlayers = 20)
        logFile.writeText("")
        val snapshot = tracker.inspect()
        assertEquals(0, snapshot.active)
        assertEquals(20, snapshot.max)
    }

    @Test
    fun `temporarily inaccessible log keeps the previous offset`() {
        writeConfig(maxPlayers = 20)
        consoleAppend("[join] A has joined the server (0:1)")
        tracker.inspect()
        val savedOffset = tracker.loadState()!!.offset
        assertTrue(savedOffset > 0)

        // Simulate an access failure by removing the file, then restoring the
        // exact same content: the offset must still be valid, no recount.
        val content = logFile.readText()
        logFile.delete()
        assertEquals(1, tracker.inspect().active)
        logFile.writeText(content)

        val snapshot = tracker.inspect()
        assertEquals(1, snapshot.active)
        assertEquals(savedOffset, tracker.loadState()!!.offset)
    }

    // ----- truncation and rotation --------------------------------------------

    @Test
    fun `log truncation resyncs safely instead of continuing at a stale offset`() {
        writeConfig(maxPlayers = 20)
        consoleAppendAll(listOf("[join] A has joined the server (0:1)", "[join] B has joined the server (0:2)"))
        assertEquals(2, tracker.inspect().active)

        // The engine restarted and the log was truncated.
        logFile.writeText("")
        assertEquals(0, tracker.inspect().active)
        assertEquals(0, tracker.inspect().occupiedCells)
        assertEquals(0L, tracker.loadState()!!.offset)
    }

    @Test
    fun `replaced shorter log resyncs and counts the new content only`() {
        writeConfig(maxPlayers = 20)
        consoleAppendAll(
            listOf(
                "[join] A has joined the server (0:1)",
                "[join] B has joined the server (0:2)",
                "[join] C has joined the server (0:3)"
            )
        )
        assertEquals(3, tracker.inspect().active)

        // Rotation: a brand new, shorter log appears.
        logFile.writeText("[join] New has joined the server (0:1)\n")
        val snapshot = tracker.inspect()
        assertEquals(1, snapshot.active)
        assertEquals(1, snapshot.occupiedCells)
    }

    // ----- snapshot integrity --------------------------------------------------

    @Test
    fun `blue cell count always equals active count and grey equals the rest`() {
        writeConfig(maxPlayers = 6)
        val joins = (1..4).map { index -> "[join] P$index has joined the server (0:$index)" }
        consoleAppendAll(joins)
        var snapshot = tracker.inspect()
        assertEquals(4, snapshot.active)
        assertEquals(4, snapshot.occupiedCells)
        assertEquals(2, snapshot.freeCells)

        consoleAppend("[part] P1 has left the server (0:1)")
        consoleAppend("[part] P2 has left the server (0:2)")
        snapshot = tracker.inspect()
        assertEquals(2, snapshot.active)
        assertEquals(2, snapshot.occupiedCells)
        assertEquals(4, snapshot.freeCells)
        assertEquals(6, snapshot.slots.size)
    }

    @Test
    fun `crlf line endings from the console are handled`() {
        writeConfig(maxPlayers = 20)
        RandomAccessFile(logFile, "rw").use { raf ->
            raf.seek(raf.length())
            raf.write("[join] A has joined the server (0:1)\r\n".toByteArray(Charsets.UTF_8))
            raf.write("[part] A has left the server (0:1)\r\n".toByteArray(Charsets.UTF_8))
        }
        assertEquals(0, tracker.inspect().active)
    }

    @Test
    fun `burst of many console events within one poll tick is counted correctly`() {
        writeConfig(maxPlayers = 50)
        val events = mutableListOf<String>()
        repeat(10) { index ->
            events.add("[join] P$index has joined the server (0:$index)")
        }
        repeat(4) { index -> events.add("[part] P$index has left the server (0:$index)") }
        consoleAppendAll(events)

        val snapshot = tracker.inspect()
        assertEquals(6, snapshot.active)
        assertEquals(6, snapshot.occupiedCells)
        assertEquals(44, snapshot.freeCells)
    }
}
