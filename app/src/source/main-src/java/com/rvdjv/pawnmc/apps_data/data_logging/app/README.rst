app
===

English
-------

``_app_crash_store`` - crash-report store for PawnMC itself: one SQLite
database holding every uncaught exception the app intercepted, one row per
crash.

The database lives in ``Documents/PawnMC/logs/app_crash_logging.db`` (the same
public root the compile log uses) so PocketSAMP - running inside the same
process but with its own crash file format - can read it back for the Crash
Info page without any private-storage barrier. At most 200 rows are kept; each
write prunes anything older.

Sides of the file:

- Schema constants - every table/column/index name is declared once as a
  ``const val``; the ``CREATE TABLE``, the ``ContentValues`` and the cursor
  reads are assembled from these variables.
- Helper - the ``SQLiteOpenHelper`` that builds the table from the constants
  and enables WAL so the Crash Info page can read while a fresh crash row is
  still being written.
- Writes - ``record`` validates an entry and prunes rows past the cap.
- Reads - ``recentEntries`` returns the newest crash rows for PocketSAMP's
  Crash Info page, wrapped in ``runCatching`` so an unreadable database
  degrades to empty data instead of crashing the viewer.
