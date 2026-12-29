package com.pocketsamp.server.database_handler

/**
 * Parsing rules for the PocketSAMP Database Portal.
 *
 * The portal recognises a small set of built-in commands; everything else is
 * passed through untouched as SQL to [DatabaseManager.executeQuery]. This
 * object is pure JVM code so the command recognition, tokenizer, SQL
 * detection, suggestions and typo hints can be unit-tested without Android.
 */
object DatabasePortalParser {

    /** The database selected by default when no database was ever used. */
    const val DEFAULT_DATABASE = "test2"

    /**
     * Picks the active database: the last one the user `use`d when it still
     * exists, otherwise the built-in `test2`, otherwise the first database.
     */
    fun resolveActiveDatabase(databases: List<String>, persisted: String?): String? {
        if (!persisted.isNullOrBlank() && persisted in databases) return persisted
        if (DEFAULT_DATABASE in databases) return DEFAULT_DATABASE
        return databases.firstOrNull()
    }

    /** Every built-in command the portal dispatches. */
    val commandNames = listOf(
        "help", "docs", "clear", "status", "import", "export",
        "create", "drop", "use", "tables", "say",
        "refresh", "download", "copy", "wipe"
    )

    /** Common misspellings accepted as aliases of the real command. */
    private val commandAliases = mapOf(
        "celar" to "clear",
        "tabel" to "tables",
        "dropdb" to "drop",
        "usedb" to "use",
        "makdb" to "create"
    )

    /**
     * SQL keywords offered as inline suggestions and documented for the portal.
     *
     * Grouped as data-manipulation, database/schema, table, index, view,
     * trigger, stored routines, transaction, user/privilege, event/server and
     * query/utility statements. They are suggestions only - some need context,
     * arguments, privileges or a specific MariaDB version to execute.
     */
    val sqlKeywords = listOf(
        // Data manipulation
        "SELECT", "INSERT", "UPDATE", "DELETE", "REPLACE", "LOAD DATA", "LOAD XML",
        // Database and schema
        "CREATE", "ALTER", "DROP", "TRUNCATE", "RENAME",
        "CREATE DATABASE", "ALTER DATABASE", "DROP DATABASE",
        // Table
        "CREATE TABLE", "ALTER TABLE", "DROP TABLE", "CREATE TEMPORARY TABLE",
        "LOCK TABLES", "UNLOCK TABLES", "ANALYZE TABLE", "CHECK TABLE",
        "OPTIMIZE TABLE", "REPAIR TABLE",
        // Index
        "CREATE INDEX", "ALTER INDEX", "DROP INDEX", "CREATE UNIQUE INDEX",
        "CREATE FULLTEXT INDEX", "CREATE SPATIAL INDEX",
        // View
        "CREATE VIEW", "ALTER VIEW", "DROP VIEW",
        // Trigger
        "CREATE TRIGGER", "DROP TRIGGER",
        // Stored routines
        "CREATE PROCEDURE", "ALTER PROCEDURE", "DROP PROCEDURE",
        "CREATE FUNCTION", "ALTER FUNCTION", "DROP FUNCTION",
        "CALL", "EXECUTE", "PREPARE", "DEALLOCATE PREPARE",
        // Transaction
        "BEGIN", "START TRANSACTION", "COMMIT", "ROLLBACK",
        "SAVEPOINT", "RELEASE SAVEPOINT",
        // User and privilege
        "CREATE USER", "ALTER USER", "DROP USER", "CREATE ROLE", "DROP ROLE",
        "GRANT", "REVOKE",
        // Event and server
        "CREATE EVENT", "ALTER EVENT", "DROP EVENT",
        "CREATE SERVER", "ALTER SERVER", "DROP SERVER",
        "CREATE TABLESPACE", "ALTER TABLESPACE", "DROP TABLESPACE",
        "CREATE SEQUENCE", "ALTER SEQUENCE", "DROP SEQUENCE",
        "INSTALL PLUGIN", "UNINSTALL PLUGIN",
        // Query and utility
        "SHOW", "DESCRIBE", "DESC", "EXPLAIN", "SET", "DO", "FLUSH", "KILL",
        "RESET", "HANDLER", "IMPORT TABLESPACE", "DECLARE", "FETCH", "OPEN", "CLOSE",
        "USE"
    )

