PawnMC CI Workflow Guide


.github/READFIRST.rst documents the GitHub Actions workflow (``ci.yml``), the
Gradle tasks, and the unit-test layout for the host app (``app/``) and the
embedded PocketSAMP module (``thirdparty/PocketSAMP``).

Repository layout


``.github/workflows/ci.yml``
    Workflow GitHub Actions: job Build & Lint (matrix flavor ``nougat`` dan
    ``newer``), job debug Newer, dan job Unit Tests.

``app/src/source/main-src``
    Kode app bersama (Kotlin, resource, manifest); asset TOML ada di
    ``native/data``.

``app/src/source/nougat-src`` / ``newer-src``
    Pohon sumber per flavor (Android 7/8 dan Android 8+).

``native/cpp``
    JNI compiler bridge (``.cc``, ``.h``) dan ``CMakeLists.txt``.

``native/test/app``
    Unit test host app (``unit/``) dan instrumented test (``instrumented/``).

``thirdparty/PocketSAMP``
    Modul runtime server tertanam; unit test-nya di ``app/src/test``.

CI workflow


Workflow ada di ``.github/workflows/ci.yml``, berjalan pada push (``main``,
``develop``), pull request ke ``main``, dan trigger manual. Setiap job memakai JDK
17 (Temurin) dengan Gradle cache dipulihkan lebih dulu.

Build and release


* ``./gradlew :app:externalNativeBuildNougatRelease`` /
  ``:app:externalNativeBuildNewerRelease`` - build the native compiler bridge.
* ``./gradlew assembleNougatRelease`` dan ``assembleNewerRelease`` - build dua
  release APK.
* ``./gradlew assembleNewerDebug`` - debug build Android 8+.
* ``./gradlew lintNougatRelease`` / ``lintNewerRelease`` - Android lint per flavor.

Unit tests


* ``./gradlew test`` menjalankan unit test host app dan PocketSAMP.
* Hasil tes diunggah sebagai artifact ``test-results``
  (``app/build/reports/tests/`` dan
  ``thirdparty/PocketSAMP/app/build/reports/tests/``).

Unit-test layout


Host app


Sources live in ``native/test/app/unit/java/com/rvdjv/pawnmc/``, grouped by
feature folder:

* ``apps_data/data_compiler`` - ``AmxToArchiveThresholdTest``,
  ``BracketRunScannerTest``, ``CompileBanterSuppressionTest``,
  ``CompileBanterTest``, ``CompileBracketScanTest``, ``CompileFileMarksTest``,
  ``CompilerVersionSelectionTest``, ``DetectionTest``, ``ExplainHintsTest``,
  ``ExplanationsTest``, ``ExplanationTableTest``, ``FailTest``,
  ``InspectorFileReadTest``, ``OutputDisplayTest``, ``SuccessTest``.
* ``apps_data/data_config`` - ``AppLocalizationTest``,
  ``AppStorageTemplateTest``, ``ContentConfigFileTest``, ``ContentConfigTest``,
  ``PathStoreTest``, ``StarStorageTest``, ``WorkspaceTabsMirrorTest``.
* ``apps_data`` lain - ``LibraryStoreTest``, ``ConsoleLogFormatterTest``,
  ``InternTomlTest``, ``ServerConfigTest`` (data_syntax),
  ``ReleaseMappingConfigTest``, ``UpdateManagerTest``.
* ``user_interface`` - ``VerticalScrollbarSourceTest``, ``MarkdownOutputTest``,
  ``EditorJumpTest``, ``EditorClosedTabTest``, ``EditorSaveAsCopyTest``,
  ``EditorTest``, ``SourceStagingTest``, ``SyntaxHighlightStateTest``,
  ``WorkspacePanelSourceTest``, ``WorkspaceRestoreTest``,
  ``ExternalDocumentNameTest``, ``InspectorMarkerColorTest``,
  ``StartupScrambleTest``.

Catatan: tidak ada test Filesystem/ignore-case yang tersisa karena alur filesystem
sudah dihapus; ``CaseConversion`` hanya lookup baca dan dicakup oleh
``InspectorFileReadTest``.

PocketSAMP module


Location: ``thirdparty/PocketSAMP/app/src/test/java/com/pocketsamp/server/``

* ``ServerConfigTest`` - membaca/menulis ``server.cfg`` dan parsing nilai.
* ``RuntimeArchiveIntegrityTest`` - keamanan ekstraksi arsip.
* ``FileManagerIconTest`` - set icon File Manager.

How to add a new test


1. Buat file Kotlin di folder unit-test yang sesuai.
2. Tambahkan class dengan method ``@Test``.
3. Gunakan ``org.junit.Assert`` untuk asersi.
4. Jalankan lokal dengan ``./gradlew test`` atau andalkan CI.

Gradle commands


::

  ./gradlew assembleDebug                    # build debug app
  ./gradlew assembleNewerRelease            # release APK Android 8+
  ./gradlew assembleNougatRelease           # release APK Android 7/8
  ./gradlew test                            # host app unit tests
  ./gradlew clean                           # remove build outputs

Notes


* Test unit tidak memakai jaringan; fixture dibuat di direktori temp lalu dihapus.
* Di lingkungan lokal ini tidak ada Gradle/gradlew/Java; build dan test berjalan
  di GitHub Actions.
