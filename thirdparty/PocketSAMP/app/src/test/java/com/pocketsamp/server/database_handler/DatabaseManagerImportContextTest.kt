package com.pocketsamp.server.database_handler

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Tests for the database-context detection used by `import` so a dump with
 * `CREATE DATABASE` / `USE` statements keeps the portal's active database in
 * sync. Pure JVM: uses the internal helper through the public manager instance
 * created with a dummy provider that is never called.
 */
class DatabaseManagerImportContextTest {

    private val manager = DatabaseManager(
        DatabaseConnectionProvider { _, _, _ -> error("connection is not used by importContextChange") }
    )

    @Test
    fun `USE statement resolves the database name`() {
        assertEquals("pawn", manager.importContextChange("USE `pawn`;"))
        assertEquals("pawn", manager.importContextChange("use pawn;"))
        assertEquals("pawn", manager.importContextChange("USE pawn"))
        assertEquals("my_db", manager.importContextChange("USE `my_db`"))
    }

    @Test
    fun `CREATE DATABASE resolves the created database`() {
        assertEquals("pawnmc", manager.importContextChange("CREATE DATABASE pawnmc;"))
        assertEquals("pawnmc", manager.importContextChange("CREATE DATABASE IF NOT EXISTS `pawnmc`;"))
        assertEquals("pawnmc", manager.importContextChange("create schema if not exists pawnmc"))
    }

    @Test
    fun `other statements do not change the import context`() {
        assertNull(manager.importContextChange("SELECT 1;"))
        assertNull(manager.importContextChange("CREATE TABLE t (id INT);"))
        assertNull(manager.importContextChange("USE TABLE t;"))
        assertNull(manager.importContextChange("INSERT INTO t VALUES (1);"))
    }

    @Test
    fun `statement inside a DELIMITER block is still recognised for its first keyword`() {
        // The importer emits the statement body; USE at the start still changes context.
        assertEquals("pawn", manager.importContextChange("  use pawn  "))
    }
}
