=========================
PawnMC data assets (TOML)
=========================

This folder (``native/data/``) holds the localization and knowledge-base data
that PawnMC ships as assets. Everything here is plain TOML, versioned together
with the code, and consumed at runtime by the localizer, the Explainer, the
developer portal and the editor's symbol engine.

This file documents every ``*.toml`` file in this folder: what it is for, how
it is named, and what lives inside it.

-------------
Shared format
-------------

All four files follow the same conventions:

* **Five locales.** Every leaf carries ``en``, ``id``, ``es``, ``ru`` and ``tl``
  (English, Indonesian, Spanish, Russian and Filipino/Tagalog). ``en`` is the
  fallback when a locale is missing, unless the file says otherwise.
* **Table names mirror the app's lookup keys.** The reader asks for a dotted
  name plus a language, for example ``localizer.get("main.file.browse",
  language)``, so table headers are written exactly the way the app already
  passes the key around.
* **One language leaf per key.** A table holds the message variants; the reader
  picks the leaf that matches the current interface language.
* **2026 format.** Each file starts with a header comment describing its
  naming and format; keep those headers in sync when the format changes.

The four files are also bundled as assets by ``app/build.gradle.kts``
(``assets.srcDir(rootProject.file("native/data"))``), so they ship inside the
APK and are parsed at first use; nothing here is a build-time generated file.

===============
_explainer.toml
===============

Purpose: explains the Pawn compiler's own messages in plain language.

The compiler prints numbered errors, fatal errors and warnings. Each number
gets a table here, so when a compile fails the app can show a one-line human
explanation next to the raw compiler text instead of leaving the user to guess.

Naming and layout::

    [explain."013"]
    en = "Error 013: ...one-line cause..."

Table names are the message codes as strings; the Explainer takes the severity
word and code from a compiler line (for example ``error 013:``) and looks up
``explain."013"``.

Coverage:

* Codes **001-093** - compile errors.
* Codes **100-111** - fatal errors.
* Codes **200-239** - warnings.

The rows mirror every entry of ``errmsg[]``, ``fatalmsg[]`` and ``warnmsg[]``
in the Pawn compiler source (``sc5.c``). 147 message tables in total.

