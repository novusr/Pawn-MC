package com.rvdjv.pawnmc.apps_data.data_logging

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.rvdjv.pawnmc.apps_data.data_config.AppStorage
import java.io.File

/**
 * Crash-report store for PawnMC itself: one SQLite database holding every
 * uncaught exception the app intercepted, one row per crash.
 *
 * The database lives in `Documents/PawnMC/logs` (the same public root the
 * compile log uses) so PocketSAMP - running inside the same process but with
 * its own crash file format - can read it back for the Crash Info page without
 * any private-storage barrier.
 */
object _app_crash_store {

    /** One intercepted app crash, ready to be written as a single row. */
    data class Entry(
        val timestamp: Long,
        val exceptionClass: String,
        val message: String,
        val threadName: String,
        val deviceInfo: String,
        val stackTrace: String,
        /** True for a caught/handled fault, false for an uncaught fatal crash. */
        val handled: Boolean = false
    )

    // ------------------------------------------------------------------ schema
    // Every identifier below is a Kotlin constant first, so the CREATE TABLE
    // statement is *assembled from variables* (item 8 of the brief) rather than
    // pasted as one opaque SQL string: the schema, the inserts and the reads all
    // reference the same names and can never drift apart.

    /** Database file name, placed under [AppStorage.logsRoot]. */
    private const val DB_NAME = "_data_crash.db"

    /** Database name used by older builds; renamed once to [DB_NAME] (see [migrateLegacyDbFile]). */
    private const val LEGACY_DB_NAME = "app_crash_logging.db"

    /** The single table of this store. */
    private const val TABLE = "_app_crash_logging_"

    /** Column: autoincrement row id, the pruning key. */
    private const val C_ID = "_id"

    /** Column: epoch millis of the crash. */
    private const val C_TIMESTAMP = "timestamp"

    /** Column: fully-qualified exception class, e.g. java.lang.IllegalArgumentException. */
    private const val C_EXCEPTION_CLASS = "exception_class"

    /** Column: throwable message, may be blank when the exception had none. */
    private const val C_MESSAGE = "message"

    /** Column: name of the thread the crash surfaced on. */
    private const val C_THREAD = "thread_name"

    /** Column: pre-rendered device/version block, same shape as PocketSAMP's reports. */
    private const val C_DEVICE_INFO = "device_info"

    /** Column: full stack trace text. */
    private const val C_STACK_TRACE = "stack_trace"

    /** Column: 1 for a handled (caught) fault, 0 for an uncaught crash. */
    private const val C_HANDLED = "handled"

    /** Schema version; 2 adds the `handled` column. */
    private const val DB_VERSION = 2

    /** Retention cap; older rows are pruned after every write. */
    private const val MAX_ROWS = 200

    /** Index over the timestamp, keeps "newest first" reads cheap. */
    private const val IDX_TIME = "idx_app_crash_time"

    // ------------------------------------------------------------------ helper

