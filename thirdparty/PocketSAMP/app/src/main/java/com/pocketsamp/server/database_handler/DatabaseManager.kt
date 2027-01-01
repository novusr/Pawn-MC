package com.pocketsamp.server.database_handler

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.Reader
import java.io.Writer
import java.sql.Connection
import java.sql.DriverManager
import java.sql.SQLException

internal fun interface DatabaseConnectionProvider {
    fun connect(url: String, user: String, password: String): Connection
}

data class DatabaseConnectionStatus(
    val available: Boolean,
    val failureReason: String? = null
)

data class QueryResult(
    val columns: List<String> = emptyList(),
    val rows: List<List<String>> = emptyList(),
    val affectedRows: Int = 0,
    val isSelect: Boolean = false,
    val error: String? = null,
    /** Rows beyond [SELECT_ROW_LIMIT] that were not fetched into [rows]. */
    val omittedRows: Int = 0,
    /** Wall-clock duration of the query in milliseconds. */
    val durationMs: Long = 0L
)

/**
 * Column metadata handed to [SqlExporter] together with each row.
 */
data class ExportedColumn(
    val name: String,
    val typeName: String,
    val sqlType: Int,
    val binary: Boolean
)

/**
 * Per-operation progress reported by import and export.
 */
sealed class DatabaseOperationEvent {
    data class ImportStatement(val index: Int, val sql: String) : DatabaseOperationEvent()
    /**
     * The import context (`USE <db>` or `CREATE DATABASE <db>` executed by the
     * script) changed; the UI syncs its active database from this.
     */
    data class ImportContext(val database: String) : DatabaseOperationEvent()
    data class ImportFinished(val statements: Int) : DatabaseOperationEvent()
    data class ExportTable(val database: String, val table: String, val rows: Long) : DatabaseOperationEvent()
    data class ExportFinished(val databases: Int, val tables: Int, val rows: Long) : DatabaseOperationEvent()
}

/**
 * Single JDBC access point for the local MariaDB (root, no password) used by
 * the Database Portal.
 */
