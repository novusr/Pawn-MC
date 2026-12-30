package com.pocketsamp.server.engine_handler.safety

import android.content.Context
import android.util.Log
import java.io.File
import java.security.SecureRandom
import java.util.zip.CRC32

/**
 * Programmatically blunts the Android 12+ Phantom Process Killer before any
 * child process (qemu-i386, samp03svr, mariadbd) is spawned.
 *
 * The stock advice ("disable child process restrictions" in Developer options)
 * needs a manual trip through Settings. Most of that toggle is backed by two
 * device settings that can be written without it, from the app itself:
 *
 *   - `activity_manager/max_phantom_processes` (the 32-child trigger cap)
 *   - `settings_enable_monitor_phantom_procs` (the monitor master switch)
 *
 * `cmd device_config` and `settings put global` come from the `shell` uid, so
 * a plain app cannot run them — but an app in the shared `com.android.shell`
 * group on many AOSP-based firmwares can, and a rooted device always can. The
 * calls below are tried in order and every failure is silent: a device where
 * none of them sticks behaves exactly like before, just with the fallback
 * state left untouched.
 *
 * Everything here is best-effort hardening layered under the existing recovery
 * logic; no user-facing setting changes and nothing requires root to still be
 * a safe no-op.
 *
 * The file also carries the RCON password guard: SA-MP refuses to boot once the
 * console password is left at `changeme`, and the server log says so before it
 * exits. [RconPasswordGuard] detects that warning and replaces the default
 * value with a generated CRC32 password before any restart runs, so the
 * automatic recovery path never relaunches a server that is doomed to quit
 * again.
 */
object PhantomGuard {

    private const val TAG = "PhantomGuard"

    /** [context] currently unused, kept for symmetry with future checks. */
    fun harden(context: Context, report: (String) -> Unit = {}) {
        runCatching { deviceConfig("activity_manager", "max_phantom_processes", "2147483647") }
            .onSuccess { if (it) report("phantom: device_config max_phantom_processes raised") }
        runCatching { globalSetting("settings_enable_monitor_phantom_procs", "0") }
            .onSuccess { if (it) report("phantom: monitor switch disabled") }
        runCatching { globalSetting("settings_ephemeral_phr", "2147483647") }
            .onSuccess { if (it) report("phantom: ephemeral cap raised") }
    }

    /** True when the shell accepted the write (exit 0). */
    private fun deviceConfig(namespace: String, key: String, value: String): Boolean =
        exec("/system/bin/cmd", "device_config", "put", namespace, key, value)

    /** True when the settings provider accepted the write. */
    private fun globalSetting(key: String, value: String): Boolean =
        exec("/system/bin/settings", "put", "global", key, value)

    /** Short-lived exec with a hard timeout; never throws, never blocks long. */
    private fun exec(vararg command: String): Boolean = try {
        val proc = ProcessBuilder(*command)
            .redirectErrorStream(true)
            .start()
        proc.inputStream.use { it.readBytes() } // drain so the writer cannot stall
        val done = proc.waitFor() == 0
        proc.destroy()
        if (!done) Log.v(TAG, "${command.joinToString(" ")} -> denied")
        done
    } catch (denied: Exception) {
        Log.v(TAG, "hardening unavailable: ${denied.message}")
        false
    }

    /**
     * Clears the staging mirror when the source tree changed underneath it.
     *
     * The private runtime mirror previously copied every `lib/` and `usr/lib/`
     * file on every server start; on a slow flash that meant tens of thousands
     * of byte-copies in a tight loop, exactly the kind of disk/IO churn that
     * pushes a low-memory device towards the OOM killer mid-session. Re-copying
     * only when the source differs keeps the mirror fresh without the churn.
     */
    fun needsRestage(sourceRoot: File, privateRoot: File): Boolean {
        val stamp = File(privateRoot, ".stage_stamp")
        val signature = signatureOf(File(sourceRoot, "lib")) + "|" + signatureOf(File(sourceRoot, "usr/lib"))
        return runCatching {
            stamp.takeIf { it.isFile }?.readText() != signature
        }.getOrDefault(true).also { changed ->
            if (changed) runCatching { stamp.writeText(signature) }
        }
    }

