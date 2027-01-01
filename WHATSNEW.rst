WHAT'S NEW
==========

Syntax highlighter switch and shorter compiler paths
----------------------------------------------------

* The editor options menu now has a **Disable syntax highlighter** switch (an
  ``X`` icon) right after *Hide floating buttons*. Its state comes from the
  ``Documents/PawnMC/_noSyntaxH`` marker: the marker's presence turns syntax
  colouring off (plain default text colour), and removing it turns colouring back
  on. The marker is re-read whenever the editor opens, and the change applies to
  the open file and any file opened afterwards without touching the document text.
* The Explainer's syntax-colour integrity checks are skipped while the highlighter
  is disabled, so the missing colour is never treated as damage. All other
  Explainer checks keep running, including the unclosed-bracket ``cause2`` scan.
* Compiler output on screen now drops the ``/storage/emulated/0`` prefix, so a
  line reads ``/Download/gamemodes/ATRP.pwn(5492) : error 17: ...``. This applies
  to the main output panel and the Workspace panel; the raw compiler output keeps
  the full path for jumping and log export.

Unclosed-bracket explainer (cause2), explainer prefix, and console log streaming
--------------------------------------------------------------------------------

* The main console startup log is now printed as an ``o``-prefixed indented tree
  (``o [...]``, fields one level deeper, device fields two levels deep)
  and revealed one line per second while the main screen is visible. Leaving the
  main screen cancels the reveal immediately and keeps the lines already printed.
* Explainer comments now start with ``//// **{{COMPILER}}`` instead of the old
  ``//// [cause]`` prefix, so a hint is recognisable at a glance.
