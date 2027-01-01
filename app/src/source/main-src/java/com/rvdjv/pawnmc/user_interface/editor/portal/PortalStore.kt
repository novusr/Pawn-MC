package com.rvdjv.pawnmc.user_interface.editor.portal

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.Log
import com.rvdjv.pawnmc.apps_data.data_config.AppStorage
import java.io.File

/** Persistent Developer Portal transcript, kept across app/process restarts. */
internal object PortalStore {

    private const val DB_NAME = "developer_portal.db"
    private const val TABLE = "entries"
    private const val C_ID = "id"
    private const val C_COMMAND = "command"
    private const val C_OUTPUT = "output"
    private const val C_MARKDOWN = "markdown"
    private const val C_SHOW_PROMPT = "show_prompt"
    private const val C_SOURCE_PATH = "source_path"
    private const val C_DURATION = "duration_label"
    private const val MAX_ROWS = 200

    private class Helper(context: Context, file: File) :
        SQLiteOpenHelper(context, file.absolutePath, null, 1) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE $TABLE (" +
                    "$C_ID INTEGER PRIMARY KEY AUTOINCREMENT, " +
                    "$C_COMMAND TEXT NOT NULL, " +
                    "$C_OUTPUT TEXT NOT NULL, " +
                    "$C_MARKDOWN INTEGER NOT NULL DEFAULT 0, " +
                    "$C_SHOW_PROMPT INTEGER NOT NULL DEFAULT 1, " +
                    "$C_SOURCE_PATH TEXT, " +
                    "$C_DURATION TEXT)"
            )
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
    }

    @Volatile
    private var helper: Helper? = null

    private fun helperFor(context: Context): Helper? {
        helper?.let { return it }
        synchronized(this) {
            helper?.let { return it }
            return runCatching {
                val root = File(AppStorage.privateRoot(context.applicationContext), "portal")
                root.mkdirs()
                val privateFile = File(root, DB_NAME)
                val legacyFile = File(AppStorage.dataRoot(context.applicationContext), "portal/$DB_NAME")
                if (legacyFile.isFile && !privateFile.isFile && legacyFile.absolutePath != privateFile.absolutePath) {
                    runCatching { legacyFile.copyTo(privateFile, overwrite = false) }
                        .onFailure { Log.e("PortalStore", "Could not migrate legacy portal database", it) }
                }
                Helper(context.applicationContext, privateFile)
            }.getOrNull().also { helper = it }
        }
    }

    fun load(context: Context, limit: Int = 24): List<PortalEntry> {
        val dbHelper = helperFor(context) ?: return emptyList()
        return runCatching {
            dbHelper.readableDatabase.rawQuery(
                "SELECT $C_COMMAND,$C_OUTPUT,$C_MARKDOWN,$C_SHOW_PROMPT,$C_SOURCE_PATH,$C_DURATION " +
                    "FROM $TABLE ORDER BY $C_ID DESC LIMIT ?",
                arrayOf(limit.coerceAtLeast(1).toString())
            ).use { cursor ->
                buildList {
                    while (cursor.moveToNext()) {
                        add(
                            PortalEntry(
                                command = cursor.getString(0),
                                output = cursor.getString(1),
                                markdown = cursor.getInt(2) != 0,
                                showPrompt = cursor.getInt(3) != 0,
                                sourcePath = cursor.getString(4),
                                durationLabel = cursor.getString(5)
                            )
                        )
                    }
                }.asReversed()
            }
        }.onFailure { Log.e("PortalStore", "Could not load portal database", it) }
            .getOrDefault(emptyList())
    }

    fun record(context: Context, entry: PortalEntry) {
        val dbHelper = helperFor(context) ?: return
        runCatching {
            dbHelper.writableDatabase.use { db ->
                val values = ContentValues().apply {
                    put(C_COMMAND, entry.command)
                    put(C_OUTPUT, entry.output)
                    put(C_MARKDOWN, if (entry.markdown) 1 else 0)
                    put(C_SHOW_PROMPT, if (entry.showPrompt) 1 else 0)
                    put(C_SOURCE_PATH, entry.sourcePath)
                    put(C_DURATION, entry.durationLabel)
                }
                db.insert(TABLE, null, values)
                db.execSQL(
                    "DELETE FROM $TABLE WHERE $C_ID NOT IN (" +
                        "SELECT $C_ID FROM $TABLE ORDER BY $C_ID DESC LIMIT $MAX_ROWS)"
                )
            }
        }.onFailure { Log.e("PortalStore", "Could not record portal entry", it) }
    }

    fun clear(context: Context) {
        val dbHelper = helperFor(context) ?: return
        runCatching {
            dbHelper.writableDatabase.use { db -> db.delete(TABLE, null, null) }
        }.onFailure { Log.e("PortalStore", "Could not clear portal database", it) }
    }
}
