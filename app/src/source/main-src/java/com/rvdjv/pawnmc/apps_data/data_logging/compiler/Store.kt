package com.rvdjv.pawnmc.apps_data.data_logging

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.rvdjv.pawnmc.apps_data.data_config.AppStorage
import java.io.File

/**
 * One unified SQLite compile-log for the whole app, one row per compile.
 *
 * ---------------------------------------------------------------------------
 * SIDES OF THIS FILE
 * ---------------------------------------------------------------------------
 * 1. SCHEMA CONSTANTS  - every table/column/index name is declared once as a
 *    Kotlin `const val`. Nothing below ever inlines a literal column name, so
 *    the CREATE TABLE statement, the ContentValues and the cursor reads are
 *    all *assembled from these variables* and can never drift apart.
 * 2. HELPER            - the SQLiteOpenHelper that builds the table from those
 *    constants on create and enables WAL so reads never block a compile write.
 * 3. WRITES            - [record] validates an entry, converts it through
 *    [Entry.toContentValues] (which references the same constants) and prunes
 *    rows past the cap with a DELETE also built from the constants.
 * 4. READS             - [totalEntries] for the badge, [recentEntries] for any
 *    log viewer; both unwrap through runCatching so a locked or mid-migration
 *    database degrades to "no data" instead of crashing the caller.
 * ---------------------------------------------------------------------------
 */
object _compiler_store {

    /** Every compile row keeps these cells. */
    data class Entry(
        val timestamp: Long,
        val sourcePath: String,
        val sourceName: String,
        val exitCode: Int,
        val durationMs: Long,
        val compilerVersion: String,
        val output: String
    )

    // ------------------------------------------------------------- schema side
    // Names only, no SQL: the statements further down interpolate these, which
    // is what keeps the schema and every reader/writer locked to one source.

    /** Database file name, placed inside [AppStorage.logsRoot]. */
    private const val DB_NAME = "_data_compiler.db"

    /** Database name used by older builds; renamed once to [DB_NAME]. */
    private const val LEGACY_DB_NAME = "compiler_logging.db"

    /** The single table of this store. */
    private const val TABLE = "_compiler_logging_"

    /** Column: autoincrement row id, also the pruning key. */
    private const val C_ID = "_id"

    /** Column: epoch millis of the compile finish. */
    private const val C_TIMESTAMP = "timestamp"

    /** Column: absolute path of the compiled source file. */
    private const val C_SOURCE_PATH = "source_path"

    /** Column: file name only, for compact list rows. */
    private const val C_SOURCE_NAME = "source_name"

    /** Column: compiler process exit code (0 = success). */
    private const val C_EXIT_CODE = "exit_code"

    /** Column: wall-clock compile duration in milliseconds. */
    private const val C_DURATION_MS = "duration_ms"

    /** Column: compiler version label chosen for that run. */
    private const val C_COMPILER_VERSION = "compiler_version"

    /** Column: raw compiler output text (errors, warnings, success banner). */
    private const val C_OUTPUT = "output"

    /** Row cap; old compiles are pruned after each write. */
    private const val MAX_ROWS = 500

    /** Index over the timestamp, keeps "newest first" reads cheap. */
    private const val IDX_TIME = "idx_logs_time"

    /** Index over the source path, keeps per-file filtering cheap. */
    private const val IDX_SOURCE = "idx_logs_source"

    // -------------------------------------------------------------- helper side

