package com.pocketsamp.server.engine_handler.mariadb

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.io.StringWriter
import java.nio.file.Files

class MariaDbBootstrapTest {

    @Test
    fun databaseIsSelectedBeforeTheFirstBootstrapScriptAndScriptOrderIsPreserved() {
        val directory = Files.createTempDirectory("pocketsamp-mariadb-sql").toFile()
        try {
            val systemTables = File(directory, "system.sql").apply { writeText("CREATE TABLE system_marker;") }
            val performanceTables = File(directory, "performance.sql").apply { writeText("CREATE TABLE performance_marker;") }
            val systemData = File(directory, "data.sql").apply { writeText("INSERT INTO system_marker VALUES (1);") }
            val writer = StringWriter()

            writeBootstrapSql(writer, listOf(systemTables, performanceTables, systemData))

            val sql = writer.toString()
            assertTrue(
                sql.startsWith(
                    "CREATE DATABASE IF NOT EXISTS mysql;\nUSE mysql;\nSET @auth_root_socket=NULL;\n\n"
                )
            )
            val systemTableIndex = sql.indexOf("CREATE TABLE system_marker")
            val performanceTableIndex = sql.indexOf("CREATE TABLE performance_marker")
            val systemDataIndex = sql.indexOf("INSERT INTO system_marker")
            assertTrue(systemTableIndex >= 0)
            assertTrue(performanceTableIndex > systemTableIndex)
            assertTrue(systemDataIndex > performanceTableIndex)
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun bundledBootstrapSqlIncludesSystemSchemaBeforeTheTestDatabase() {
        val names = mariaDbBootstrapSqlFiles(File("runtime")).map { it.name }

        assertEquals(
            listOf(
                "mariadb_system_tables.sql",
                "mariadb_performance_tables.sql",
                "mariadb_system_tables_data.sql",
                "fill_help_tables.sql",
                "maria_add_gis_sp_bootstrap.sql",
                "mariadb_sys_schema.sql",
                "mariadb_test_db.sql"
            ),
            names
        )
    }

    @Test
    fun freshExistingAndIncompleteDataDirectoriesAreClassifiedSafely() {
        assertEquals(
            MariaDbDataState.FRESH,
            classifyMariaDbDataState(false, false, existingVersionMatchesBundle = false)
        )
        assertEquals(
            MariaDbDataState.INCOMPLETE,
            classifyMariaDbDataState(true, true, existingVersionMatchesBundle = false)
        )
        assertEquals(
            MariaDbDataState.EXISTING,
            classifyMariaDbDataState(true, true, existingVersionMatchesBundle = true)
        )
        assertEquals(
            MariaDbDataState.EXISTING,
            classifyMariaDbDataState(true, false, existingVersionMatchesBundle = true)
        )
        assertEquals(
            MariaDbDataState.INCOMPLETE,
            classifyMariaDbDataState(false, true, existingVersionMatchesBundle = true)
        )
        assertEquals(
            MariaDbDataState.INCOMPLETE,
            classifyMariaDbDataState(true, false, existingVersionMatchesBundle = false)
        )
        assertEquals(
            MariaDbDataState.INCOMPLETE,
            classifyMariaDbDataState(
                false,
                false,
                existingVersionMatchesBundle = false,
                dataDirectoryHasContents = true
            )
        )
    }

    @Test
    fun onlyTheKnownNoDatabaseSelectedFailureIsEligibleForRecovery() {
        assertTrue(isRecoverableMariaDbBootstrapFailure("ERROR: 1046 No database selected"))
        assertFalse(isRecoverableMariaDbBootstrapFailure("ERROR: 1045 Access denied"))
        assertFalse(isRecoverableMariaDbBootstrapFailure("no database selected"))
    }

    @Test
    fun stagedDatabasePromotionPreservesAnExistingFailedDataDirectory() {
        val directory = Files.createTempDirectory("pocketsamp-mariadb-promotion").toFile()
        try {
            val dataDirectory = File(directory, "data").apply { mkdirs() }
            File(dataDirectory, "previous-user-data.txt").writeText("preserve")
            val stagingDirectory = File(directory, "data.bootstrap").apply { mkdirs() }
            File(stagingDirectory, "initialized.txt").writeText("ready")

            val result = promoteBootstrapDataDirectory(
                stagingDirectory = stagingDirectory,
                dataDirectory = dataDirectory,
                preserveExistingData = true
            )

            assertTrue(result.promoted)
            assertTrue(File(dataDirectory, "initialized.txt").isFile)
            assertTrue(result.preservedDataBackup?.let { File(it, "previous-user-data.txt").isFile } == true)
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun stagedDatabasePromotionRefusesToReplaceUnclassifiedExistingData() {
        val directory = Files.createTempDirectory("pocketsamp-mariadb-conflict").toFile()
        try {
            val dataDirectory = File(directory, "data").apply { mkdirs() }
            val existingFile = File(dataDirectory, "user-data.txt").apply { writeText("keep") }
            val stagingDirectory = File(directory, "data.bootstrap").apply { mkdirs() }
            File(stagingDirectory, "initialized.txt").writeText("ready")

            val result = promoteBootstrapDataDirectory(
                stagingDirectory = stagingDirectory,
                dataDirectory = dataDirectory,
                preserveExistingData = false
            )

            assertFalse(result.promoted)
            assertEquals("keep", existingFile.readText())
            assertFalse(File(dataDirectory, "initialized.txt").exists())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun bootstrapCompletesWhenTheProcessAcceptsSqlAndExitsSuccessfully() = runBlocking {
        val directory = Files.createTempDirectory("pocketsamp-mariadb-process").toFile()
        try {
            val script = File(directory, "system.sql").apply { writeText("CREATE TABLE marker;") }
            val input = ByteArrayOutputStream()
            val process = FakeProcess(input, exitCode = 0, alive = false)

            val result = runBootstrapProcess({ process }, listOf(script))

            assertTrue(result.succeeded)
            assertTrue(
                input.toString(Charsets.UTF_8.name())
                    .startsWith(
                        "CREATE DATABASE IF NOT EXISTS mysql;\nUSE mysql;\nSET @auth_root_socket=NULL;"
                    )
            )
            assertEquals(0, result.exitCode)
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun earlyExitPipeFailureIsReportedAndTheProcessIsDestroyed() = runBlocking {
        val directory = Files.createTempDirectory("pocketsamp-mariadb-pipe").toFile()
        try {
            val script = File(directory, "system.sql").apply { writeText("CREATE TABLE marker;") }
            val brokenPipe = object : OutputStream() {
                override fun write(value: Int) {
                    throw IOException("write failed: EPIPE (Broken pipe)")
                }
            }
            val process = FakeProcess(brokenPipe, exitCode = 1, alive = false)

            val result = runBootstrapProcess({ process }, listOf(script))

            assertFalse(result.succeeded)
            assertEquals(1, result.exitCode)
            assertTrue(result.ioError?.message.orEmpty().contains("EPIPE"))
            assertTrue(process.destroyed)
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun failedProcessLaunchDoesNotLookLikeSuccessfulInitialization() = runBlocking {
        val directory = Files.createTempDirectory("pocketsamp-mariadb-launch").toFile()
        try {
            val script = File(directory, "system.sql").apply { writeText("CREATE TABLE marker;") }

            val result = runBootstrapProcess(
                startProcess = { throw IOException("permission denied") },
                sqlFiles = listOf(script)
            )

            assertFalse(result.succeeded)
            assertNull(result.exitCode)
            assertEquals("permission denied", result.ioError?.message)
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun liveMariaDbBootstrapRunsWhenAnIntegrationRuntimeIsConfigured() = runBlocking {
        val runtimeHomeValue = System.getenv("POCKETSAMP_MARIADB_HOME")
        assumeTrue(
            "Set POCKETSAMP_MARIADB_HOME to a Linux MariaDB runtime to run this integration test",
            !runtimeHomeValue.isNullOrBlank() &&
                System.getProperty("os.name").orEmpty().lowercase().contains("linux")
        )
        val runtimeHome = File(runtimeHomeValue ?: return@runBlocking)
        val daemon = File(runtimeHome, "bin/mariadbd")
        val sqlFiles = mariaDbBootstrapSqlFiles(runtimeHome)
        assumeTrue("MariaDB daemon or bootstrap SQL files are missing", daemon.isFile && sqlFiles.all { it.isFile })

        val directory = Files.createTempDirectory("pocketsamp-live-mariadb").toFile()
        try {
            val dataDirectory = File(directory, "data").apply { mkdirs() }
            val processLog = File(directory, "bootstrap.log")
            val command = listOf(
                daemon.absolutePath,
                "--no-defaults",
                "--bootstrap",
                "--datadir=${dataDirectory.absolutePath}",
                "--basedir=${runtimeHome.absolutePath}",
                "--lc-messages-dir=${File(runtimeHome, "share/mariadb").absolutePath}",
                "--plugin-dir=${File(runtimeHome, "lib/plugin").absolutePath}",
                "--user=root",
                "--log-warnings=0",
                "--max_allowed_packet=8M",
                "--net_buffer_length=16K",
                "--innodb_buffer_pool_size=16M",
                "--innodb_log_buffer_size=2M",
                "--performance_schema=OFF",
                "--skip-grant-tables"
            )
            val result = runBootstrapProcess(
                startProcess = {
                    ProcessBuilder(command)
                        .directory(runtimeHome)
                        .redirectErrorStream(true)
                        .redirectOutput(processLog)
                        .apply {
                            environment()["LD_LIBRARY_PATH"] = listOf(
                                File(runtimeHome, "lib").absolutePath,
                                File(runtimeHome, "lib/plugin").absolutePath
                            ).joinToString(File.pathSeparator)
                        }
                        .start()
                },
                sqlFiles = sqlFiles
            )

            assertTrue(
                "MariaDB bootstrap failed: ${processLog.takeIf { it.isFile }?.readText().orEmpty()}",
                result.succeeded
            )
            assertTrue(File(dataDirectory, "mysql").isDirectory)
        } finally {
            directory.deleteRecursively()
        }
    }

    private class FakeProcess(
        private val stdin: OutputStream,
        private val exitCode: Int,
        private var alive: Boolean
    ) : Process() {
        var destroyed = false
            private set

        override fun getOutputStream(): OutputStream = stdin
        override fun getInputStream() = ByteArrayInputStream(byteArrayOf())
        override fun getErrorStream() = ByteArrayInputStream(byteArrayOf())
        override fun waitFor(): Int {
            alive = false
            return exitCode
        }
        override fun exitValue(): Int {
            if (alive) throw IllegalThreadStateException("process is still running")
            return exitCode
        }
        override fun destroy() {
            destroyed = true
            alive = false
        }
        override fun isAlive(): Boolean = alive
        override fun destroyForcibly(): Process {
            destroy()
            return this
        }
    }
}