Style rules (from the file's own header):

* One line per explanation: the built-in message first, then the likely cause
  in one clause.
* Hint at the usual culprit (a duplicated ``#include``, a missing ``;``,
  ``=``, ``==``) rather than describing what the compiler checks.
* No hedging words such as "possibly" or "perhaps".
* The GUI markers (``<<error>>``, ``<<warning>>``, ``<<fatal error>>``) are
  **not** stored here - the Explainer adds them itself from the severity word
  on the compiler line.

================
_extraction.toml
================

Purpose: the main localization table of the app - every UI string a screen can
show, keyed the same way the Kotlin code looks it up.

Naming and layout::

    [main.file.browse]
    id = "Pilih File"
    en = "Browse File"
    ...

Every table name is an existing setting or screen key. Lookups use the same
dotted name the UI already passes to ``AppLocalization``, for example
``localizer.get("settings.general", language)`` reads the
``[settings.general]`` table here.

Top-level groups and what they cover (table counts):

* ``app`` (5) - app-level strings: the title, taglines shown on the main
  screen header, and similar one-off phrases.
* ``button`` - replaced by ``_titles.toml``: the button-info dialog is gone and
  the toast titles now live in their own file (see below).
* ``editor`` (103) - strings for the Xed editor screens: toolbar labels, save
  and search dialogs, workspace panel rows, the compile button, and the
  notice dialogs.
* ``main`` (70) - strings for the main screen: browse-file, compile, output
  panel (title, copy, download), status notices and the FAB actions.
* ``notice`` (1) - the shared notice phrases, such as the temporary starter
  file message ("``normal.pwn`` is a built-in template...") shown when the
  editor falls back to the starter template.
* ``settings`` (163) - every Settings screen label, section header, option
  description and value summary, including the compiler version labels,
  update-status messages, restart dialogs and accessibility labels.

If you add a new user-visible string, add a table here first - the Kotlin side
must be able to look it up by the same dotted key.

===============
_developer.toml
===============

Purpose: strings for the Developer Portal, PawnMC's in-app terminal
simulator (the ``pawncc`` console you can open from the editor).

Naming and layout::

    [terminal.help]
    id = "Daftar perintah..."
    en = "Commands you can use..."
    ...

One table per terminal key; the reader asks for the key plus the interface
language (for example ``get("terminal.docs", language)``), mirroring the same
dotted names the console already uses. Markdown bodies keep literal ``\n``
sequences and the reader expands them into real line breaks.

Contents (28 tables under ``terminal``):

* ``terminal.help`` - the full command list printed by ``help``: ``help``,
  ``docs``, ``pawncc <file> [flags]``, ``switch [version]``, ``clear`` (alias
  ``celar``), ``ls``, ``whoami``, ``time``, ``date``, ``which``,
  ``deviceinfo``, ``version``, ``github`` and ``disnotify``.
* ``terminal.docs`` - the longer documentation opened by ``docs``.
* ``terminal.disnotify.enabled / .disabled / .failed`` - the three replies the
  ``disnotify`` command gives; the toggle state is stored in
  ``Documents/PawnMC/._DISABLE_BUTTON_INFO``.
* ``terminal.error.*`` - parse and usage errors the console can report:
  an unclosed quote (``terminal.error.quote``), bad ``switch`` usage
  (``terminal.error.switch``), an invalid source path
  (``terminal.error.source``) and the remaining command/error strings.
* Response strings for ``pawncc``, ``ls``, ``whoami``, ``deviceinfo``,
  ``version`` and the rest of the built-in commands.

==============
_internal.toml
==============

Purpose: the Pawn language and SA-MP symbol database that powers the editor's
autocomplete, quick-symbol bar and symbol documentation popups.

Naming and layout::

    [item.KEYWORD]
    "new" = { en = "Declares a local or global variable", id = "...", ... }

    [native."a_vehicles.inc"]
    "GetPlayerVehicleID" = { en = "Returns the ID of the vehicle...", ... }

Table names reuse the existing kind and include names; the symbol itself is
the key inside the table. Every row contains all five locales and does not
rely on fallback.

Top-level groups:

* ``item`` - language-level symbols, grouped by kind:

  - ``item.DIRECTIVE`` - preprocessor directives (``#include``, ``#define``,
    ``#if``/``#elseif``/``#else``/``#endif``, ``#emit``, ``#pragma`` and
    friends) plus the pragmas themselves (``tabsize``, ``dynamic``,
    ``ctrlchar``, ``deprecated``, ``semicolon``).
  - ``item.KEYWORD`` - the language keywords: ``new``, ``static``, ``const``,
    ``stock``, ``public``, ``forward``, ``native``, ``hook``, ``enum``,
    ``state``, ``goto``, ``break``, and the rest.
  - ``item.TYPE`` - Pawn types (``Float``, ``bool``, ``File``, etc.).
  - ``item.CONSTANT`` - built-in constants and SA-MP defines.
  - ``item.OPERATOR`` - operators with their meaning.
  - ``item.FUNCTION`` - language functions not bound to an include.
  - ``item.CALLBACK`` - SA-MP callbacks (``OnGameModeInit``, ...).

* ``native`` - one table per SA-MP include, keyed by its file name:
  ``a_samp``, ``a_players``, ``a_vehicles``, ``a_3dtext``, ``a_actor``,
  ``a_artwork``, ``a_explosions``, ``a_gangzone``, ``a_http``, ``a_menu``,
  ``a_npc``, ``a_objects``, ``a_playertextdraw``, ``a_pvar``, ``a_sampdb``,
  ``a_svar``, ``a_textdraw``, ``amx``, ``core``, ``float``, ``NPC`` and
  ``string``. Each symbol entry is a short localized description shown in
  autocomplete and in the symbol docs popup.
* ``forward`` - the ``forward`` declarations pulled from the includes, stored
  alongside the natives (for example ``forward."a_samp.inc"``).

-----------
Adding data
-----------

1. Pick the right file: compiler message - ``_explainer.toml``; UI string -
   ``_extraction.toml``; terminal string - ``_developer.toml``; Pawn/SA-MP
   symbol - ``_internal.toml``.
2. Keep the dotted key the app already uses (or add both sides at once: the
   key here and the lookup in Kotlin).
3. Fill all five locale leaves; only ``_explainer.toml`` and
   ``_extraction.toml`` fall back to ``en``.
4. One line per explanation in the explainer; no hedges.

===============
_titles.toml
===============

Purpose: the titles of the button-info toasts. Each wrapped button shows a
short toast carrying only its title; these tables localize that title.

Naming and layout::

    [button.info.title.main.compile]
    id = "Kompilasi"
    en = "Compile"
    ...

The lookup key is ``button.info.title.<button id>``; a missing key falls back
to the caller-supplied label, so only buttons whose label differs from the
title really need an entry.
5. Keep the header comments at the top of each file accurate - they are the
   format contract the readers rely on.
