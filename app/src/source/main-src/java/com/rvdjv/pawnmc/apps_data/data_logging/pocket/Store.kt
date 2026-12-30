package com.rvdjv.pawnmc.apps_data.data_logging

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.io.File

/**
 * SQLite history for PocketSAMP's live server console; separate from compiler output.
 *
 * ---------------------------------------------------------------------------
 * SIDES OF THIS FILE
 * ---------------------------------------------------------------------------
 * 1. SCHEMA CONSTANTS  - a [Schema] object holds every name (database file,
 *    table, columns, retention cap) as `const val`s. The CREATE TABLE, the
 *    insert and the queries below all interpolate these variables, so nothing
 *    inlines a literal column name and schema/read can never drift.
 * 2. HELPER            - the SQLiteOpenHelper that builds the table from the
 *    constants; no WAL here because only this store touches the file.
 * 3. WRITES            - [record] classifies a console line into a level,
 *    converts it through [Entry.toContentValues] (same constants) and prunes
 *    the table down to [Schema.MAX_LINES] rows.
 * 4. READS             - [recentEntries] returns the newest lines for any
 *    console viewer, unwrapped through runCatching so a locked database
 *    degrades to an empty list instead of crashing the UI.
 * ---------------------------------------------------------------------------
 */
object _pocket_store {

    /** One validated row in the PocketSAMP console history. */
    data class Entry(val timestamp: Long, val level: String, val message: String)

    /** Every name this store uses, in one nested object so imports stay obvious. */
    private object Schema {
        /** Database file name, inside the public `PawnMC/logs` mirror folder. */
        const val DATABASE_NAME = "_data_console.db"

        /** Database name used by older builds; renamed once to [DATABASE_NAME]. */
        const val LEGACY_DATABASE_NAME = "console_logging.db"

        /** The single table of this store. */
        const val TABLE_NAME = "_console_"

        /** Retention cap: how many console lines survive a pruning pass. */
        const val MAX_LINES = 2_000

        /** Column: autoincrement row id, the pruning key. */
        const val KEY_ID = "_id"

        /** Column: epoch millis the line arrived. */
        const val KEY_TIMESTAMP = "timestamp"

        /** Column: "error", "warning" or "info". */
        const val KEY_LEVEL = "level"

        /** Column: raw console line text. */
        const val KEY_MESSAGE = "message"

        /** Index over the timestamp, keeps "newest first" reads cheap. */
        const val IDX_TIME = "idx_pocketsamp_time"
    }

    // Local aliases: the rest of the file reads the Schema names directly, so a
    // rename inside Schema is a single edit that every statement follows.
    private const val DATABASE_NAME = Schema.DATABASE_NAME
    private const val LEGACY_DATABASE_NAME = Schema.LEGACY_DATABASE_NAME
    private const val TABLE_NAME = Schema.TABLE_NAME
    private const val MAX_LINES = Schema.MAX_LINES
    private const val KEY_ID = Schema.KEY_ID
    private const val KEY_TIMESTAMP = Schema.KEY_TIMESTAMP
    private const val KEY_LEVEL = Schema.KEY_LEVEL
    private const val KEY_MESSAGE = Schema.KEY_MESSAGE
    private const val IDX_TIME = Schema.IDX_TIME

    // -------------------------------------------------------------- helper side

