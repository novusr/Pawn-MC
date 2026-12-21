data_logging
============

History storage and log export. Every write runs on ``Dispatchers.IO`` and the
entry count is capped so the log folders cannot grow without bound.

English
-------

History storage and log export. Every write runs on ``Dispatchers.IO`` and the
entry count is capped so the log folders cannot grow without bound.

Files
-----

``compiler/Store.kt``
    ``_compiler_store`` - compile history: timestamp, source path, exit code,
    duration, compiler version, and raw output.

``pocket/Store.kt``
    PocketSAMP server output history.

``app/Store.kt``
    ``_app_crash_store`` - app crash reports (uncaught exceptions), stored in
    ``app_crash_logging.db`` inside ``Documents/PawnMC/logs`` and loaded back
    by PocketSAMP's Crash Info page.

``LogExport.kt``
    ``_log_export`` - log header (date, app version, device, compile info)
    plus ``.log`` file writing and clipboard copy with safe truncation for
    long logs.
