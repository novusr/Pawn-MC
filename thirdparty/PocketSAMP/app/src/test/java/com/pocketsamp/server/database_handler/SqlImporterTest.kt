package com.pocketsamp.server.database_handler

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.StringReader

class SqlImporterTest {

    private fun split(sql: String): List<String> = SqlImporter {}.statements(sql)

    @Test
    fun `semicolon inside a string literal does not split the statement`() {
        val statements = split("INSERT INTO t (v) VALUES ('a;b');\nSELECT 'x;y';")
        assertEquals(2, statements.size)
        assertEquals("INSERT INTO t (v) VALUES ('a;b')", statements[0])
        assertEquals("SELECT 'x;y'", statements[1])
    }

    @Test
    fun `semicolon inside a double-quoted and backtick identifier does not split`() {
        val statements = split("SELECT \"a;b\" FROM `t;1`;")
        assertEquals(1, statements.size)
        assertEquals("SELECT \"a;b\" FROM `t;1`", statements[0])
    }

    @Test
    fun `escaped quotes inside a string literal stay literal`() {
        val statements = split("INSERT INTO t VALUES ('it\\'s; fine');\nSELECT 2;")
        assertEquals(2, statements.size)
        assertEquals("INSERT INTO t VALUES ('it\\'s; fine')", statements[0])
        assertEquals("SELECT 2", statements[1])
    }

    @Test
    fun `doubled quotes inside a string literal stay literal`() {
        val statements = split("INSERT INTO t VALUES ('it''s; fine');\nSELECT 2;")
        assertEquals(2, statements.size)
        assertEquals("INSERT INTO t VALUES ('it''s; fine')", statements[0])
    }

    @Test
    fun `multi-line statement stays one statement`() {
        val statements = split("CREATE TABLE t (\n  id INT,\n  name VARCHAR(20)\n);\nINSERT INTO t VALUES (1, 'a');")
        assertEquals(2, statements.size)
        assertTrue(statements[0].contains("id INT"))
        assertTrue(statements[0].contains("name VARCHAR(20)"))
    }

    @Test
    fun `line comments and block comments are removed`() {
        val statements = split(
            """
            -- full line comment; with semicolon
            # hash comment
            SELECT 1; /* block ; comment */ SELECT 2;
            """.trimIndent()
        )
        assertEquals(2, statements.size)
        assertEquals("SELECT 1", statements[0])
        assertEquals("SELECT 2", statements[1])
    }

    @Test
    fun `inline dash comment only counts when followed by whitespace`() {
        val statements = split("SELECT 1--2;")
        assertEquals(1, statements.size)
        assertEquals("SELECT 1--2", statements[0])
    }

    @Test
    fun `DELIMITER directive supports stored procedures and triggers`() {
        val sql = """
            DELIMITER $$
            CREATE PROCEDURE p()
            BEGIN
              INSERT INTO t VALUES (1);
              INSERT INTO t VALUES (2);
            END$$
            DELIMITER ;
            CALL p();
        """.trimIndent()
        val statements = split(sql)
        assertEquals(2, statements.size)
        assertEquals("CREATE PROCEDURE p()\nBEGIN\n  INSERT INTO t VALUES (1);\n  INSERT INTO t VALUES (2);\nEND", statements[0])
        assertEquals("CALL p()", statements[1])
    }

    @Test
    fun `DELIMITER with trigger body`() {
        val sql = """
            DELIMITER //
            CREATE TRIGGER trg BEFORE INSERT ON t FOR EACH ROW
            BEGIN
              SET NEW.a = 1;
            END//
            DELIMITER ;
            SELECT * FROM t;
        """.trimIndent()
        val statements = split(sql)
        assertEquals(2, statements.size)
        assertTrue(statements[0].startsWith("CREATE TRIGGER trg"))
        assertTrue(statements[0].contains("SET NEW.a = 1;"))
        assertEquals("SELECT * FROM t", statements[1])
    }

    @Test
    fun `CREATE DATABASE and USE statements are kept`() {
        val statements = split("CREATE DATABASE IF NOT EXISTS `pawn`;\nUSE `pawn`;\nCREATE TABLE t (id INT);")
        assertEquals(3, statements.size)
        assertEquals("CREATE DATABASE IF NOT EXISTS `pawn`", statements[0])
        assertEquals("USE `pawn`", statements[1])
        assertEquals("CREATE TABLE t (id INT)", statements[2])
    }

    @Test
    fun `empty and comment-only scripts yield no statements`() {
        assertEquals(emptyList<String>(), split(""))
        assertEquals(emptyList<String>(), split("   \n\n  "))
        assertEquals(emptyList<String>(), split("-- just a comment\n/* and another */"))
    }

    @Test
    fun `invalid or unterminated content is still split safely`() {
        assertEquals(listOf("SELECT 'unterminated"), split("SELECT 'unterminated"))
        assertEquals(listOf("CREATE TABLE t (id INT)"), split("CREATE TABLE t (id INT)"))
    }

    @Test
    fun `import streams from a reader and counts statements`() {
        val collected = mutableListOf<String>()
        val count = SqlImporter { collected.add(it) }.import(StringReader("SELECT 1;\nSELECT 2;"))
        assertEquals(2, count)
        assertEquals(listOf("SELECT 1", "SELECT 2"), collected)
    }

    @Test
    fun `custom delimiter containing a letter does not split inside a word`() {
        val sql = "DELIMITER GO\nSELECT 1 FROM GOTO;\nGO\nSELECT 2;\nGO"
        val statements = split(sql)
        // With a custom delimiter the semicolon stays part of the statement.
        assertEquals(listOf("SELECT 1 FROM GOTO;", "SELECT 2;"), statements)
    }
}
