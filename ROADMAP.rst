PawnMC Roadmap
==============

Overview
--------

PawnMC is a Pawn editor and compiler for Android. It ships two Pawn compilers
(3.10.7 and 3.10.11) as native libraries, highlights syntax through the Sora
editor engine, and explains compiler messages in the app language. An optional
SA-MP + MariaDB runtime ships as a separate module so a local server can run
straight from the phone.

Current status
--------------

* Compile and target SDK 36, minimum SDK 24. The ``nougat`` flavor serves Android
  7/8 with minimum SDK 26 and the ``.legacy`` package suffix.

What works today
----------------

Editor and workspace
  * Workspace folders with an explorer, document tabs, workspace-wide search
    and replace, and live file watching.
  * Autocompletion from the Pawn symbol tables, plus ``native`` and ``forward``
    symbols declared in the file being edited.
  * Built-in Developer Portal: ``help``, ``docs``, ``pawncc``, ``switch``,
    ``which``, ``deviceinfo``, ``version``, ``nostar``, and the other non-shell
    commands.

Compiler
  * Two native compiler versions, ``pawncc`` detection next to the source file,
    and one-shot fallback to the other version when the error count passes the
    threshold.
  * No Filesystem conversion before compile: folder renames and backup folders
    were removed. ``CaseConversion.findFileIgnoreCase`` remains only as a
    read-only lookup for the Inspector and editor tab recovery.
  * Compiler message explanations read from ``native/data/_explainer.toml`` with
    an override in ``Documents/PawnMC/config``.
  * One SQLite log database for every compile.

Storage and updates
  * User data lives in ``Documents/PawnMC``, with a one-time migration and a JSON
    settings mirror that survives a reinstall.
  * GitHub update check with separate packages for Android 7/8 and Android 8-15.

Languages
  * Five interface languages: Indonesian, English, Spanish, Russian and Tagalog.
    A ``.toml`` asset that lacks a language falls back to English.

SA-MP runtime (thirdparty/PocketSAMP)
  * The 32-bit SA-MP server runs through the QEMU i386 translator, with MariaDB
    i386 on the same path.
  * Runtime archives are not bundled in the APK; they are downloaded once into
    ``Documents/PawnMC/storage`` and unpacked per archive.
  * Built-in screens: dashboard, console, database, crash logs and the
    ``server.cfg`` editor. Notification, log and database text follow the app
    language too.

Next
----

* Extend language coverage of the localization assets so every message, not just
  the interface, exists in all five languages and follows the English guide.
* Keep the SA-MP runtime behind a small interface so a QEMU or MariaDB package
  update never touches the UI code.
* Add tests for compiler version detection and the Inspector lookup.

Notes
-----

``thirdparty/PocketSAMP`` is a third-party component under the
``com.pocketsamp.server`` namespace. Its internal files use the ``third_`` prefix
and the ``configuration`` package uses ``Reader``/``Writer`` instead of repeating
the folder name.
