package com.pocketsamp.server.engine_handler.safety

import android.util.Log
import java.io.File
import java.security.SecureRandom
import java.util.zip.CRC32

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