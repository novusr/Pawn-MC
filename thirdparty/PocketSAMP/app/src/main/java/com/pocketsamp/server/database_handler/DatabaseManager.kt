package com.pocketsamp.server.database_handler

import com.pocketsamp.server.Locales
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
    data class ImportFinished(val statements: Int) : DatabaseOperationEvent()
    data class ExportTable(val database: String, val table: String, val rows: Long) : DatabaseOperationEvent()
    data class ExportFinished(val databases: Int, val tables: Int, val rows: Long) : DatabaseOperationEvent()
}

/**
 * Single JDBC access point for the local MariaDB (root, no password) used by
 * the Database Developer Portal.
 */
class DatabaseManager internal constructor(
    private val connectionProvider: DatabaseConnectionProvider
) {

    constructor() : this(
        DatabaseConnectionProvider { url, user, password ->
            DriverManager.getConnection(url, user, password)
        }
    )

    private fun t(key: String): String = Locales.text(Locales.current, key)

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
        val url = if (database.isNullOrBlank()) {
            "$DB_URL_BASE$options"
        } else {
            "$DB_URL_BASE/${quoteIdentifier(database)}$options"
        }
        return connectionProvider.connect(url, DB_USER, DB_PASS)
    }

    /**
     * Backtick-quotes [name] for use as a database identifier.
     *
     * The name reaches here from `information_schema` (a database a user created
     * on the server side) as well as from the in-app dialog, so it is not always a
     * plain `[A-Za-z0-9_]` word; an unquoted name with a dash or a space made the
     * connection URL invalid instead of opening that database.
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
        if (cleanName.isEmpty()) return@withContext Pair(false, t("db.error.name.empty"))
        if (!DatabasePortalParser.isValidDatabaseName(cleanName)) {
            return@withContext Pair(false, t("db.error.name.invalid"))
        }
        try {
            getConnection().use { conn ->
                conn.createStatement().use { stmt ->
                    stmt.execute("CREATE DATABASE IF NOT EXISTS `$cleanName`")
                }
            }
            Pair(true, t("db.create.ok").replace("{name}", cleanName))
        } catch (e: Throwable) {
            Pair(false, e.message ?: t("db.error.create"))
        }
    }

    /** Drops [name] from MariaDB. The name is validated before quoting. */
    suspend fun dropDatabase(name: String): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return@withContext Pair(false, t("db.error.name.empty"))
        if (!DatabasePortalParser.isValidDatabaseName(cleanName)) {
            return@withContext Pair(false, t("db.error.name.invalid"))
        }
        try {
            getConnection().use { conn ->
                conn.createStatement().use { stmt ->
                    stmt.execute("DROP DATABASE `$cleanName`")
                }
            }
            Pair(true, t("db.drop.ok").replace("{name}", cleanName))
        } catch (e: Throwable) {
            Pair(false, e.message ?: t("db.error.drop"))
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

    /**
     * Runs one SQL statement. SELECT-like statements page through up to
     * [SELECT_ROW_LIMIT] rows, count how many rows were omitted, and record
     * the execution time.
     */
    suspend fun executeQuery(database: String?, sql: String): QueryResult = withContext(Dispatchers.IO) {
        val cleanSql = sql.trim()
        if (cleanSql.isEmpty()) {
            return@withContext QueryResult(error = t("db.error.query.empty"))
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
                error = e.message ?: t("db.error.query"),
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
     * executed in its own round trip, all inside one transaction.
     */
    suspend fun importSql(
        database: String?,
        input: Reader,
        onEvent: (DatabaseOperationEvent) -> Unit = {}
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        var statements = 0
        try {
            getConnection(database).use { conn ->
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
                t("db.import.ok").replace("{name}", database.orEmpty()).replace("{count}", statements.toString())
            )
        } catch (e: Throwable) {
            Pair(false, e.message ?: t("db.error.import"))
        }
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
                    val tables = listTableEntries(conn, db)
                    for (entry in tables) {
                        if (options.includeSchema) {
                            val createSql = showCreate(conn, db, entry.name, entry.isView) ?: continue
                            exporter.writeTableCreate(entry.name, createSql)
                        }
                        if (options.includeData && !entry.isView) {
                            rowsExported += exportTableData(
                                conn, exporter, db, entry.name, onEvent
                            )
                        }
                        tablesExported++
                        onEvent(DatabaseOperationEvent.ExportTable(db, entry.name, rowsExported))
                    }
                }
            }
            exporter.writeFooter()
            exporter.flush()
            onEvent(DatabaseOperationEvent.ExportFinished(targets.size, tablesExported, rowsExported))
            Pair(
                true,
                t("db.export.ok")
                    .replace("{databases}", targets.size.toString())
                    .replace("{tables}", tablesExported.toString())
                    .replace("{rows}", rowsExported.toString())
            )
        } catch (e: Throwable) {
            Pair(false, e.message ?: t("db.error.export"))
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
