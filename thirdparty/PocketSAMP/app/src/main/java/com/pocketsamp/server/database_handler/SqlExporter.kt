package com.pocketsamp.server.database_handler

import java.io.Writer

/**
 * Streaming SQL dump writer used by the portal's `export` command.
 *
 * `mysqldump` is not part of the bundled MariaDB runtime, so the export is
 * produced directly from the server metadata: table structure comes from
 * `SHOW CREATE TABLE` and rows are fetched with a forward-only cursor and
 * written as `INSERT ... VALUES` batches without ever holding the whole dump
 * in memory.
 */
class SqlExporter(
    private val writer: Writer,
    private val batchSize: Int = 100
) {

    /** Options selected by the user in the export dialog. */
    data class Options(
        val includeData: Boolean,
        val includeSchema: Boolean = true,
        val allDatabases: Boolean = false
    ) {
        companion object {
            val SCHEMA_ONLY = Options(includeData = false)
            val SCHEMA_AND_DATA = Options(includeData = true)
        }
    }

    /** Per-database export statistics returned to the console. */
    data class Result(
        val databases: Int,
        val tables: Int,
        val rows: Long,
        val bytes: Long
    )

    private var bytesWritten = 0L

    /** Writes the standard dump header once per file. */
    fun writeHeader(serverVersion: String) {
        write(
            """
            -- PawnMC PocketSAMP SQL export
            -- Server version: $serverVersion
            -- Generated: ${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.ROOT).format(java.util.Date())}
            SET NAMES utf8mb4;
            SET FOREIGN_KEY_CHECKS=0;
            SET SQL_MODE='NO_AUTO_VALUE_ON_ZERO';

            """.trimIndent()
        )
        write("\n\n")
    }

    fun writeFooter() {
        write("\nSET FOREIGN_KEY_CHECKS=1;\n")
    }

    fun writeDatabaseHeader(database: String) {
        write("\n-- Database: $database\n")
        write("CREATE DATABASE IF NOT EXISTS ${quoteIdentifier(database)};\n")
        write("USE ${quoteIdentifier(database)};\n\n")
    }

    fun writeTableCreate(table: String, createSql: String) {
        write("-- Table: $table\n")
        write("DROP TABLE IF EXISTS ${quoteIdentifier(table)};\n")
        write(createSql.trimEnd().trimEnd(';') + ";\n\n")
    }

    /**
     * Writes a view definition. A view always follows the tables it reads
     * from; the `DROP VIEW` makes the dump re-importable over an existing
     * database.
     */
    fun writeViewCreate(view: String, createSql: String) {
        write("-- View: $view\n")
        write("DROP VIEW IF EXISTS ${quoteIdentifier(view)};\n")
        write(createSql.trimEnd().trimEnd(';') + ";\n\n")
    }

    /**
     * Writes a trigger/event definition. MariaDB's `SHOW CREATE` output for
     * these objects contains internal semicolons inside a `BEGIN ... END` body,
     * so the CREATE runs between `DELIMITER //` and `DELIMITER ;`. The DROP is
     * written first with the default delimiter.
     */
    fun writeRoutineObject(kind: String, name: String, createSql: String) {
        write("-- $kind: $name\n")
        write("DROP $kind IF EXISTS ${quoteIdentifier(name)};\n")
        write("DELIMITER //\n")
        write(createSql.trimEnd().trimEnd(';') + "//\n")
        write("DELIMITER ;\n\n")
    }

    /**
     * Writes a batch of rows as `INSERT INTO ... VALUES (...),(...);`.
     *
     * [rows] must already be converted to SQL literals per column by
     * [sqlLiteral]; `null` means SQL `NULL`.
     */
    fun writeRows(table: String, columns: List<String>, rows: List<List<String?>>) {
        if (rows.isEmpty()) return
        val columnList = columns.joinToString(", ") { quoteIdentifier(it) }
        val values = rows.joinToString(",\n  ") { row ->
            row.joinToString(", ", prefix = "(", postfix = ")") { value -> value ?: "NULL" }
        }
        write("INSERT INTO ${quoteIdentifier(table)} ($columnList) VALUES\n  $values;\n")
    }

    /** Writes one raw SQL statement (used by the caller for `CREATE VIEW` etc.). */
    fun writeRaw(sql: String) {
        write(sql.trimEnd().trimEnd(';') + ";\n")
    }

    fun writeComment(text: String) {
        write("-- $text\n")
    }

    fun flush() {
        writer.flush()
    }

    fun writtenBytes(): Long = bytesWritten

    private fun write(text: String) {
        writer.write(text)
        bytesWritten += text.toByteArray(Charsets.UTF_8).size.toLong()
    }

    companion object {
        private val ESCAPE_SPECIAL = mapOf(
            '\\' to "\\\\",
            '\'' to "\\'",
            '\u0000' to "\\0",
            '\u001a' to "\\Z",
            '\n' to "\\n",
            '\r' to "\\r"
        )

        /** Backtick-quotes an identifier; embedded backticks are doubled. */
        fun quoteIdentifier(name: String): String = "`" + name.replace("`", "``") + "`"

        /**
         * Renders a JDBC `getString` value as a SQL literal.
         *
         * The driver already unescaped the value; here it is escaped for the
         * dump. `null` becomes SQL `NULL`.
         */
        fun sqlLiteral(value: String?): String {
            if (value == null) return "NULL"
            val escaped = StringBuilder(value.length + 8)
            escaped.append('\'')
            for (character in value) {
                escaped.append(ESCAPE_SPECIAL[character] ?: character)
            }
            escaped.append('\'')
            return escaped.toString()
        }

        /** Renders a binary cell as `X'..'` so BLOB columns round-trip. */
        fun binaryLiteral(bytes: ByteArray?): String {
            if (bytes == null) return "NULL"
            val hex = StringBuilder(bytes.size * 2 + 3)
            hex.append("X'")
            for (byte in bytes) {
                hex.append(HEX[(byte.toInt() shr 4) and 0xF])
                hex.append(HEX[byte.toInt() and 0xF])
            }
            hex.append('\'')
            return hex.toString()
        }

        private const val HEX = "0123456789ABCDEF"

        /**
         * Column types whose values are emitted as `X'..'` instead of quotes,
         * so binary payloads do not get mangled by charset conversion.
         */
        fun isBinaryType(typeName: String?, columnType: Int?): Boolean {
            val type = typeName?.lowercase().orEmpty()
            if (type in setOf("binary", "varbinary", "blob", "tinyblob", "mediumblob", "longblob", "bit")) {
                return true
            }
            // java.sql.Types.BINARY(-2), VARBINARY(-3), LONGVARBINARY(-4), BLOB(2004)
            return columnType == -2 || columnType == -3 || columnType == -4 || columnType == 2004
        }

        /** File name suggested to the system "Save as" picker. */
        fun defaultFileName(database: String?): String {
            val base = database?.takeIf { it.isNotBlank() } ?: "all-databases"
            return "$base-export.sql"
        }

        /**
         * System databases that are never included in an "all databases"
         * export: MariaDB keeps them for its own bookkeeping and a dump of
         * them cannot be re-imported safely on a fresh install.
         */
        val SYSTEM_DATABASES = setOf("information_schema", "mysql", "performance_schema", "sys")
    }
}