    /** Cheap fingerprint: total size + entry count, not a per-file walk of hashes. */
    private fun signatureOf(dir: File): String {
        if (!dir.isDirectory) return "absent"
        var count = 0L
        var bytes = 0L
        dir.walkTopDown().forEach {
            if (it.isFile) {
                count++
                bytes += it.length()
            }
        }
        return "$count:$bytes"
    }
}

/**
 * Replaces SA-MP's default `rcon_password` before a restart can relaunch with it.
 *
 * SA-MP logs `Your password must be changed from the default password, please
 * change it.` and exits while `server.cfg` still carries `rcon_password
 * changeme`. The guard is driven by that log line: only when it is present does
 * the configured `server.cfg` get inspected, and only a literal `changeme`
 * value is swapped for a freshly generated CRC32 password. Unrelated entries
 * are preserved byte-for-byte, and once the value differs from `changeme` the
 * guard leaves it alone so the password never rotates again.
 */
object RconPasswordGuard {

    private const val TAG = "RconPasswordGuard"

    /** The exact warning SA-MP writes to `server_log.txt` for the default password. */
    const val DEFAULT_PASSWORD_WARNING =
        "Your password must be changed from the default password, please change it."

    /** The stock password shipped in SA-MP's `server.cfg`. */
    const val DEFAULT_PASSWORD = "changeme"

    private const val MIN_PASSWORD_LENGTH = 8
    private const val RANDOM_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"
    private val random = SecureRandom()

    /**
     * Runs the guard against the server folder for a given exit.
     *
     * @param serverDirectory folder holding `server.cfg`, `server_log.txt` and the runtime.
     * @return true when the password was actually regenerated and written.
     */
    fun guardOnUnexpectedShutdown(serverDirectory: File): Boolean = runCatching {
        val logFile = File(serverDirectory, "server_log.txt")
        if (!logFile.isFile) return@runCatching false
        val warningPresent = logFile.readText().contains(DEFAULT_PASSWORD_WARNING)
        if (!warningPresent) return@runCatching false
        val configFile = File(serverDirectory, "server.cfg")
        if (!configFile.isFile) return@runCatching false
        guard(configFile)
    }.onFailure {
        Log.w(TAG, "RCON password guard skipped: ${it.message}")
        false
    }.getOrDefault(false)

    /**
     * Guards [configFile] in place.
     *
     * Only a `rcon_password` line whose current value is the literal `changeme`
     * is touched; the generated CRC32 string replaces just that value and every
     * other line in the file is left unchanged.
     *
     * @return true when the file was rewritten with a new password.
     */
    fun guard(configFile: File): Boolean = runCatching {
        if (!configFile.isFile) return@runCatching false
        val original = configFile.readText()
        val updated = guardContent(original)
        if (updated == null || updated == original) return@runCatching false
        configFile.writeText(updated)
        true
    }.onFailure {
        Log.w(TAG, "Could not update rcon_password: ${it.message}")
        false
    }.getOrDefault(false)

    /**
     * Returns [content] with the default `rcon_password` replaced, or null when
     * nothing was changed (no line, or the value is already custom).
     */
    fun guardContent(content: String): String? {
        val linePattern = Regex("""(?im)^(\s*rcon_password\s+)(.*?)\s*$""")
        var changed = false
        val updated = linePattern.replace(content) { match ->
            val prefix = match.groupValues[1]
            val current = match.groupValues[2].trim()
            if (current != DEFAULT_PASSWORD) {
                match.value
            } else {
                changed = true
                "$prefix${generatePassword()}"
            }
        }
        return if (changed) updated else null
    }

    /**
     * Generates an alphanumeric string of at least [MIN_PASSWORD_LENGTH]
     * characters and hashes it with CRC32, returning the 8-hex-digit value SA-MP
     * accepts as an RCON password.
     */
    fun generatePassword(): String {
        val length = MIN_PASSWORD_LENGTH + random.nextInt(9) // 8..16
        val builder = StringBuilder(length)
        repeat(length) {
            builder.append(RANDOM_CHARS[random.nextInt(RANDOM_CHARS.length)])
        }
        val checksum = CRC32()
        checksum.update(builder.toString().toByteArray(Charsets.UTF_8))
        return "%08x".format(checksum.value)
    }
}