    /** SQL object keywords that turn `create`/`drop` into SQL statements. */
    private val sqlObjectKeywords = setOf(
        "TABLE", "TEMPORARY", "DATABASE", "SCHEMA", "INDEX", "UNIQUE",
        "FULLTEXT", "SPATIAL", "VIEW", "TRIGGER", "PROCEDURE", "FUNCTION",
        "EVENT", "USER", "ROLE", "SERVER", "TABLESPACE", "SEQUENCE"
    )

    /** True when [input] starts with a built-in command (and not SQL or `sl`). */
    fun isKnownCommand(input: String): Boolean = resolveCommand(input) != null

    /**
     * Resolves the built-in command for [input], or null when [input] must be
     * forwarded as SQL.
     *
     * `CREATE TABLE ...` and `DROP TABLE ...` share their first word with the
     * `create`/`drop` built-ins; the second word decides: an SQL object
     * keyword means the whole line is SQL and goes to MariaDB untouched.
     */
    fun resolveCommand(input: String): String? {
        val tokens = tokenize(input.trim()) ?: return null
        if (tokens.isEmpty()) return null
        val first = tokens[0].lowercase()
        val canonical = if (first in commandNames) first else commandAliases[first] ?: return null
        if (tokens.size > 1) {
            val second = tokens[1].trim().uppercase()
            if ((canonical == "create" || canonical == "drop") && second in sqlObjectKeywords) {
                return null
            }
            // Quoted names are single tokens; extra tokens mean an SQL statement.
            if (canonical == "use" && tokens.size > 2) return null
        }
        return canonical
    }

    /** Strips surrounding backticks and a trailing semicolon from a database name token. */
    fun normalizeDatabaseName(token: String): String {
        var name = token.trim()
        if (name.endsWith(";")) name = name.dropLast(1).trim()
        if (name.length >= 2 && name.startsWith("`") && name.endsWith("`")) {
            name = name.substring(1, name.length - 1)
        }
        return name
    }

    /**
     * Splits [command] on whitespace, honouring single and double quotes.
     *
     * Returns `null` when a quote is left open, which the caller reports as a
     * syntax error instead of silently running a half-parsed command.
     */
    fun tokenize(command: String): List<String>? {
        val tokens = mutableListOf<String>()
        val token = StringBuilder()
        var quote: Char? = null
        var tokenStarted = false
        var index = 0
        while (index < command.length) {
            val character = command[index]
            when {
                quote != null && character == '\\' && index + 1 < command.length -> {
                    // Backslash escapes the next character inside a quoted argument
                    // (e.g. say 'it\'s ok'), matching common shell quoting.
                    token.append(command[index + 1])
                    index += 2
                    continue
                }
                quote != null && character == quote -> quote = null
                quote != null -> token.append(character)
                character == '\'' || character == '"' -> {
                    quote = character
                    tokenStarted = true
                }
                character.isWhitespace() -> {
                    if (tokenStarted) {
                        tokens += token.toString()
                        token.clear()
                        tokenStarted = false
                    }
                }
                else -> {
                    token.append(character)
                    tokenStarted = true
                }
            }
            index++
        }

        if (quote != null) return null
        if (tokenStarted) tokens += token.toString()
        return tokens
    }

    /**
     * Canonical command name for [word], resolving typo aliases; null when unknown.
     * Used by [suggestions] / [nearMisses] for single-word lookups.
     */
    fun resolveCommandWord(word: String): String? {
        val lower = word.lowercase()
        if (lower in commandNames) return lower
        return commandAliases[lower]
    }

    /**
     * True when [input] is SQL rather than a built-in command.
     *
     * The first word is compared against the command registry; an unknown word
     * (such as `SELECT` or `USE`) or an SQL statement sharing a command's first
     * word (`CREATE TABLE`, `DROP TABLE`) is forwarded to MariaDB verbatim.
     */
    fun isSqlPassthrough(input: String): Boolean = resolveCommand(input) == null

    /**
     * Whether [name] is a valid unquoted database identifier for `create`/`drop`/`use`.
     *
     * Rejects empty strings, spaces, backticks and semicolons so the name can be
     * safely wrapped in backticks without injection.
     */
    fun isValidDatabaseName(name: String): Boolean =
        name.length in 1..64 && name.matches(Regex("[A-Za-z0-9_]+"))

