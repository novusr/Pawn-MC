C++ Native Compiler Bridge


Everything in ``native/cpp/`` is PawnMC code. The Pawn compiler itself is built
from the ``compilers/pawnc-3.10.7``, ``compilers/pawnc-3.10.11`` and
``compilers/pawnc-3.10.12`` submodules;
this folder supplies the ``pc_*`` back ends and the JNI surface the Kotlin layer
talks to. The Linux/POSIX build uses the ``.cc`` extension.

Two shared libraries are produced:

===============  =================  ====================================
Library          Submodule          Loaded from Kotlin as
===============  =================  ====================================
``pawnc3107``    ``pawnc-3.10.7``   ``System.loadLibrary('pawnc3107')``
``pawnc31011``   ``pawnc-3.10.11``  ``System.loadLibrary('pawnc31011')``
``pawnc31012``   ``pawnc-3.10.12``  ``System.loadLibrary('pawnc31012')``
===============  =================  ====================================

Both are built from the same bridge sources, so a fix applies to both compiler
versions at once. The bridge ships as ``libm.so``; the version libraries are
extracted to ``Documents/PawnMC/library/<abi>/`` and loaded with
``android_dlopen_ext``.

File map


``Compiler.cc``
    The JNI layer and the only file with ``JNIEXPORT``: ``compile``, ``getOutput``,
    ``getErrors``, ``setLibraryDirectory``, ``selectVersion``, ``getLoadError``, and
    ``JNI_OnLoad``. It loads the selected version library, binds its engine entries
    with ``dlsym``, marshals Kotlin ``Array<String>`` into ``char**``, appends the
    ``-D`` working directory for project-relative includes, and returns the
    captured result.

``Engine.cc``
    Entry points exported by a version library (``mc_compile_entry``,
    ``mc_output_entry``, ``mc_errors_entry``, cache directory setter).

``Bridge.h``
    Contract between the C++ files: ``MC_runner_*``, ``MC_buffer_*``,
    ``MC_source_*``, ``MC_files_*``, ``MC_asm_*``, ``MC_bin_*``, ``MC_temp_*``,
    ``MC_is_pawn_source_argument``, and ``MC_compile_on_worker_thread``.

``Compiler.h``
    Shared defines: ``MC_CACHE`` (``mkstemp`` template), ``MC_STACK`` (8 MB worker
    stack), log macros, and output ceilings ``MC_MAX_WARNINGS``, ``MC_MAX_ERRORS``,
    ``MC_MAX_BUFFER_SIZE``.

``Diagnostics.cc``
    ``MC_is_pawn_source_argument`` (what counts as a ``.pawn``/``.pwn``/``.p``/
    ``.inc`` path rather than a flag) and ``MC_compile_on_worker_thread``, which
    runs ``pc_compile`` on a thread with the 8 MB stack the recursive parser needs;
    thread creation failure falls back to a direct call.

``Buffer.cc``
    Reporting sinks ``pc_printf`` and ``pc_error``: output and error buffers,
    warning/error counters, and truncation notices. ``MC_buffer_result`` builds the
    ``Exit code: N`` string that ``Runner.kt`` parses.

``Source.cc``
    ``pc_opensrc`` and friends. Scripts are cached for one compile because a project
    re-reads the same ``#include`` many times; the cache is cleared at the start of
    each build.

``Files.cc``
    Stream back ends: ``pc_openasm`` (memory file), ``pc_openbin`` (buffered
    ``FILE``), and ``pc_createtmpsrc`` (``mkstemp`` in the app cache).

``CMakeLists.txt``
    Builds ``libm.so`` from ``MC_BRIDGE_SOURCES`` and the two version libraries from
    ``MC_ENGINE_SOURCES``; configures ``version.h`` from each submodule and falls
    back to the bundled ``version.h``.

Call flow of one compile


1. Kotlin calls ``NativeBridge.compile(args)``, which resolves to
   ``Java_com_rvdjv_pawnmc_apps_1data_data_1compiler_NativeBridge_compile``.
2. Previous buffers and source cache are dropped; the app cache directory is passed
   to the selected library.
3. ``MC_is_pawn_source_argument`` finds the source file in the argument list and its
   directory is appended as ``-D``.
4. The bridge calls the selected library's ``mc_compile_entry`` pointer, which runs
   ``pc_compile`` on a worker thread and joins it.
5. During the build the compiler calls back into ``Source.cc``, ``Buffer.cc``, and
   ``Files.cc``.
6. The JNI layer reads the selected library's output and error entries, formats the
   exit code and log, and returns a ``jstring`` for ``Runner.parseCompilerOutput``.

Adding a back end


1. Implement the ``pc_*`` symbol in the file whose responsibility it matches, or in
   a new file if it opens a third kind of stream.
2. Declare the ``MC_*`` entry point in ``Bridge.h`` if another bridge file calls it.
3. Add the new ``.cc`` to ``MC_BRIDGE_SOURCES`` in ``CMakeLists.txt``.