class DatabaseManager internal constructor(
    private val connectionProvider: DatabaseConnectionProvider
) {

    constructor() : this(
        DatabaseConnectionProvider { url, user, password ->
            DriverManager.getConnection(url, user, password)
        }
    )

    internal companion object {
        const val TAG = "DatabaseManager"
        private const val DB_URL_BASE = "jdbc:mariadb://127.0.0.1:3306"
        private const val DB_USER = "root"
        private const val DB_PASS = ""

        /** Maximum rows the portal renderer keeps per SELECT query. */
        const val SELECT_ROW_LIMIT = 200

        /** Logs safely: [android.util.Log] is unmocked in JVM unit tests. */
        private fun logWarning(message: String) {
            runCatching { Log.w(TAG, message) }.onFailure { println("WARN/$TAG: $message") }
        }

        init {
            try {
                Class.forName("org.mariadb.jdbc.Driver")
            } catch (e: Throwable) {
                logWarning("MariaDB driver unavailable: ${e.message}")
            }
        }
    }

    private fun getConnection(
        database: String? = null,
        multiQueries: Boolean = false
    ): Connection {
        val options = buildString {
            append("?connectTimeout=10000&socketTimeout=10000")
            if (multiQueries) append("&allowMultiQueries=true")
        }
        if (database.isNullOrBlank()) {
            return connectionProvider.connect("$DB_URL_BASE$options", DB_USER, DB_PASS)
        }
        // A plain name goes in the JDBC path as-is: backticks are SQL identifier syntax,
        // not part of a URL path, and the server took the backticked string literally
        // (`Unknown database '`test2`'`).
        if (isPlainDatabaseName(database)) {
            return connectionProvider.connect("$DB_URL_BASE/$database$options", DB_USER, DB_PASS)
        }
        // A name with special characters cannot be expressed safely in the URL path:
        // connect without a database, then select it with a proper quoted identifier.
        val connection = connectionProvider.connect("$DB_URL_BASE$options", DB_USER, DB_PASS)
        try {
            connection.createStatement().use { statement ->
                statement.execute("USE ${quoteIdentifier(database)}")
            }
        } catch (error: Throwable) {
            runCatching { connection.close() }
            throw error
        }
        return connection
    }

    /** True when [name] is a plain `[A-Za-z0-9_]` database name safe in a JDBC URL path. */
    private fun isPlainDatabaseName(name: String): Boolean =
        name.isNotEmpty() && name.all { it.isLetterOrDigit() || it == '_' }

    /**
     * Backtick-quotes [name] for use as a SQL database identifier (`USE \`name\``).
     *
     * Not for a JDBC URL path: backticks there are sent to the server as part of the
     * database name. Names with a dash or a space are selected with a `USE` statement
     * on an unqualified connection instead.
     */
    private fun quoteIdentifier(name: String): String = "`" + name.replace("`", "``") + "`"

    suspend fun checkServerConnection(): DatabaseConnectionStatus = withContext(Dispatchers.IO) {
        try {
            getConnection().use { conn ->
                if (conn.isValid(2)) {
                    DatabaseConnectionStatus(available = true)
                } else {
                    DatabaseConnectionStatus(
                        available = false,
                        failureReason = "MariaDB connection validation failed"
                    )
                }
            }
        } catch (e: SQLException) {
            DatabaseConnectionStatus(
                available = false,
                failureReason = e.message ?: "MariaDB connection failed"
            )
        } catch (e: LinkageError) {
            // A broken or incompatible driver must only mark the database as unavailable.
            // `e.message` for a NoClassDefFoundError is just the missing class name
            // (e.g. `org.mariadb.jdbc.Connection`), which said nothing about what went
            // wrong. Name the linkage failure and keep its cause message.
            val cause = e.cause?.message ?: e.message ?: "MariaDB driver unavailable"
            val reason = "MariaDB JDBC driver could not be loaded (${e.javaClass.simpleName}: $cause)"
            logWarning(reason)
            DatabaseConnectionStatus(
                available = false,
                failureReason = reason
            )
        }
    }

    suspend fun isServerAlive(): Boolean = checkServerConnection().available

    suspend fun listDatabases(): List<String> = withContext(Dispatchers.IO) {
        val dbs = mutableListOf<String>()
        try {
            getConnection().use { conn ->
                conn.metaData.catalogs.use { rs ->
                    while (rs.next()) {
                        val dbName = rs.getString(1)
                        if (dbName !in listOf("information_schema", "performance_schema", "mysql", "sys")) {
                            dbs.add(dbName)
                        }
                    }
                }
            }
        } catch (e: Throwable) {
            Log.w(TAG, "Could not list databases: ${e.message}")
        }
        dbs
    }

    /**
     * Creates a database. The name is validated by [DatabasePortalParser]
     * before it is backtick-quoted, so a name can never inject SQL.
     */
    suspend fun createDatabase(name: String): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return@withContext Pair(false, "Database name is empty")
        if (!DatabasePortalParser.isValidDatabaseName(cleanName)) {
            return@withContext Pair(false, "Database name can only contain letters, digits and underscores")
        }
        try {
            getConnection().use { conn ->
                conn.createStatement().use { stmt ->
                    stmt.execute("CREATE DATABASE IF NOT EXISTS `$cleanName`")
                }
            }
            Pair(true, "Database '$cleanName' created")
        } catch (e: Throwable) {
            Pair(false, e.message ?: "Failed to create database")
        }
    }

    /**
     * Selects [name] as the active database, the server-side counterpart of the
     * portal's `use <name>` command: verifies the database exists, then opens a
     * connection bound to it with `USE \`name\``.
     */
    suspend fun useDatabase(name: String): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return@withContext Pair(false, "Database name is empty")
        if (!DatabasePortalParser.isValidDatabaseName(cleanName)) {
            return@withContext Pair(false, "Database name can only contain letters, digits and underscores")
        }
        try {
            val databases = listDatabases()
            if (cleanName !in databases) {
                return@withContext Pair(false, "Database '$cleanName' was not found")
            }
            getConnection(cleanName).use { conn ->
                conn.createStatement().use { stmt ->
                    stmt.execute("USE `$cleanName`")
                }
            }
            Pair(true, "Active database: $cleanName")
        } catch (e: Throwable) {
            Pair(false, e.message ?: "Could not use database '$cleanName'")
        }
    }

    /** Drops [name] from MariaDB. The name is validated before quoting. */
    suspend fun dropDatabase(name: String): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return@withContext Pair(false, "Database name is empty")
        if (!DatabasePortalParser.isValidDatabaseName(cleanName)) {
            return@withContext Pair(false, "Database name can only contain letters, digits and underscores")
        }
        try {
            getConnection().use { conn ->
                conn.createStatement().use { stmt ->
                    stmt.execute("DROP DATABASE `$cleanName`")
                }
            }
            Pair(true, "Database '$cleanName' dropped")
        } catch (e: Throwable) {
            Pair(false, e.message ?: "Failed to drop database")
        }
    }

    /**
     * Empties [name] without dropping the database itself: every table and view
     * is dropped (foreign-key checks disabled), leaving the database clean and
     * still selected.
     */
    suspend fun wipeDatabase(name: String): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return@withContext Pair(false, "Database name is empty")
        if (!DatabasePortalParser.isValidDatabaseName(cleanName)) {
            return@withContext Pair(false, "Database name can only contain letters, digits and underscores")
        }
        try {
            val dropped = mutableListOf<String>()
            getConnection(cleanName).use { conn ->
                conn.createStatement().use { stmt ->
                    stmt.execute("SET FOREIGN_KEY_CHECKS=0")
                    val entries = mutableListOf<Pair<String, Boolean>>() // name to isView
                    conn.metaData.getTables(null, null, "%", arrayOf("TABLE", "VIEW")).use { rs ->
                        while (rs.next()) {
                            val name = rs.getString("TABLE_NAME") ?: continue
                            val type = (rs.getString("TABLE_TYPE") ?: "TABLE").uppercase()
                            entries.add(name to type.contains("VIEW"))
                        }
                    }
                    for ((table, isView) in entries) {
                        if (isView) {
                            stmt.execute("DROP VIEW IF EXISTS " + SqlExporter.quoteIdentifier(table))
                        } else {
                            stmt.execute("DROP TABLE IF EXISTS " + SqlExporter.quoteIdentifier(table))
                        }
                        dropped.add(table)
                    }
                    stmt.execute("SET FOREIGN_KEY_CHECKS=1")
                }
            }
            Pair(
                true,
                if (dropped.isEmpty()) {
                    "Database '$cleanName' is already clean"
                } else {
                    "Database '$cleanName' cleaned: ${dropped.size} object(s) removed"
                }
            )
        } catch (e: Throwable) {
            Pair(false, e.message ?: "Could not clean database '$cleanName'")
        }
    }

    suspend fun listTables(database: String): List<String> = withContext(Dispatchers.IO) {
        val tables = mutableListOf<String>()
        try {
            getConnection(database).use { conn ->
                conn.metaData.getTables(null, null, "%", arrayOf("TABLE", "VIEW")).use { rs ->
                    while (rs.next()) {
                        tables.add(rs.getString("TABLE_NAME"))
                    }
                }
            }
        } catch (e: Throwable) {
            Log.w(TAG, "Could not list tables of $database: ${e.message}")
        }
        tables
    }

    suspend fun tableRowCount(database: String, table: String): Long = withContext(Dispatchers.IO) {
        try {
            getConnection(database).use { conn ->
                conn.createStatement().use { stmt ->
                    stmt.executeQuery("SELECT COUNT(*) FROM " + SqlExporter.quoteIdentifier(table)).use { rs ->
                        if (rs.next()) rs.getLong(1) else 0L
                    }
                }
            }
        } catch (e: Throwable) {
            Log.w(TAG, "Could not count rows of $database.$table: ${e.message}")
            0L
        }
    }

    suspend fun databaseSizeBytes(database: String): Long = withContext(Dispatchers.IO) {
        try {
            getConnection().use { conn ->
                conn.createStatement().use { stmt ->
                    stmt.executeQuery(
                        "SELECT COALESCE(SUM(data_length + index_length),0) " +
                            "FROM information_schema.tables WHERE table_schema = " +
                            "'${database.replace("'", "''")}'"
                    ).use { rs ->
                        if (rs.next()) rs.getLong(1) else 0L
                    }
                }
            }
        } catch (e: Throwable) {
            Log.w(TAG, "Could not read size of $database: ${e.message}")
            0L
        }
    }

    /**
     * Runs one SQL statement. SELECT-like statements page through up to
     * [SELECT_ROW_LIMIT] rows, count how many rows were omitted, and record
     * the execution time.
     */
    suspend fun executeQuery(database: String?, sql: String): QueryResult = withContext(Dispatchers.IO) {
        val cleanSql = sql.trim()
        if (cleanSql.isEmpty()) {
            return@withContext QueryResult(error = "Query is empty")
        }
        val startedAt = System.nanoTime()
        try {
            getConnection(database).use { conn ->
                conn.createStatement().use { stmt ->
                    val isResultSet = stmt.execute(cleanSql)
                    if (isResultSet) {
                        val rs = stmt.resultSet
                        rs.use {
                            val meta = rs.metaData
                            val colCount = meta.columnCount
                            val columns = (1..colCount).map { meta.getColumnLabel(it) }
                            val rows = mutableListOf<List<String>>()

                            var omitted = 0
                            while (rs.next()) {
                                if (rows.size < SELECT_ROW_LIMIT) {
                                    rows.add((1..colCount).map { rs.getString(it) ?: "NULL" })
                                } else {
                                    omitted++
                                }
                            }

                            QueryResult(
                                columns = columns,
                                rows = rows,
                                isSelect = true,
                                omittedRows = omitted,
                                durationMs = (System.nanoTime() - startedAt) / 1_000_000L
                            )
                        }
                    } else {
                        QueryResult(
                            affectedRows = stmt.updateCount,
                            isSelect = false,
                            durationMs = (System.nanoTime() - startedAt) / 1_000_000L
                        )
                    }
                }
            }
        } catch (e: Throwable) {
            QueryResult(
                error = e.message ?: "Database query error",
                durationMs = (System.nanoTime() - startedAt) / 1_000_000L
            )
        }
    }

    /**
     * Imports a SQL script through [SqlImporter] so statements that contain
     * semicolons inside literals, multi-line statements, comments, DELIMITER
     * directives and stored routines are executed correctly.
     *
     * The script is read incrementally from [input] and every statement is
     * executed in its own round trip, all inside one transaction. When
     * [database] is null (no active database) the connection still enables
     * `allowMultiQueries` so a dump that creates and selects its own databases
     * via `CREATE DATABASE`/`USE` runs; each `USE` (or the database created by
     * `CREATE DATABASE`) is reported through [DatabaseOperationEvent.ImportContext]
     * so the portal can sync its active database.
     */
    suspend fun importSql(
        database: String?,
        input: Reader,
        onEvent: (DatabaseOperationEvent) -> Unit = {}
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        var statements = 0
        try {
            getConnection(database, multiQueries = true).use { conn ->
                val wasAutoCommit = conn.autoCommit
                conn.autoCommit = false
                try {
                    val importer = SqlImporter { sql ->
                        val index = statements + 1
                        onEvent(DatabaseOperationEvent.ImportStatement(index, firstLine(sql)))
                        conn.createStatement().use { stmt ->
                            stmt.execute(sql)
                        }
                        statements = index
                        importContextChange(sql)?.let { changed ->
                            onEvent(DatabaseOperationEvent.ImportContext(changed))
                        }
                    }
                    importer.import(input)
                    conn.commit()
                } catch (e: Throwable) {
                    runCatching { conn.rollback() }
                    throw e
                } finally {
                    runCatching { conn.autoCommit = wasAutoCommit }
                }
            }
            onEvent(DatabaseOperationEvent.ImportFinished(statements))
            Pair(
                true,
                if (database.isNullOrBlank()) {
                    "SQL script imported ($statements statements)"
                } else {
                    "SQL script '$database' imported ($statements statements)"
                }
            )
        } catch (e: Throwable) {
            Pair(false, e.message ?: "SQL import failed")
        }
    }

    /**
     * Returns the database named by a script statement when it changes the
     * import context (`USE \`db\`` or `CREATE DATABASE [IF NOT EXISTS] db`),
     * null for every other statement.
     */
    internal fun importContextChange(sql: String): String? {
        val trimmed = sql.trimStart().trimEnd()
        val dollar = "$"
        val use = Regex("^USE\\s+`?([^`\\s;]+)`?\\s*;?" + dollar, RegexOption.IGNORE_CASE)
            .matchEntire(trimmed)
        if (use != null) return DatabasePortalParser.normalizeDatabaseName(use.groupValues[1])
        val create = Regex(
            "^CREATE\\s+(?:DATABASE|SCHEMA)\\s+(?:IF\\s+NOT\\s+EXISTS\\s+)?`?([^`\\s;]+)`?\\s*;?" + dollar,
            RegexOption.IGNORE_CASE
        ).matchEntire(trimmed)
        if (create != null) return DatabasePortalParser.normalizeDatabaseName(create.groupValues[1])
        return null
    }

    /**
     * Exports [database] (or every user database when [SqlExporter.Options.allDatabases])
     * into [writer] as a streaming SQL dump. Rows are fetched through a
     * forward-only cursor and written in batches, so a large table is never
     * buffered whole in memory.
     */
    suspend fun exportSql(
        database: String?,
        options: SqlExporter.Options,
        writer: Writer,
        onEvent: (DatabaseOperationEvent) -> Unit = {}
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        var tablesExported = 0
        var rowsExported = 0L
        try {
            val targets = if (options.allDatabases) {
                listDatabases().filterNot { it in SqlExporter.SYSTEM_DATABASES }
            } else {
                database?.takeIf { it.isNotBlank() }?.let { listOf(it) } ?: emptyList()
            }
            val exporter = SqlExporter(writer)
            val serverVersion = runCatching {
                getConnection().use { conn -> conn.metaData.databaseProductVersion }
            }.getOrDefault("MariaDB")
            exporter.writeHeader(serverVersion)
            for (db in targets) {
                exporter.writeDatabaseHeader(db)
                getConnection(db).use { conn ->
                    val entries = listTableEntries(conn, db)
                    val baseTables = entries.filter { !it.isView }
                    val views = entries.filter { it.isView }
                    // Tables in dependency order: a table that references
                    // another is exported after the one it references, so a
                    // dump with both schema and data can be re-imported in order.
                    val dependencyOrder = orderTablesByDependency(baseTables, foreignKeyReferences(conn, db))
                    for (entry in dependencyOrder) {
                        if (options.includeSchema) {
                            val createSql = showCreate(conn, db, entry.name, isView = false) ?: continue
                            exporter.writeTableCreate(entry.name, createSql)
                        }
                        if (options.includeData) {
                            rowsExported += exportTableData(conn, exporter, db, entry.name, onEvent)
                        }
                        tablesExported++
                        onEvent(DatabaseOperationEvent.ExportTable(db, entry.name, rowsExported))
                    }
                    // Views can select from tables and from other views.
                    for (entry in views) {
                        if (options.includeSchema) {
                            val createSql = showCreate(conn, db, entry.name, isView = true) ?: continue
                            exporter.writeViewCreate(entry.name, createSql)
                            tablesExported++
                            onEvent(DatabaseOperationEvent.ExportTable(db, entry.name, rowsExported))
                        }
                    }
                    if (options.includeSchema) {
                        // Triggers and events reference tables, so they follow
                        // every table/view definition.
                        val triggers = listRoutineObjects(conn, db, "TRIGGER")
                        for (trigger in triggers) {
                            val createSql = showCreateRoutine(conn, db, trigger, "TRIGGER") ?: continue
                            exporter.writeRoutineObject("TRIGGER", trigger, createSql)
                            tablesExported++
                            onEvent(DatabaseOperationEvent.ExportTable(db, trigger, rowsExported))
                        }
                        val events = listRoutineObjects(conn, db, "EVENT")
                        for (event in events) {
                            val createSql = showCreateRoutine(conn, db, event, "EVENT") ?: continue
                            exporter.writeRoutineObject("EVENT", event, createSql)
                            tablesExported++
                            onEvent(DatabaseOperationEvent.ExportTable(db, event, rowsExported))
                        }
                    }
                }
            }
            exporter.writeFooter()
            exporter.flush()
            onEvent(DatabaseOperationEvent.ExportFinished(targets.size, tablesExported, rowsExported))
            Pair(
                true,
                "Export finished: ${targets.size} databases, $tablesExported tables, $rowsExported rows"
            )
        } catch (e: Throwable) {
            Pair(false, e.message ?: "SQL export failed")
        }
    }

    private data class TableEntry(val name: String, val isView: Boolean)

    private fun listTableEntries(conn: Connection, db: String): List<TableEntry> {
        val entries = mutableListOf<TableEntry>()
        conn.metaData.getTables(null, null, "%", arrayOf("TABLE", "VIEW")).use { rs ->
            while (rs.next()) {
                val name = rs.getString("TABLE_NAME")
                val type = (rs.getString("TABLE_TYPE") ?: "TABLE").uppercase()
                entries.add(TableEntry(name = name, isView = type.contains("VIEW")))
            }
        }
        return entries
    }

    /**
     * Reads `(table) -> set of referenced tables` from `information_schema`, for
     * foreign-key ordering. Returns an empty map when the query fails (views,
     * restricted accounts) - export then keeps MariaDB's metadata order.
     */
    private fun foreignKeyReferences(conn: Connection, db: String): Map<String, Set<String>> {
        val refs = mutableMapOf<String, MutableSet<String>>()
        runCatching {
            conn.createStatement().use { stmt ->
                stmt.executeQuery(
                    """
                    SELECT TABLE_NAME, REFERENCED_TABLE_NAME
                    FROM information_schema.KEY_COLUMN_USAGE
                    WHERE TABLE_SCHEMA = '${db.replace("'", "''")}'
                      AND REFERENCED_TABLE_NAME IS NOT NULL
                    """.trimIndent()
                ).use { rs ->
                    while (rs.next()) {
                        val table = rs.getString(1)
                        val referenced = rs.getString(2)
                        if (!table.isNullOrBlank() && !referenced.isNullOrBlank()) {
                            refs.getOrPut(table) { mutableSetOf() }.add(referenced)
                        }
                    }
                }
            }
        }
        return refs
    }

    /**
     * Sorts [tables] so referenced tables come before the tables referencing
     * them. Cycles fall back to the original order (MariaDB export still works
     * because the dump disables `FOREIGN_KEY_CHECKS`).
     */
    private fun orderTablesByDependency(
        tables: List<TableEntry>,
        references: Map<String, Set<String>>
    ): List<TableEntry> {
        if (tables.isEmpty()) return tables
        val byName = tables.associateBy { it.name }
        val result = mutableListOf<TableEntry>()
        val placed = mutableSetOf<String>()
        val remaining = tables.toMutableList()
        while (remaining.isNotEmpty()) {
            val ready = remaining.firstOrNull { entry ->
                val deps = references[entry.name].orEmpty()
                deps.all { dep -> dep == entry.name || dep !in byName || dep in placed }
            } ?: remaining.first()
            result.add(ready)
            placed.add(ready.name)
            remaining.remove(ready)
        }
        return result
    }

    private fun listRoutineObjects(conn: Connection, db: String, kind: String): List<String> {
        val names = mutableListOf<String>()
        val sql = when (kind) {
            "TRIGGER" -> "SHOW TRIGGERS FROM ${quoteIdentifier(db)}"
            "EVENT" -> "SHOW EVENTS FROM ${quoteIdentifier(db)}"
            else -> return names
        }
        val nameColumn = if (kind == "TRIGGER") "Trigger" else "Name"
        runCatching {
            conn.createStatement().use { stmt ->
                stmt.executeQuery(sql).use { rs ->
                    while (rs.next()) {
                        runCatching { rs.getString(nameColumn) }.getOrNull()?.let { names.add(it) }
                    }
                }
            }
        }
        return names
    }

    private fun showCreateRoutine(conn: Connection, db: String, name: String, kind: String): String? {
        val sql = "SHOW CREATE $kind ${quoteIdentifier(db)}.${quoteIdentifier(name)}"
        return runCatching {
            conn.createStatement().use { stmt ->
                stmt.executeQuery(sql).use { rs ->
                    if (!rs.next()) return@use null
                    // Column labels differ per object (e.g. `SQL Original Statement`
                    // for triggers, `Create Event` for events, `Create Procedure`
                    // for routines): pick the first column whose label mentions
                    // "create" or "statement" and contains a CREATE keyword.
                    val meta = rs.metaData
                    val candidates = (1..meta.columnCount).sortedBy { index ->
                        val label = meta.getColumnLabel(index).lowercase()
                        when {
                            label.contains("create") || label.contains("statement") -> 0
                            label == "database" || label == "definer" -> 2
                            else -> 1
                        }
                    }
                    for (index in candidates) {
                        val value = rs.getString(index)
                        if (value != null && value.trimStart().uppercase().contains("CREATE")) return@use value
                    }
                    null
                }
            }
        }.getOrNull()
    }

    private fun showCreate(conn: Connection, db: String, table: String, isView: Boolean): String? {
        val sql = if (isView) {
            "SHOW CREATE VIEW ${quoteIdentifier(db)}.${quoteIdentifier(table)}"
        } else {
            "SHOW CREATE TABLE ${quoteIdentifier(db)}.${quoteIdentifier(table)}"
        }
        return runCatching {
            conn.createStatement().use { stmt ->
                stmt.executeQuery(sql).use { rs ->
                    if (rs.next()) rs.getString(2) else null
                }
            }
        }.getOrNull()
    }

    private fun exportTableData(
        conn: Connection,
        exporter: SqlExporter,
        db: String,
        table: String,
        onEvent: (DatabaseOperationEvent) -> Unit
    ): Long {
        val columns = mutableListOf<ExportedColumn>()
        runCatching {
            conn.createStatement().use { stmt ->
                stmt.executeQuery(
                    "SELECT * FROM ${quoteIdentifier(db)}.${quoteIdentifier(table)} LIMIT 0"
                ).use { rs ->
                    val meta = rs.metaData
                    for (index in 1..meta.columnCount) {
                        val typeName = meta.getColumnTypeName(index)
                        val sqlType = meta.getColumnType(index)
                        columns.add(
                            ExportedColumn(
                                name = meta.getColumnName(index),
                                typeName = typeName,
                                sqlType = sqlType,
                                binary = SqlExporter.isBinaryType(typeName, sqlType)
                            )
                        )
                    }
                }
            }
        }
        if (columns.isEmpty()) return 0L
        conn.createStatement(
            java.sql.ResultSet.TYPE_FORWARD_ONLY,
            java.sql.ResultSet.CONCUR_READ_ONLY
        ).use { stmt ->
            stmt.fetchSize = 200
            stmt.executeQuery("SELECT * FROM ${quoteIdentifier(db)}.${quoteIdentifier(table)}").use { rs ->
                val batch = mutableListOf<List<String?>>()
                var total = 0L
                while (rs.next()) {
                    val row = columns.map { column ->
                        val index = rs.findColumn(column.name)
                        when {
                            column.binary -> SqlExporter.binaryLiteral(rs.getBytes(index))
                            else -> rs.getString(index)?.let { SqlExporter.sqlLiteral(it) }
                        }
                    }
                    batch.add(row)
                    total++
                    if (batch.size >= 100) {
                        exporter.writeRows(table, columns.map { it.name }, batch)
                        batch.clear()
                    }
                }
                if (batch.isNotEmpty()) exporter.writeRows(table, columns.map { it.name }, batch)
                onEvent(DatabaseOperationEvent.ExportTable(db, table, total))
                return total
            }
        }
    }

    private fun firstLine(sql: String): String =
        sql.lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.take(80) ?: ""
}
