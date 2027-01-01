package com.pocketsamp.server.database_handler

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DatabaseBackupStoreTest {

    @Test
    fun `backup location is Documents PawnMC storage database`() {
        val documents = File("/storage/emulated/0/Documents/PawnMC")
        assertEquals(
            File(documents, "storage/database"),
            DatabaseBackupStore.databaseFolder(documents)
        )
        assertEquals(
            File(documents, "storage/database/pocketsamp_backup.sql"),
            DatabaseBackupStore.backupFile(documents)
        )
    }

    @Test
    fun `hasBackup is true only for a non-empty rolling backup file`() {
        val root = File(System.getProperty("java.io.tmpdir"), "pocketsamp-backup-${System.nanoTime()}")
        try {
            assertFalse(DatabaseBackupStore.hasBackup(root))
            val folder = DatabaseBackupStore.databaseFolder(root).apply { mkdirs() }
            val file = DatabaseBackupStore.backupFile(root)
            file.writeText("")
            assertFalse(DatabaseBackupStore.hasBackup(root))
            file.writeText("CREATE TABLE t (id INT);")
            assertTrue(DatabaseBackupStore.hasBackup(root))
            assertTrue(DatabaseBackupStore.deleteBackup(root))
            assertFalse(DatabaseBackupStore.hasBackup(root))
            assertTrue(folder.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `replaceBackupFrom overwrites the previous rolling backup`() {
        val root = File(System.getProperty("java.io.tmpdir"), "pocketsamp-replace-${System.nanoTime()}")
        try {
            val source = File(root, "new.sql").apply { parentFile.mkdirs(); writeText("new content") }
            val backup = DatabaseBackupStore.backupFile(root)!!
            backup.parentFile?.mkdirs()
            backup.writeText("old content")

            assertTrue(DatabaseBackupStore.replaceBackupFrom(root, source))
            assertEquals("new content", DatabaseBackupStore.backupFile(root)!!.readText())
        } finally {
            root.deleteRecursively()
        }
    }
}