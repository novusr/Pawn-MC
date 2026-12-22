package com.pocketsamp.server.engine_handler

import android.content.Context
import java.io.File
import java.io.RandomAccessFile

/**
 * Decides how a Linux binary is executed on this device, from its ELF header.
 */
internal object ThirdLauncher {

    /** ELF `e_machine` values this launcher distinguishes. */
    private const val EM_386 = 3
    private const val EM_X86_64 = 62
    private const val EM_AARCH64 = 183
    private const val EM_ARM = 40

    enum class Kind { I386, X86_64, AARCH64, ARM, UNKNOWN }

    /**
     * Reads the ELF header of [file].
     *
     * Returns [Kind.UNKNOWN] for non-ELF files, malformed headers, or unsupported
     * machine types. The filename extension does not determine the executable kind.
     */
    fun kindOf(file: File): Kind {
        if (!file.isFile || file.length() < 20) return Kind.UNKNOWN
        return runCatching {
            RandomAccessFile(file, "r").use { raf ->
                val magic = ByteArray(4)
                raf.readFully(magic)
                if (magic[0] != 0x7f.toByte() || magic[1] != 'E'.code.toByte() ||
                    magic[2] != 'L'.code.toByte() || magic[3] != 'F'.code.toByte()
                ) {
                    return Kind.UNKNOWN
                }
                /*
                 * EI_CLASS (1 = 32-bit, 2 = 64-bit) is read past; e_machine alone
                 * decides the kind, and the byte order comes from EI_DATA below.
                 */
                raf.readUnsignedByte()
                val eiData = raf.readUnsignedByte() /* 1 = little-endian, 2 = big-endian */
                raf.seek(0x12)
                /*
                 * e_machine is a 16-bit field at offset 0x12. Android targets are all
                 * little-endian, but the header is read correctly either way.
                 */
                val lo = raf.readUnsignedByte()
                val hi = raf.readUnsignedByte()
                val machine = if (eiData == 2) (lo shl 8) or hi else lo or (hi shl 8)
                when {
                    machine == EM_386 -> Kind.I386
                    machine == EM_X86_64 -> Kind.X86_64
                    machine == EM_AARCH64 -> Kind.AARCH64
                    machine == EM_ARM -> Kind.ARM
                    else -> Kind.UNKNOWN
                }
            }
        }.getOrDefault(Kind.UNKNOWN)
    }

    /** True when [file] is a 32-bit x86 binary that the bundled QEMU can translate. */
    fun needsQemu(file: File): Boolean {
        val kind = kindOf(file)
        return kind == Kind.I386 || kind == Kind.X86_64
    }

    /**
     * Locates the QEMU user-mode translator.
     *
     * Shared with [Server] so both engines look in the same places: the copies
     * Android extracts from `jniLibs` first (the only ones guaranteed executable),
     * then the exec-permitted staged copies under `code_cache`/`cache`, and finally
     * the loose binaries a rootfs may carry.
     */
    fun findQemu(context: Context): File? {
        val nativeLibDir = context.applicationInfo.nativeLibraryDir
        val filesDir = context.filesDir
        val candidates = mutableListOf(
            // Prefer an already-staged copy over filesDir, which is mounted
            // noexec: checking the code_cache/cache copies first skips a whole
            // tree of doomed probes when the translator has been staged once.
            File(context.codeCacheDir, "libqemu-i386.so"),
            File(context.codeCacheDir, "native/libqemu-i386.so"),
            File(context.cacheDir, "native/libqemu-i386.so"),
            File(nativeLibDir, "libqemu-i386.so"),
            File(nativeLibDir, "qemu-i386"),
            File(filesDir, "bin/qemu-i386"),
            File(filesDir, "bin/libqemu-i386.so"),
            File(filesDir, "rootfs_i386/bin/qemu-i386"),
            File(filesDir, "rootfs_i386/usr/bin/qemu-i386"),
            File("/system/bin/qemu-i386"),
            File("/vendor/bin/qemu-i386")
        )
        runCatching {
            File(nativeLibDir).parentFile?.listFiles()?.forEach { dir ->
                if (dir.isDirectory) {
                    candidates.add(File(dir, "libqemu-i386.so"))
                    candidates.add(File(dir, "qemu-i386"))
                    candidates.add(File(dir, "libproot.so"))
                }
            }
        }
        /*
         * proot is not a translator; return it only through [findProot].
         *
         * [_isRunnableFile] also drops copies under filesDir: the app data
         * partition is mounted `noexec`, where the exec bit reads as true but
         * exec() itself fails with EACCES (error=13, Permission denied). Before
         * this filter the unpacked `filesDir/arm64-v8a/libqemu-i386.so` was picked
         * ahead of the staged copy and every start died with that error.
         */
        return candidates.firstOrNull { isRunnableFile(it) && !it.name.startsWith("libproot") }
    }

