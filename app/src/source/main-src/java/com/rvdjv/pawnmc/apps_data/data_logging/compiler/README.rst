compiler
========

English
-------

``_compiler_store`` - one unified SQLite compile log for the whole app, one row
per compile.

The database lives in ``Documents/PawnMC/logs/compiler_logging.db`` (the public
``PawnMC`` root) and keeps at most 500 rows: every write prunes anything older.

Sides of the file:

- Schema constants - every table/column/index name is declared once as a
  ``const val``; the ``CREATE TABLE`` statement, the ``ContentValues`` and the
  cursor reads are all assembled from these variables, so nothing inlines a
  literal column name and schema/read can never drift apart.
- Helper - a ``SQLiteOpenHelper`` that builds the table from the constants and
  enables WAL so a read never blocks a compile write.
- Writes - ``record`` validates an entry, converts it to ``ContentValues``
  referencing the same constants, and prunes rows past the cap.
- Reads - ``totalEntries`` for the badge and ``recentEntries`` for any log
  viewer, both wrapped in ``runCatching`` so a locked database degrades to
  empty data instead of crashing.
