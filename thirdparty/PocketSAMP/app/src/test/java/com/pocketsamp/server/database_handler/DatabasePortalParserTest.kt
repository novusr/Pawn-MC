package com.pocketsamp.server.database_handler

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DatabasePortalParserTest {

    @Test
    fun `recognises every built-in command case-insensitively`() {
        val expected = listOf(
            "help", "docs", "clear", "status", "import", "export",
            "create", "drop", "use", "tables", "say",
            "refresh", "download", "copy"
        )
        expected.forEach { command ->
            assertTrue(DatabasePortalParser.isKnownCommand(command))
            assertTrue(DatabasePortalParser.isKnownCommand(command.uppercase()))
            assertEquals(command, DatabasePortalParser.resolveCommand(command.uppercase()))
        }
    }

    @Test
    fun `typo aliases resolve to the real command`() {
        assertEquals("clear", DatabasePortalParser.resolveCommand("celar"))
        assertEquals("tables", DatabasePortalParser.resolveCommand("TABEL"))
        assertEquals("drop", DatabasePortalParser.resolveCommand("dropdb"))
    }

    @Test
    fun `SQL and unknown words are not commands`() {
        assertFalse(DatabasePortalParser.isKnownCommand("SELECT * FROM users"))
        assertFalse(DatabasePortalParser.isKnownCommand("CREATE TABLE t (id INT)"))
        assertFalse(DatabasePortalParser.isKnownCommand("DROP TABLE t"))
        assertFalse(DatabasePortalParser.isKnownCommand("CREATE DATABASE pawn"))
        assertNull(DatabasePortalParser.resolveCommand("select"))
        assertNull(DatabasePortalParser.resolveCommand("drop table users"))
        // Built-in forms keep dispatching to the portal command.
        assertEquals("create", DatabasePortalParser.resolveCommand("create pawnmc"))
        assertEquals("drop", DatabasePortalParser.resolveCommand("drop pawnmc"))
        assertEquals("use", DatabasePortalParser.resolveCommand("use pawnmc"))
        assertNull(DatabasePortalParser.resolveCommand("use `a` ;"))
        assertTrue(DatabasePortalParser.isSqlPassthrough("SELECT 1"))
    }

    @Test
    fun `normalizeDatabaseName strips backticks and trailing semicolon`() {
        assertEquals("pawnmc", DatabasePortalParser.normalizeDatabaseName("pawnmc;"))
        assertEquals("pawnmc", DatabasePortalParser.normalizeDatabaseName("`pawnmc`"))
        assertEquals("pawnmc", DatabasePortalParser.normalizeDatabaseName("`pawnmc`;"))
    }

    @Test
    fun `tokenizer honours single and double quotes`() {
        assertEquals(
            listOf("say", "hello world"),
            DatabasePortalParser.tokenize("say \"hello world\"")
        )
        assertEquals(
            listOf("say", "it's ok"),
            DatabasePortalParser.tokenize("say 'it\\'s ok'")
        )
        assertEquals(
            listOf("say", "it's ok"),
            DatabasePortalParser.tokenize("say \"it's ok\"")
        )
        assertEquals(
            listOf("create", "my_db"),
            DatabasePortalParser.tokenize("  create   my_db  ")
        )
    }

    @Test
    fun `tokenizer rejects an unterminated quote`() {
        assertNull(DatabasePortalParser.tokenize("say \"hello"))
        assertNull(DatabasePortalParser.tokenize("say 'hello"))
    }

    @Test
    fun `database name validation rejects injection and invalid shapes`() {
        assertTrue(DatabasePortalParser.isValidDatabaseName("pawnmc"))
        assertTrue(DatabasePortalParser.isValidDatabaseName("db_2"))
        assertFalse(DatabasePortalParser.isValidDatabaseName(""))
        assertFalse(DatabasePortalParser.isValidDatabaseName("db; DROP DATABASE x"))
        assertFalse(DatabasePortalParser.isValidDatabaseName("db name"))
        assertFalse(DatabasePortalParser.isValidDatabaseName("db`x"))
        assertFalse(DatabasePortalParser.isValidDatabaseName("a".repeat(65)))
    }

    @Test
    fun `suggestions offer matching commands then SQL keywords`() {
        assertEquals(
            listOf("status"),
            DatabasePortalParser.suggestions("st")
        )
        assertTrue(DatabasePortalParser.suggestions("sel").contains("SELECT"))
        assertEquals(emptyList<String>(), DatabasePortalParser.suggestions("CREATE T"))
    }

    @Test
    fun `command grid lays out three suggestions per row`() {
        val grid = DatabasePortalParser.commandGrid()
        assertEquals(9, grid.size)
        assertEquals(3, DatabasePortalParser.SUGGESTION_COLUMNS)
        assertTrue(grid.contains("docs"))
        assertTrue(grid.contains("export"))
        assertTrue(grid.contains("status"))
    }

    @Test
    fun `near-miss hints find close commands`() {
        assertTrue(DatabasePortalParser.nearMisses("tabels").contains("tables"))
        assertTrue(DatabasePortalParser.nearMisses("statsu").contains("status"))
        assertTrue(DatabasePortalParser.nearMisses("expor").contains("export"))
        assertTrue(DatabasePortalParser.nearMisses("zzzzzz").isEmpty())
    }

    @Test
    fun `help text is English only`() {
        val help = DatabasePortalParser.commandHelp()
        assertTrue(help.contains("docs"))
        assertTrue(help.contains("say"))
        assertTrue(help.contains("export"))
        assertTrue(help.contains("Examples"))
    }

    @Test
    fun `query detection identifies read-only statements`() {
        assertTrue(DatabasePortalParser.looksLikeQuery("SHOW TABLES"))
        assertTrue(DatabasePortalParser.looksLikeQuery("select * from `t`"))
        assertFalse(DatabasePortalParser.looksLikeQuery("INSERT INTO t VALUES (1)"))
        assertFalse(DatabasePortalParser.looksLikeQuery("DROP TABLE t"))
        assertEquals("SELECT", DatabasePortalParser.firstSqlKeyword("  select 1"))
    }

    @Test
    fun `active database prefers the persisted use then test2 then the first database`() {
        assertEquals(
            "my_db",
            DatabasePortalParser.resolveActiveDatabase(listOf("test2", "my_db"), "my_db")
        )
        assertEquals(
            "test2",
            DatabasePortalParser.resolveActiveDatabase(listOf("test2", "my_db"), null)
        )
        assertEquals(
            "test2",
            DatabasePortalParser.resolveActiveDatabase(listOf("test2", "my_db"), "deleted_db")
        )
        assertEquals(
            "other",
            DatabasePortalParser.resolveActiveDatabase(listOf("other"), null)
        )
        assertNull(DatabasePortalParser.resolveActiveDatabase(emptyList(), "my_db"))
    }
}
