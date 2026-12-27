package com.pocketsamp.server.database_handler

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.StringWriter

class SqlExporterTest {

    @Test
    fun `identifier quoting doubles embedded backticks`() {
        assertEquals("`plain`", SqlExporter.quoteIdentifier("plain"))
        assertEquals("`weird``name`", SqlExporter.quoteIdentifier("weird`name"))
    }

    @Test
    fun `string literal escapes quotes backslashes newlines and NUL`() {
        assertEquals("'simple'", SqlExporter.sqlLiteral("simple"))
        assertEquals("'it\\'s'", SqlExporter.sqlLiteral("it's"))
        assertEquals("'a\\\\b'", SqlExporter.sqlLiteral("a\\b"))
        assertEquals("'line1\\nline2'", SqlExporter.sqlLiteral("line1\nline2"))
        assertEquals("'cr\\r'", SqlExporter.sqlLiteral("cr\r"))
        assertEquals("'nul\\0'", SqlExporter.sqlLiteral("nul\u0000"))
    }

    @Test
    fun `null becomes SQL NULL`() {
        assertEquals("NULL", SqlExporter.sqlLiteral(null))
        assertEquals("NULL", SqlExporter.binaryLiteral(null))
    }

    @Test
    fun `binary values are rendered as hex literals`() {
        assertEquals("X''", SqlExporter.binaryLiteral(byteArrayOf()))
        assertEquals("X'00FF7F'", SqlExporter.binaryLiteral(byteArrayOf(0, -1, 127)))
    }

    @Test
    fun `binary column types are detected by name or sql type`() {
        assertTrue(SqlExporter.isBinaryType("BLOB", null))
        assertTrue(SqlExporter.isBinaryType("varbinary", null))
        assertTrue(SqlExporter.isBinaryType(null, -3))
        assertFalse(SqlExporter.isBinaryType("VARCHAR", 12))
        assertFalse(SqlExporter.isBinaryType("INT", 4))
    }

    @Test
    fun `schema-only dump contains table structure but no INSERT`() {
        val out = StringWriter()
        val exporter = SqlExporter(out)
        exporter.writeHeader("10.4.3")
        exporter.writeDatabaseHeader("pawn")
        exporter.writeTableCreate("users", "CREATE TABLE `users` (`id` int)")
        exporter.writeFooter()
        exporter.flush()

        val text = out.toString()
        assertTrue(text.contains("CREATE DATABASE IF NOT EXISTS `pawn`"))
        assertTrue(text.contains("USE `pawn`"))
        assertTrue(text.contains("DROP TABLE IF EXISTS `users`"))
        assertTrue(text.contains("CREATE TABLE `users` (`id` int);"))
        assertFalse(text.contains("INSERT INTO"))
        assertTrue(text.contains("SET FOREIGN_KEY_CHECKS=0"))
        assertTrue(text.contains("SET FOREIGN_KEY_CHECKS=1"))
    }

    @Test
    fun `schema plus data writes batched INSERT statements`() {
        val out = StringWriter()
        val exporter = SqlExporter(out, batchSize = 2)
        exporter.writeRows(
            "users",
            listOf("id", "name"),
            listOf(
                listOf("1", "'Alice'"),
                listOf("2", "'Bob'")
            )
        )
        exporter.flush()

        val text = out.toString()
        assertTrue(text.contains("INSERT INTO `users` (`id`, `name`) VALUES"))
        assertTrue(text.contains("(1, 'Alice')"))
        assertTrue(text.contains("(2, 'Bob')"))
    }

    @Test
    fun `rows with NULL columns are written as NULL`() {
        val out = StringWriter()
        SqlExporter(out).writeRows("t", listOf("a", "b"), listOf(listOf("'x'", null)))
        assertTrue(out.toString().contains("('x', NULL)"))
    }

    @Test
    fun `empty table emits no INSERT`() {
        val out = StringWriter()
        SqlExporter(out).writeRows("t", listOf("a"), emptyList())
        assertEquals("", out.toString())
    }

    @Test
    fun `system databases are excluded from all-databases export`() {
        assertTrue(SqlExporter.SYSTEM_DATABASES.contains("mysql"))
        assertTrue(SqlExporter.SYSTEM_DATABASES.contains("information_schema"))
        assertTrue(SqlExporter.SYSTEM_DATABASES.contains("performance_schema"))
        assertTrue(SqlExporter.SYSTEM_DATABASES.contains("sys"))
        assertFalse(SqlExporter.SYSTEM_DATABASES.contains("pawn"))
    }

