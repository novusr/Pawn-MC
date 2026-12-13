Ecosystem Binaries
==================

Host-side runtime binaries (QEMU user-mode translator, MariaDB support shared
objects) that cannot be built on the device. Unpacked into the app's private
``filesDir/`` (``filesDir/arm64-v8a/libqemu-i386.so``).

``filesDir`` is on Android's ``noexec`` data partition: the file exists and can
carry the exec bit, yet ``exec()`` still fails with ``EACCES`` — the
``error=13, Permission denied`` a start used to report. After unpacking,
``ThirdLauncher.stageTranslator`` stages the translator into an exec-permitted
location — first ``nativeLibraryDir``, then the ``code_cache`` mounts, which
many devices keep exec-permitted even where ``files/`` is not — and verifies
each candidate with a real fork-and-exec probe instead of trusting the exec bit
(``ThirdLauncher.findQemu`` only accepts a file that is really runnable). The
staged copy is retried on every start and by every re-prepare, so a copy that a
cleanup removed (or that was blocked) heals itself.