    private class Helper(context: Context, dir: File) :
        SQLiteOpenHelper(context, File(dir, DB_NAME).absolutePath, null, DB_VERSION) {

        override fun onCreate(db: SQLiteDatabase) {
            // CREATE TABLE built entirely from the column constants above: change a
            // name once and the schema, ContentValues and cursor reads all follow.
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS $TABLE (" +
                    "$C_ID INTEGER PRIMARY KEY AUTOINCREMENT, " +
                    "$C_TIMESTAMP INTEGER NOT NULL, " +
                    "$C_EXCEPTION_CLASS TEXT NOT NULL, " +
                    "$C_MESSAGE TEXT NOT NULL, " +
                    "$C_THREAD TEXT NOT NULL, " +
                    "$C_DEVICE_INFO TEXT NOT NULL, " +
                    "$C_STACK_TRACE TEXT NOT NULL, " +
                    "$C_HANDLED INTEGER NOT NULL DEFAULT 0)"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS $IDX_TIME ON $TABLE ($C_TIMESTAMP DESC)")
        }

        override fun onConfigure(db: SQLiteDatabase) {
            // WAL lets the Crash Info page read rows while a fresh crash row is
            // still being written, without blocking or corrupting either side.
            setWriteAheadLoggingEnabled(true)
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            if (oldVersion < 2) {
                // Older builds had no `handled` column: add it without touching data.
                runCatching {
                    db.execSQL("ALTER TABLE $TABLE ADD COLUMN $C_HANDLED INTEGER NOT NULL DEFAULT 0")
                }
            }
        }
    }

    /** Lazily opened handle; one per process, guarded against concurrent first use. */
    @Volatile
    private var helper: Helper? = null

    private fun helperFor(context: Context): Helper? {
        helper?.let { return it }
        synchronized(this) {
            helper?.let { return it }
            // Documents/PawnMC/logs when public storage is granted, private backup
            // otherwise; the store degrades to "no data" instead of crashing either way.
            return runCatching {
                val root = AppStorage.logsRoot(context)
                migrateLegacyDbFile(root, LEGACY_DB_NAME, DB_NAME)
                Helper(context.applicationContext, root)
            }.getOrNull().also { helper = it }
        }
    }

    // ------------------------------------------------------------------ writes

    /** Records one intercepted crash as a single row and prunes rows past [MAX_ROWS]. */
    fun record(context: Context, entry: Entry) {
        if (!entry.isValid()) return
        val store = helperFor(context) ?: return
        runCatching {
            store.writableDatabase.use { db ->
                db.insert(TABLE, null, entry.toContentValues())
                pruneOldRows(db)
            }
        }
    }

    private fun Entry.isValid(): Boolean =
        timestamp > 0L && exceptionClass.isNotBlank() && stackTrace.isNotBlank()

    private fun Entry.toContentValues() = ContentValues().apply {
        put(C_TIMESTAMP, timestamp)
        put(C_EXCEPTION_CLASS, exceptionClass)
        put(C_MESSAGE, message)
        put(C_THREAD, threadName)
        put(C_DEVICE_INFO, deviceInfo)
        put(C_STACK_TRACE, stackTrace)
        put(C_HANDLED, if (handled) 1 else 0)
    }

    private fun pruneOldRows(db: SQLiteDatabase) {
        // DELETE assembled from the table/column constants and the row cap.
        db.execSQL(
            "DELETE FROM $TABLE WHERE $C_ID NOT IN (" +
                "SELECT $C_ID FROM $TABLE ORDER BY $C_TIMESTAMP DESC LIMIT $MAX_ROWS)"
        )
    }

    // ------------------------------------------------------------------ reads

    /** Newest app-crash rows first; the PocketSAMP Crash Info page consumes this. */
    fun recentEntries(context: Context, limit: Int = 50): List<Entry> {
        val store = helperFor(context) ?: return emptyList()
        val safeLimit = limit.coerceIn(1, MAX_ROWS)
        return runCatching { readRecent(store.readableDatabase, safeLimit) }
            .getOrDefault(emptyList())
    }

    private fun readRecent(db: SQLiteDatabase, limit: Int): List<Entry> =
        db.query(
            TABLE, null, null, null, null, null, "$C_TIMESTAMP DESC", limit.toString()
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(cursor.toEntry())
            }
        }

    private fun android.database.Cursor.toEntry() = Entry(
        timestamp = getLong(getColumnIndexOrThrow(C_TIMESTAMP)),
        exceptionClass = getString(getColumnIndexOrThrow(C_EXCEPTION_CLASS)),
        message = getString(getColumnIndexOrThrow(C_MESSAGE)),
        threadName = getString(getColumnIndexOrThrow(C_THREAD)),
        deviceInfo = getString(getColumnIndexOrThrow(C_DEVICE_INFO)),
        stackTrace = getString(getColumnIndexOrThrow(C_STACK_TRACE)),
        handled = runCatching {
            val index = getColumnIndex(C_HANDLED)
            index >= 0 && getInt(index) != 0
        }.getOrDefault(false)
    )
}