    @Test
    fun `default export filename uses the database name`() {
        assertEquals("pawn-export.sql", SqlExporter.defaultFileName("pawn"))
        assertEquals("all-databases-export.sql", SqlExporter.defaultFileName(null))
    }

    @Test
    fun `writer failure propagates so the caller can report it`() {
        val failing = object : java.io.Writer() {
            override fun write(cbuf: CharArray, off: Int, len: Int) {
                throw java.io.IOException("disk full")
            }
            override fun flush() {}
            override fun close() {}
        }
        val exporter = SqlExporter(failing)
        val error = runCatching { exporter.writeHeader("10.4.3") }.exceptionOrNull()
        assertTrue(error is java.io.IOException)
        assertEquals("disk full", error?.message)
    }

    @Test
    fun `splitScript round-trips a generated dump back into statements`() {
        val out = StringWriter()
        val exporter = SqlExporter(out)
        exporter.writeHeader("10.4.3")
        exporter.writeDatabaseHeader("pawn")
        exporter.writeTableCreate("t", "CREATE TABLE `t` (`id` int, `note` varchar(20))")
        exporter.writeRows(
            "t",
            listOf("id", "note"),
            listOf(listOf("1", SqlExporter.sqlLiteral("a;b")), listOf("2", "NULL"))
        )
        exporter.writeFooter()
        exporter.flush()

        val statements = mutableListOf<String>()
        SqlImporter { statements.add(it) }.import(out.toString().reader())
        // SET statements, CREATE DATABASE, USE, DROP/CREATE table, INSERT, final SET
        assertTrue(statements.any { it.startsWith("INSERT INTO `t`") })
        assertTrue(statements.any { it == "CREATE DATABASE IF NOT EXISTS `pawn`" })
        assertTrue(statements.any { it == "USE `pawn`" })
        assertTrue(statements.any { it.contains("'a;b'") })
    }

    @Test
    fun `options default to schema plus data for the active database`() {
        assertTrue(SqlExporter.Options.SCHEMA_AND_DATA.includeData)
        assertFalse(SqlExporter.Options.SCHEMA_ONLY.includeData)
        assertFalse(SqlExporter.Options.SCHEMA_AND_DATA.allDatabases)
    }

    @Test
    fun `view definition uses DROP VIEW and a CREATE VIEW`() {
        val out = StringWriter()
        SqlExporter(out).writeViewCreate("v_users", "CREATE VIEW `v_users` AS SELECT id FROM `users`")
        val text = out.toString()
        assertTrue(text.contains("DROP VIEW IF EXISTS `v_users`;"))
        assertTrue(text.contains("CREATE VIEW `v_users` AS SELECT id FROM `users`;"))
        assertFalse(text.contains("DROP TABLE"))
    }

    @Test
    fun `trigger definition is wrapped in DELIMITER and round-trips through the importer`() {
        val out = StringWriter()
        val create = "CREATE TRIGGER `trg` BEFORE INSERT ON `t` FOR EACH ROW\nBEGIN\n  SET NEW.a = 1;\nEND"
        SqlExporter(out).writeRoutineObject("TRIGGER", "trg", create)

        val statements = mutableListOf<String>()
        SqlImporter { statements.add(it) }.import(out.toString().reader())
        assertEquals(2, statements.size)
        assertEquals("DROP TRIGGER IF EXISTS `trg`", statements[0])
        assertTrue(statements[1].startsWith("CREATE TRIGGER `trg`"))
        assertTrue(statements[1].contains("SET NEW.a = 1;"))
    }

    @Test
    fun `event definition is wrapped in DELIMITER`() {
        val out = StringWriter()
        val create = "CREATE EVENT `ev` ON SCHEDULE EVERY 1 DAY DO DELETE FROM `t`"
        SqlExporter(out).writeRoutineObject("EVENT", "ev", create)
        val text = out.toString()
        assertTrue(text.contains("DROP EVENT IF EXISTS `ev`;"))
        assertTrue(text.contains("DELIMITER //"))
        assertTrue(text.contains("DELIMITER ;"))
    }
}