    private class Helper(context: Context, dir: File) :
        SQLiteOpenHelper(context, File(dir, DB_NAME).absolutePath, null, 1) {

        override fun onCreate(db: SQLiteDatabase) {
            // CREATE TABLE assembled from the column constants above: rename a
            // column once and schema, inserts and reads all follow together.
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS $TABLE (" +
                    "$C_ID INTEGER PRIMARY KEY AUTOINCREMENT, " +
                    "$C_TIMESTAMP INTEGER NOT NULL, " +
                    "$C_SOURCE_PATH TEXT NOT NULL, " +
                    "$C_SOURCE_NAME TEXT NOT NULL, " +
                    "$C_EXIT_CODE INTEGER NOT NULL, " +
                    "$C_DURATION_MS INTEGER NOT NULL, " +
                    "$C_COMPILER_VERSION TEXT NOT NULL, " +
                    "$C_OUTPUT TEXT NOT NULL)"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS $IDX_TIME ON $TABLE ($C_TIMESTAMP DESC)")
            db.execSQL("CREATE INDEX IF NOT EXISTS $IDX_SOURCE ON $TABLE ($C_SOURCE_PATH)")
        }

        override fun onConfigure(db: SQLiteDatabase) {
            // WAL lets a read (e.g. the total-count badge) run while a compile row
            // is being written without blocking the writer.
            setWriteAheadLoggingEnabled(true)
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
    }

    /** Lazily opened handle; one per process, guarded against concurrent first use. */
    @Volatile
    private var helper: Helper? = null

    private fun helperFor(context: Context): Helper? {
        helper?.let { return it }
        synchronized(this) {
            helper?.let { return it }
            // Double-checked lazy init: the fast path returns the cached helper
            // without locking; only the first caller enters the synchronized block.
            // Opening can fail (storage revoked mid-session), so it is wrapped and
            // a null is cached-in-place meaning "unavailable" - callers then see
            // empty data instead of an exception.
            return runCatching {
                val root = AppStorage.logsRoot(context)
                migrateLegacyDbFile(root, LEGACY_DB_NAME, DB_NAME)
                Helper(context.applicationContext, root)
            }.getOrNull().also { helper = it }
        }
    }

    // -------------------------------------------------------------- write side

    /** Records one finished compile as a single row ("cell") and prunes old rows. */
    fun record(context: Context, entry: Entry) {
        // Validation first: a half-formed row would poison every later reader.
        if (!entry.isValid()) return
        val store = helperFor(context) ?: return
        runCatching {
            store.writableDatabase.use { db ->
                // `use` closes the database handle even when the insert throws,
                // so a failed write cannot leak the connection.
                db.insert(TABLE, null, entry.toContentValues())
                pruneOldRows(db)
            }
        }
    }

    private fun Entry.isValid(): Boolean =
        timestamp > 0L && sourcePath.isNotBlank() && sourceName.isNotBlank() &&
            durationMs >= 0L && compilerVersion.isNotBlank()

    private fun Entry.toContentValues() = ContentValues().apply {
        // Keys are the schema constants, not literals: a column rename updates
        // this mapping automatically instead of silently writing into a void.
        put(C_TIMESTAMP, timestamp)
        put(C_SOURCE_PATH, sourcePath)
        put(C_SOURCE_NAME, sourceName)
        put(C_EXIT_CODE, exitCode)
        put(C_DURATION_MS, durationMs)
        put(C_COMPILER_VERSION, compilerVersion)
        put(C_OUTPUT, output)
    }

    private fun pruneOldRows(db: SQLiteDatabase) {
        // Retention DELETE built from the constants and the row cap: keep the
        // newest MAX_ROWS rows (by timestamp), drop everything older.
        db.execSQL(
            "DELETE FROM $TABLE WHERE $C_ID NOT IN (" +
                "SELECT $C_ID FROM $TABLE ORDER BY $C_TIMESTAMP DESC LIMIT $MAX_ROWS)"
        )
    }

    // --------------------------------------------------------------- read side

    /** Total number of logged compiles; used for the "total file logging" readout. */
    fun totalEntries(context: Context): Int {
        val store = helperFor(context) ?: return 0
        return runCatching { readTotal(store.readableDatabase) }.getOrDefault(0)
    }

    private fun readTotal(db: SQLiteDatabase): Int =
        db.rawQuery("SELECT COUNT(*) FROM $TABLE", null).use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }

    /** Latest recorded compile rows, newest first, used by any log viewer. */
    fun recentEntries(context: Context, limit: Int = 50): List<Entry> {
        val store = helperFor(context) ?: return emptyList()
        // Limit is clamped into 1..MAX_ROWS so a caller passing 0 or a negative
        // number cannot ask SQLite for a nonsense window.
        val safeLimit = limit.coerceIn(1, MAX_ROWS)
        return runCatching { readRecent(store.readableDatabase, safeLimit) }.getOrDefault(emptyList())
    }

    private fun readRecent(db: SQLiteDatabase, limit: Int): List<Entry> =
        db.query(
            TABLE, null, null, null, null, null, "$C_TIMESTAMP DESC", limit.toString()
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(cursor.toCompilerEntry())
            }
        }

    private fun android.database.Cursor.toCompilerEntry() = Entry(
        // Column indices come from the schema constants via getColumnIndexOrThrow,
        // so an out-of-date reader fails loudly in development instead of reading
        // a neighbour column silently in production.
        timestamp = getLong(getColumnIndexOrThrow(C_TIMESTAMP)),
        sourcePath = getString(getColumnIndexOrThrow(C_SOURCE_PATH)),
        sourceName = getString(getColumnIndexOrThrow(C_SOURCE_NAME)),
        exitCode = getInt(getColumnIndexOrThrow(C_EXIT_CODE)),
        durationMs = getLong(getColumnIndexOrThrow(C_DURATION_MS)),
        compilerVersion = getString(getColumnIndexOrThrow(C_COMPILER_VERSION)),
        output = getString(getColumnIndexOrThrow(C_OUTPUT))
    )
}