    /** True when [sql] looks like a read-only statement that may return rows. */
    fun looksLikeQuery(sql: String): Boolean {
        val head = sql.trimStart().substringBefore(' ').substringBefore('\t').lowercase()
        return head in setOf(
            "select", "show", "describe", "desc", "explain", "with", "call",
            "analyze", "check", "optimize", "repair", "help"
        )
    }

    /** First SQL keyword of [sql], upper-cased, for status messages. */
    fun firstSqlKeyword(sql: String): String =
        sql.trimStart().substringBefore(' ').substringBefore('\t').substringBefore('\n').uppercase()

    /**
     * Inline suggestions for the text typed so far.
     *
     * A partial first word offers built-in commands; once the user starts typing
     * SQL rather than a command, SQL keyword suggestions are offered instead.
     */
    fun suggestions(input: String, limit: Int = SUGGESTION_LIMIT): List<String> {
        val trimmed = input.trimStart()
        if (trimmed.isEmpty()) return commandGrid()
        if (!trimmed.contains(' ')) {
            val commandMatches = commandNames.filter { it.startsWith(trimmed, ignoreCase = true) }
            if (commandMatches.isNotEmpty()) return commandMatches.take(limit)
            val aliasMatches = commandAliases
                .filter { (alias, _) -> alias.startsWith(trimmed, ignoreCase = true) && alias != trimmed }
                .values
                .distinct()
            if (aliasMatches.isNotEmpty()) return aliasMatches.take(limit)
            return sqlKeywords
                .filter { it.startsWith(trimmed, ignoreCase = true) }
                .take(limit)
        }
        val lower = trimmed.lowercase()
        if (lower.startsWith("select ")) {
            return listOf("SELECT * FROM ", "SELECT COUNT(*) FROM ")
        }
        return emptyList()
    }

    /**
     * The suggestion grid shown above the input field when nothing is typed.
     * Laid out in three columns like the main Developer Portal; nine cells in
     * one compact area.
     */
    fun commandGrid(): List<String> = listOf(
        "docs", "help", "status", "tables", "use", "create", "import", "export", "refresh",
        "clear", "download", "copy", "drop", "say", "wipe"
    ).take(SUGGESTION_LIMIT)

    /** Commands close enough to [word] to be worth naming in the error output. */
    fun nearMisses(word: String, limit: Int = 3): List<String> {
        val needle = word.lowercase()
        if (needle.length < 2) return emptyList()
        return commandNames
            .map { name -> name to editDistance(needle, name) }
            .filter { (name, distance) ->
                distance <= 2 || name.startsWith(needle.take(2)) || name.contains(needle)
            }
            .sortedBy { (_, distance) -> distance }
            .map { (name, _) -> name }
            .take(limit)
    }

    /** Help text for the `help` built-in (English, like the PocketSAMP Console). */
    fun commandHelp(): String = """
        Built-in commands:
          help            print this command list
          docs            full portal documentation
          clear           clear the console output
          status          MariaDB status and active connection
          import          open the file picker for an SQL file
          export          export databases to an SQL file
          create <name>   create a database
          drop <name>     drop a database
          wipe [name]     clear every table in the database (asks first, backs up)
          use <name>      select the active database
          tables          list tables in the active database
          say "text"      append a message to the PocketSAMP Console feed
          refresh         re-check the MariaDB connection and databases
          download        export the active database to an SQL file
          copy            copy the transcript to the clipboard

        Any other input is passed through as SQL.

        Examples:
          create database_1
          use database_1
          tables
          SELECT * FROM users
          say "Database ready"
    """.trimIndent()

    /** Levenshtein distance, small enough to inline for typo hints. */
    private fun editDistance(a: String, b: String): Int {
        var previous = IntArray(b.length + 1) { it }
        var current = IntArray(b.length + 1)
        for (i in 1..a.length) {
            current[0] = i
            for (j in 1..b.length) {
                val substitution = previous[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1
                current[j] = minOf(current[j - 1] + 1, previous[j] + 1, substitution)
            }
            val swap = previous
            previous = current
            current = swap
        }
        return previous[b.length]
    }

    /** Suggestions per state; the grid and the inline list both cap at nine. */
    const val SUGGESTION_LIMIT = 9

    /** Columns in the suggestion grid (three, like the main Developer Portal). */
    const val SUGGESTION_COLUMNS = 3

    /** Rows in the suggestion grid. */
    const val SUGGESTION_ROWS = 3

    /** The panel renderer never shows more rows than this. */
    const val MAX_RENDERED_ROWS = 200
}
