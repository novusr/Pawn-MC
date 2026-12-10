WHAT'S NEW
==========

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
-------------------------------------------------------------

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