    private class Helper(context: Context, file: File) :
        SQLiteOpenHelper(context, file.absolutePath, null, 1) {
        override fun onCreate(db: SQLiteDatabase) {
            // CREATE TABLE assembled from the Schema constants; change a name
            // once and schema, inserts and reads all follow together.
            db.execSQL(
                "CREATE TABLE $TABLE_NAME (" +
                    "$KEY_ID INTEGER PRIMARY KEY AUTOINCREMENT, " +
                    "$KEY_TIMESTAMP INTEGER NOT NULL, " +
                    "$KEY_LEVEL TEXT NOT NULL, " +
                    "$KEY_MESSAGE TEXT NOT NULL)"
            )
            db.execSQL("CREATE INDEX $IDX_TIME ON $TABLE_NAME ($KEY_TIMESTAMP DESC)")
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
    }

    @Volatile
    private var helper: Helper? = null
    private fun helperFor(context: Context): Helper? {
        helper?.let { return it }
        synchronized(this) {
            helper?.let { return it }
            // The PocketSAMP console mirror historically wrote next to the old
            // app-scoped root; the folder is resolved here (external first,
            // private backup) so the store keeps working even when shared
            // storage is revoked mid-session - opening is wrapped and degrades
            // to a cached null, meaning callers just see an empty history.
            return runCatching {
                val externalRoot = context.applicationContext.getExternalFilesDir(null)
                val root = externalRoot?.let { File(it, "PawnMC/logs") }
                    ?: File(context.applicationContext.filesDir, "PawnMC/logs")
                root.mkdirs()
                migrateLegacyDbFile(root, LEGACY_DATABASE_NAME, DATABASE_NAME)
                Helper(context.applicationContext, File(root, DATABASE_NAME))
            }.getOrNull().also { helper = it }
        }
    }

    // -------------------------------------------------------------- write side

    /** Store one console line without involving compiler-specific fields or retention. */
    fun record(context: Context, message: String, level: String = classify(message)) {
        // Blank lines carry no information and would only burn retention space.
        if (message.isBlank()) return
        val dbHelper = helperFor(context) ?: return
        val entry = Entry(System.currentTimeMillis(), normalizeLevel(level), message)
        runCatching {
            dbHelper.writableDatabase.use { db ->
                // `use` closes the handle even when the insert throws, so a
                // failed write cannot leak the connection.
                db.insert(TABLE_NAME, null, entry.toContentValues())
                pruneOldRows(db)
            }
        }
    }

    private fun Entry.toContentValues() = ContentValues().apply {
        // Keys are the Schema constants, not literals: a column rename updates
        // this mapping automatically instead of silently writing into a void.
        put(KEY_TIMESTAMP, timestamp)
        put(KEY_LEVEL, level)
        put(KEY_MESSAGE, message)
    }

    private fun normalizeLevel(level: String): String =
        // Only the three known levels are accepted; anything else falls back to
        // "info" so a typo in a caller cannot create a fourth colour in the UI.
        level.lowercase().takeIf { it in setOf("error", "warning", "info") } ?: "info"

    private fun pruneOldRows(db: SQLiteDatabase) {
        // Retention DELETE built from the Schema constants and MAX_LINES: keep
        // the newest rows (by timestamp), drop everything older.
        db.execSQL(
            "DELETE FROM $TABLE_NAME WHERE $KEY_ID NOT IN (" +
                "SELECT $KEY_ID FROM $TABLE_NAME ORDER BY $KEY_TIMESTAMP DESC LIMIT $MAX_LINES)"
        )
    }

    // --------------------------------------------------------------- read side

    /** Returns recent console lines, newest first. */
    fun recentEntries(context: Context, limit: Int = 200): List<Entry> {
        val dbHelper = helperFor(context) ?: return emptyList()
        // Limit is clamped into 1..MAX_LINES so a caller passing 0 or a negative
        // number cannot ask SQLite for a nonsense window.
        return runCatching { readRecent(dbHelper.readableDatabase, limit.coerceIn(1, MAX_LINES)) }
            .getOrDefault(emptyList())
    }

    private fun readRecent(db: SQLiteDatabase, limit: Int): List<Entry> =
        db.query(
            TABLE_NAME,
            arrayOf(KEY_TIMESTAMP, KEY_LEVEL, KEY_MESSAGE),
            null, null, null, null,
            "$KEY_TIMESTAMP DESC", limit.toString()
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(Entry(cursor.getLong(0), cursor.getString(1), cursor.getString(2)))
                }
            }
        }

    private fun classify(message: String): String = when {
        // Keyword-based level guess for callers that did not pass one: server
        // failure words read as errors, "warning" lines as warnings, the rest
        // as plain info. Same keywords the console screen tints with.
        message.contains("error", ignoreCase = true) || message.contains("failed", ignoreCase = true) -> "error"
        message.contains("warning", ignoreCase = true) -> "warning"
        else -> "info"
    }
}