* After a compile with Explain Output enabled, workspace files (``.pwn``, ``.pawn``,
  ``.p``) not yet checked are scanned for an unclosed ``(`` or ``[`` that turns the
  following lines into one continuous orange colour run. When a run is found, a
  second explainer (``[cause2] ...``) is added to ``injector_data.json`` for the
  opening line and the next three lines, riding along with the main ``[cause]``
  hint on lines that already have one (``//// ... [cause] ... [cause2] ...``).
* The first such file is opened automatically in the editor, jumps to the run
  line, and two toasts announce it: ``Opened: <name>`` followed by the localized
  explanation of the unclosed-bracket problem.
* Checked files are remembered in ``Documents/PawnMC/compiler/explainer_checked.json``
  so the next compile checks the next batch of workspace files instead.

Star minigame setting and console tweaks
----------------------------------------

* Settings now has a **Star Minigame** switch after the Compiler Options section.
  The Star minigame is off by default and only appears after a compile when the
  switch is turned on.
* The main-screen Compile button turns orange when no file is selected.
* The Database Portal scrollbar can now be clicked or dragged to move the
  transcript, like the Console scrollbar.
* The PocketSAMP floating rail box can be dragged when none of its circle buttons
  remain inside it.

__addressof handler, starter templates with default.inc
-------------------------------------------------------

The starter experience and the compiler recovery got clearer:

* The ``__addressof`` handler now applies only in **Auto** mode. When a compile
  reports ``error 17: undefined symbol "__addressof"`` the compiler is switched
  to 3.10.11 automatically (3.10.7 only; a compiler that already is 3.10.11 is
  left alone), and the usual "restart to apply the compiler switch"
  notification explains that the app needs a restart.
* ``default.inc`` is written beside ``normal.pwn``, ``error.pwn`` and
  ``warning.pwn`` in ``Download/.Pawn-MC/template/``. It declares
  ``native print(const string[]);`` and
  ``native printf(const format[], {Float,_}:...);``, so the starter templates
  call ``print()`` / ``printf()`` directly without an ``#include <console>``.
* ``normal.pwn`` now prints a greeting, and ``error.pwn`` / ``warning.pwn`` no
  longer carry their own ``native print`` declaration.

Editor clipboard and save fixes
-------------------------------

* Pasting on a Windows-hosted emulator no longer picks the wrong clipboard
  item: when the Windows clipboard holds several items, the last non-blank
  item (the one the user actually picked at the bottom) is pasted instead of
  the first one.
* Save / Save As writes the editor text to the chosen destination and verifies
  it landed. A SAF write that silently dropped the bytes used to leave an empty
  file; the write now confirms the content and reports an error instead of
  claiming success. Workspace saves go through a staged file that is renamed
  over the target, so a half-written file never replaces a good one.

Section rules in more dialogs
-----------------------------

The thin ``SectionRule`` divider that already separated title and body in the
Developer Portal docs and the Star minigame now also appears under the title in
the save/save-as, new file, new folder, unsaved-changes, jump-to-line, hash
generator, about, theme, language, auto-close, background, permissions and
download-result dialogs.

Task-finished sound and notification
------------------------------------

Finishing a compile (main screen or editor) and the PocketSAMP server stopping
now play a short chime and post a notification in the shade:

* a successful compile chimes with a rising tone, a failed compile with a
  falling one; the notification names the file, the result and the compile
  time;
* when the PocketSAMP server stops (clean stop or crash) a notification reports
  that the server is no longer running.

Startup console report
----------------------

The console now starts with useful detail from the first open:

* the compiler archive ``<abi>.zip`` in the APK with its size, SHA-256 and MD5,
  plus its entries;
* the unpacked ``library/<abi>/`` files with size, ELF ABI check and SHA-256;
* a breakdown of ``Documents/PawnMC``: every top-level entry, file counts, the
  template folder with its files, and the library folder.

Star compile minigame
---------------------

A small click-the-star minigame now appears when a compile starts. The panel
can be dragged, expanded, hidden for the session, or closed; the session score
is saved when the panel closes.

* The running total lives in a single file under
  ``Documents/PawnMC/compiler/totalstar/``. The total is the *file name*, and the
  content is ``_``.
* Each star adds **two** to the number in the file name, so 241 stars are stored
  as a file named ``482``. A plain ``241`` (or ``999``) is not a valid encoded
  total: renaming the file does not count as fair, and an invalid name resets the
  total to ``0``.
* An empty ``_DO_NOT_EDIT_`` file sits in the same folder as a warning.
* Every tap plays a random short sound picked from at least eight combinations.
* The Star button help lists the full ``Documents/PawnMC/compiler/totalstar``
  path and explains the encoding.
* Slow-compile banter (the console mockery when a build takes long) is reduced by
  the star total: below 100 stars it always shows, from 100 stars it is hidden
  80% of the time, from 500 stars 50% of the time, and from 900 stars it never
  shows (a code-only toggle ``CompileBanter.HARD_DISABLE_TOP_TIER`` disables that
  top tier outright).
* The ``._nostar`` marker (Developer Portal ``nostar enable``) still hides the
  panel for the next compiles.

Demo templates get their own tabs, and their explainer back
-----------------------------------------------------------

The starter templates from the last update got some follow-up care:

* ``error.pwn`` and ``warning.pwn`` now open as workspace tabs beside
  ``normal.pwn`` whenever the starter templates are written, so the error and
  warning demos sit one tab away exactly like the starter itself.
* Compiles started from the Developer Portal now tell the Explainer which file
  was compiled. Without that, error.pwn's diagnostics were recorded under the
  previous compile's file and the console printed no ``<<error>>`` lines at
  all.
* The Explainer also keys its explanation off the located diagnostic instead of
  the first severity word anywhere on the line: ``error.pwn(5) : error 017``
  used to resolve to the ``error`` inside the filename — which carries no code
  — so those lines got no explanation, while any other filename worked fine.
  Both demo filenames are now covered by regression tests.

A friendlier interface, download dialogs, and friendlier starter files
----------------------------------------------------------------------

This update is mostly about the interface — the main screen, the editor, and the
PocketSAMP rail all got small touches that add up to a much nicer everyday feel.

Download your compile results
~~~~~~~~~~~~~~~~~~~~~~~~~~~~~

The download button next to the compiler output now understands what actually
happened:

* If the compile succeeded and a `.amx` was produced, tapping download first asks
  what you want to save — the compiled `.amx` archive or the compile log
  (`.log`). Either way you pick the destination yourself, just like a normal
  "Save as" dialog (the `.amx` uses a folder picker, the log uses the usual file
  save dialog).
* If the compile failed there is no `.amx`, so no question is asked: the log save
  dialog opens straight away.
* The same behaviour works in the editor's workspace panel, not only on the main
  screen.

PocketSAMP rail icons
~~~~~~~~~~~~~~~~~~~~~

The Help page button used to show a stray icon instead of the circled letter it
should have. That is fixed — the rail is now a proper circled-letter set again.
The sequence is no longer named after the plain alphabet either: it now reads as
an X-series, X1, X2, X3 and so on down the rail (the return-to-PawnMC button
keeps its letter A, and the hide/show button keeps its X).

Status dot polish
~~~~~~~~~~~~~~~~~

After the old "SUCCESS FAILED IDLE" text was removed from the status chip, the
little colour dot sat far too close to the copy-output button. It now keeps a
comfortable distance. While a compile is running the dot glows Sky Blue
(`#38BDF8`) and swaps to the usual green/red once the run settles.

Light section containers
~~~~~~~~~~~~~~~~~~~~~~~~

The three big containers on the main screen — the selected-file card (the one
with the Browse File / Compile buttons), the compiler output box, and the
settings promo card — no longer paint themselves near-black from the dark theme.
They all share a soft paper white (`#E6E5E3`) now, so the screen reads lighter
without losing the dark-scheme typography.

Save All or Save As — your call
~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~

The editor's shared save button used to guess: with dirty workspace files it did
"Save All", otherwise it silently became "Save As". When a workspace folder is
open it now asks first, with a small two-button dialog (localized) — "Save All"
or "Save As" — so the behaviour never surprises you. Without an open workspace
nothing changed: it simply offers Save As.

normal.pwn, error.pwn, and warning.pwn
~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~

The built-in starter template was renamed from `blank.pwn` to `normal.pwn`
(existing installs migrate on first run). Two demo sources are now written next
to it and are opened automatically when nothing else is in the workspace:

* ``error.pwn`` — a file that deliberately fails to compile (duplicate
  declarations, a missing semicolon, an undefined variable, broken syntax). Handy
  for trying the error explanations without a project of your own.
* ``warning.pwn`` — a file that compiles but warns (unused variables, an
  assignment inside ``if``, loose indentation, unreachable code).

Both live in ``Download/.Pawn-MC/template/`` and are never overwritten once you
edit them.

Compiler: the opened file's cache copy is no longer treated as the project
--------------------------------------------------------------------------

Opening `main.pwn` from somewhere like `Download/user_project/gamemodes/` used to
break include auto-detection more often than it should. The file was sometimes
copied into the app cache and the compiler was pointed at that copy
(`.../cache/open/main.pwn`). Everything around the real project was then gone:

* `pawno/include` and `qawno/include` sat in `Download/user_project/`, which the
  cache copy knows nothing about, so detection walked the cache parents and found
  nothing.
* An empty `include/` folder was even created next to the copy, and that empty
  folder could end up as the include root instead of the real `pawno/include`.
* The `.pwn` files next to `main.pwn` (`utils.pwn` and friends) were not copied,
  so `#include "utils"` failed too.
* And it only happened sometimes: the file picker kept the real path when it
  could, while "Open with" / `content://` intents always copied to the cache.

What changed:

* The real path is always tried first. If the document maps back to shared
  storage, nothing is copied at all and the compiler runs on the file the user
  actually has.
* If a copy is really needed, the whole project folder is copied instead of one
  file. The folder that owns `include/`, `pawno/`, `qawno/`, `includes/` (or the
  `gamemodes/` folder itself) is copied into `cache/open/<project>-<nano>/` with
  the same layout, so `pawno/include` and the sibling `.pwn` files travel along.
  Providers that do not expose a plain path are walked through the storage
  framework instead, so the copy still works there.
* A single document copy is kept only as a last resort (a zip entry, or a folder
  too large to copy).
* Copies are marked, and when the original folder is readable the editor shows
  the workspace under that folder, not under an empty cache folder.
* Include auto-detection now only reports folders that actually exist. It no
  longer invents a `projectRoot/include`, so no empty folder is created anymore.
* Include paths that were added automatically for one file are dropped when you
  move to another file. The previous project's `pawno/include` no longer stays in
  front of the compiler's search order for the next one. Paths you added by hand
  are never touched, and stale cache include paths are pruned on startup.

The same rules apply to `Compiler.kt` and `Detection.kt`, which is where the
auto-detection and the include discovery live.

Editor highlight: symbols, numbers, and hex colours
---------------------------------------------------

The PawnMC editor now paints Pawn code more sharply. A few colours were added
and adjusted so symbols and numbers are easier to recognize at a glance.

Tags and symbols in enumerations
~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~

Previously only the ``tag:`` prefix inside an ``enum`` was coloured. Now the
symbol name that follows it is painted orange too, like a variable/symbol name:

.. code-block:: pawn

    enum {
      tag:name,      // "name" is now orange like a variable / symbol
      tag:name2
    };

The ``tag:`` itself keeps its own type colour (e.g. green), so both parts of
the tag declaration are visible.

Numbers and symbol names in ``[]`` ``()`` and after ``=``
~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~

Numbers and symbol names that appear after ``=``, inside square brackets
``[]``, or inside parentheses ``()`` are also painted orange:

.. code-block:: pawn

    main() {
      const MAX_PERFECT = 200;     // 200 is orange
      new perfect[200];            // 200 is orange
      new perfect2[MAX_PERFECT];   // MAX_PERFECT is orange
      new perfect3 = perfect_function(0);  // 0 is orange
      new perfect4 = 0;            // 0 is orange
      new perfect5 = perfect_function(perfect4);  // perfect4 is orange
    }

Hex colour literals ``0x``
~~~~~~~~~~~~~~~~~~~~~~~~~~

Text starting with ``0x`` is checked to see whether it is a valid colour
(6 or 8 hexadecimal digits). When valid, the text is painted with that exact
colour:

.. code-block:: c++

    #define color_grey (0xAFAFAFAA)   // 0xAFAFAFAA is painted grey

PocketSAMP server start: detailed errors and MariaDB isolation
--------------------------------------------------------------

When the SA-MP server refuses to start, the console now shows *why* instead of
just a generic message:

.. code-block:: text

    $System [Runtime] The server refused to start. (Exec format error)

The failure reason is captured from the process launcher
(``ThirdProcess.lastStartFailure``) and forwarded through
``Server.lastStartFailure`` so ``RuntimeService`` can append it to the
refused-to-start line. This covers ``Exec format error``, missing ELF
binaries, FUSE exec failures on shared storage, and any other
``ProcessBuilder.start()`` exception.

MariaDB/MySQL setup failures no longer touch the server pipe or runner:

* MariaDB initialization runs independently of the SA-MP launch. A missing or
  broken MariaDB only closes SQL access; it never holds up the game server.
* ``startDatabaseInitialization()`` logs its own failure reason (with the exact
  cause, e.g. bootstrap exit code or linker banner) and then reports MariaDB as
  optional — the SA-MP server still starts.
* Server and MariaDB use separate ``ThirdProcess`` instances, so a database
  crash or restart can never flood or break the server's stdout pipe.

CI warning fixes
----------------

Several CI build warnings were addressed:

* The deprecated `ZipFile(File)` constructor, `nextTarEntry`, and
  `fileNameString` in `third_multi_archive.kt` are marked with
  ``@Suppress("DEPRECATION")`` so they no longer surface as warnings.
* Usage of the opt-in-required `resetReplayCache` API in
  `third_process.kt` and `third_server.kt` is marked with
  ``@OptIn(ExperimentalCoroutinesApi::class)``.
* Calls on the nullable `java.io.File?` receiver in `FileManagerSearchTest.kt`
  are fixed with safe calls ``?.``.
* The `kotlin.String?` vs `kotlin.String` type mismatch in
  `ExplanationTableTest.kt`, `InternTomlTest.kt`,
  `ReleaseMappingConfigTest.kt`, `VerticalScrollbarSourceTest.kt`, and
  `WorkspacePanelSourceTest.kt` is fixed by appending ``.orEmpty()`` to the
  result of `System.getProperty("user.dir")`.
* Test function names in `ExplanationTableTest.kt` containing `%`
  (which causes problems on Windows file names) were renamed so they no
  longer contain that character.

Note
----

No local build or test was run here because Java/Gradle/Gradlew are not
available, so the changes were not tested locally before committing.
