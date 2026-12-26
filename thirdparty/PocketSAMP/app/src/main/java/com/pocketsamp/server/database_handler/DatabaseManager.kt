package com.pocketsamp.server.database_handler

import com.pocketsamp.server.Locales
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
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
    val error: String? = null
)

class DatabaseManager internal constructor(
    private val connectionProvider: DatabaseConnectionProvider
) {

    constructor() : this(
        DatabaseConnectionProvider { url, user, password ->
            DriverManager.getConnection(url, user, password)
        }
    )

    private fun t(key: String): String = Locales.text(Locales.current, key)

    companion object {
        private const val TAG = "DatabaseManager"
        private const val DB_URL_BASE = "jdbc:mariadb://127.0.0.1:3306"
        private const val DB_USER = "root"
        private const val DB_PASS = ""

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

    private fun getConnection(database: String? = null): Connection {
        val url = if (database.isNullOrBlank()) {
            "$DB_URL_BASE?connectTimeout=10000&socketTimeout=10000"
        } else {
            "$DB_URL_BASE/${quoteIdentifier(database)}?connectTimeout=10000&socketTimeout=10000&allowMultiQueries=true"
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

    suspend fun createDatabase(name: String): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return@withContext Pair(false, t("db.error.name.empty"))
        if (!cleanName.matches(Regex("[A-Za-z0-9_]+"))) {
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

    suspend fun listTables(database: String): List<String> = withContext(Dispatchers.IO) {
        val tables = mutableListOf<String>()
        try {
            getConnection(database).use { conn ->
                conn.metaData.getTables(null, null, "%", arrayOf("TABLE")).use { rs ->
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

    suspend fun executeQuery(database: String?, sql: String): QueryResult = withContext(Dispatchers.IO) {
        val cleanSql = sql.trim()
        if (cleanSql.isEmpty()) {
            return@withContext QueryResult(error = t("db.error.query.empty"))
        }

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

                            var count = 0
                            while (rs.next() && count < 200) {
                                val row = (1..colCount).map { rs.getString(it) ?: "NULL" }
                                rows.add(row)
                                count++
                            }

                            QueryResult(
                                columns = columns,
                                rows = rows,
                                isSelect = true
                            )
                        }
                    } else {
                        QueryResult(
                            affectedRows = stmt.updateCount,
                            isSelect = false
                        )
                    }
                }
            }
        } catch (e: Throwable) {
            QueryResult(error = e.message ?: t("db.error.query"))
        }
    }

    suspend fun importSql(database: String, inputStream: InputStream): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        try {
            getConnection(database).use { conn ->
                conn.autoCommit = false
                val reader = BufferedReader(InputStreamReader(inputStream))
                val statementBuilder = StringBuilder()
                var line: String? = reader.readLine()

                conn.createStatement().use { stmt ->
                    while (line != null) {
                        val trimmed = line!!.trim()
                        if (trimmed.isNotEmpty() && !trimmed.startsWith("--") && !trimmed.startsWith("/*")) {
                            statementBuilder.append(line).append("\n")
                            if (trimmed.endsWith(";")) {
                                val query = statementBuilder.toString().trim()
                                if (query.isNotEmpty()) {
                                    stmt.execute(query)
                                }
                                statementBuilder.clear()
                            }
                        }
                        line = reader.readLine()
                    }
                }
                conn.commit()
            }
            Pair(true, t("db.import.ok"))
        } catch (e: Throwable) {
            Pair(false, e.message ?: t("db.error.import"))
        }
    }
}