    /** True when [file] is runnable; the same predicate [findQemu] applies. */
    fun isRunnable(file: File): Boolean = isRunnableFile(file)

    /**
     * Performs the staging that [findQemu]'s candidate list relies on.
     *
     * `Context.nativeLibraryDir` is the one directory Android guarantees is
     * executable, and it is scanned first by [findQemu], so the translator is
     * copied next to the APK's own libraries; `codeCacheDir` and `cacheDir` are only
     * used when that copy is refused. Cheap when the copy already runs: the first
     * [findQemu] returns and nothing is copied. Returns true when a runnable
     * translator exists afterwards.
     *
     * Some installers (work-profile splits, direct APK drops, hardened OEMs) mount
     * even `nativeLibraryDir` read-only for the app, so every write there fails;
     * `code_cache` and `cache` are then tried, because on a large share of devices
     * those mounts are exec-permitted even though `files/` is not. The staged copy
     * stays in `findQemu`'s candidate list via the same paths. Each staged target
     * is verified with a real fork-and-exec probe ([probeExecution]) instead of
     * trusting the exec bit — a noexec mount reports the bit but rejects exec().
     */
    fun stageTranslator(context: Context): Boolean {
        if (findQemu(context) != null) return true
        val source = File(context.filesDir, "arm64-v8a/libqemu-i386.so")
        if (!source.isFile || source.length() == 0L) return false
        val targets = listOf(
            File(context.applicationInfo.nativeLibraryDir, "libqemu-i386.so"),
            File(context.codeCacheDir, "libqemu-i386.so"),
            File(context.codeCacheDir, "native/libqemu-i386.so"),
            File(context.cacheDir, "native/libqemu-i386.so")
        )
        for (target in targets) {
            val copied = runCatching {
                target.parentFile?.mkdirs()
                source.copyTo(target, overwrite = true)
                target.setReadable(true, false)
                target.setExecutable(true, false)
                target.isFile
            }.getOrDefault(false)
            // A read-only nativeLibraryDir fails copyTo() and leaves any earlier
            // file in place; judge the target as it actually is on disk.
            if (copied && isRunnable(target)) return true
        }
        return findQemu(context) != null
    }

    /** Why no runnable translator was found, for the "cannot start" diagnostics. */
    fun translatorSearchNote(context: Context): String {
        val source = File(context.filesDir, "arm64-v8a/libqemu-i386.so")
        val nativeTarget = File(context.applicationInfo.nativeLibraryDir, "libqemu-i386.so")
        return when {
            !source.isFile || source.length() == 0L ->
                "No libqemu-i386.so was unpacked (expected ${source.absolutePath})."
            else ->
                "libqemu-i386.so exists at ${source.absolutePath} but the app's storage is mounted noexec; " +
                    "copying it to ${nativeTarget.absolutePath} (and the code_cache fallbacks) failed, " +
                    "because every candidate mount refuses exec() on this device."
        }
    }

