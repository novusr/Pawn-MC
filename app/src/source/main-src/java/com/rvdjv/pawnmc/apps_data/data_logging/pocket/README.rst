pocket
======

English
-------

``_pocket_store`` - SQLite history for PocketSAMP's live server console,
separate from compiler output.

Every console line is classified into ``error`` / ``warning`` / ``info`` and
stored in ``console_logging.db``; at most 2000 lines are kept, with older rows
pruned after each write.

Sides of the file:

- Schema constants - a nested ``Schema`` object holds the database file, table,
  column and index names as ``const val`` values; the ``CREATE TABLE``, the
  insert and the queries all interpolate these variables.
- Helper - the ``SQLiteOpenHelper`` that builds the table from the constants.
- Writes - ``record`` classifies a line, converts it through
  ``toContentValues`` (same constants) and prunes the table.
- Reads - ``recentEntries`` returns the newest lines for any console viewer,
  unwrapped through ``runCatching`` so a locked database degrades to an empty
  list instead of crashing the UI.