    /**
     * True when [file] is an executable this device can actually spawn.
     *
     * Two traps are handled. An extracted ARM64 ELF keeps `0o777` from the tar,
     * but a copy made through Android's file APIs drops every permission bit —
     * `canExecute()` then reads false while the binary runs fine once the bit is
     * set again. And the app's data partition is mounted `noexec`: there
     * `setExecutable(true)` reports success and `exec()` still fails with EACCES,
     * which is exactly `error=13, Permission denied` at the ProcessBuilder. Local
     * ARM executables therefore must prove themselves with a real fork-and-exec
     * probe ([probeExecution]); i386 and foreign files keep the plain
     * executable-bit check (they always run through the translator anyway).
     */
    private fun isRunnableFile(file: File): Boolean {
        if (!file.isFile || file.length() == 0L) return false
        if (file.canExecute() && probeExecution(file)) return true
        return when (kindOf(file)) {
            Kind.AARCH64, Kind.ARM -> file.canRead() &&
                file.setExecutable(true, false) && probeExecution(file)
            else -> runCatching { file.setExecutable(true, false) }.getOrDefault(false)
        }
    }

    /**
     * Empirically verifies that [file] can be exec()'d by this app: spawns it with
     * a harmless `--version` and checks the process was actually created. On a
     * noexec mount the exec bit reads as set yet the fork fails with EACCES, which
     * is exactly what the old path-prefix deny-list tried (and failed) to predict;
     * vendor mounts differ too much for a name-based rule, and `code_cache` is
     * exec-permitted on many devices where `files/` is not.
     */
    private fun probeExecution(file: File): Boolean = runCatching {
        val process = ProcessBuilder(file.absolutePath, "--version")
            .redirectErrorStream(true)
            .start()
        // Drain output so a chatty binary cannot block on a full pipe.
        process.inputStream.use { it.read(ByteArray(1024)) }
        process.waitFor() >= 0
    }.getOrDefault(false)

    /**
     * Locates the PRoot launcher, if one is packaged.
     *
     * The SA-MP guest resolves `/dev`, `/proc` and the server folder through PRoot when
     * it is available; QEMU alone works for a self-contained rootfs, so this is
     * optional and returning null is not an error.
     */
    fun findProot(context: Context): File? {
        val nativeLibDir = context.applicationInfo.nativeLibraryDir
        val candidates = mutableListOf(
            File(nativeLibDir, "libproot.so"),
            File(nativeLibDir, "proot"),
            File(context.filesDir, "bin/proot")
        )
        runCatching {
            File(nativeLibDir).parentFile?.listFiles()?.forEach { dir ->
                if (dir.isDirectory) candidates.add(File(dir, "libproot.so"))
            }
        }
        return candidates.firstOrNull { isExecutableFile(it) }
    }

    /**
     * Command that runs [binary] with [arguments].
     *
     * @param qemu      translator returned by [findQemu]; required for i386 binaries.
     * @param rootfsDir i386 sysroot passed to QEMU with `-L`; the guest's own
     *                  `/lib` and `/usr/lib` resolve inside it.
     * @param guestLibraryPath extra `LD_LIBRARY_PATH` for the guest (bundle `lib/` dirs).
     * @return the full argv, or `null` when the binary needs QEMU and none is available.
     */
    fun command(
        binary: File,
        arguments: List<String>,
        qemu: File?,
        rootfsDir: File,
        guestLibraryPath: String? = null
    ): List<String>? {
        if (!needsQemu(binary)) {
            val linker = when (kindOf(binary)) {
                Kind.AARCH64 -> "/system/bin/linker64"
                Kind.ARM -> "/system/bin/linker"
                else -> null
            }
            // Runtime-installed PIE binaries are launched through Android's linker.
            return if (linker == null) {
                listOf(binary.absolutePath) + arguments
            } else {
                listOf(linker, binary.absolutePath) + arguments
            }
        }
        val translator = qemu ?: return null
        val guestLdPath = listOfNotNull(
            guestLibraryPath?.takeIf { it.isNotBlank() },
            "/usr/lib/i386-linux-gnu",
            "/lib/i386-linux-gnu",
            "/usr/lib",
            "/lib"
        ).joinToString(":")
        return listOf(
            translator.absolutePath,
            "-L", rootfsDir.absolutePath,
            "-E", "LD_LIBRARY_PATH=$guestLdPath",
            binary.absolutePath
        ) + arguments
    }

    /** Regular, non-empty, executable — a directory named `x` passes `canExecute()`. */
    fun isExecutableFile(file: File): Boolean {
        if (!file.isFile || file.length() == 0L) return false
        if (file.canExecute()) return true
        return runCatching { file.setExecutable(true, false) }.getOrDefault(false)
    }
}
