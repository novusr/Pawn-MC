package com.rvdjv.pawnmc.user_interface.editor.xedapi

import java.io.File
import java.security.MessageDigest

/**
 * Fingerprint of a file on disk, used to notice that an editor document changed outside
 * the editor (another app renamed/rewrote it).
 *
 * A cheap `length + lastModified` probe is compared first, then a SHA-256 of the bytes
 * confirms the change - so a keystroke never hashes the file unless it really changed.
 */
internal object EditorDiskFingerprint {

    /** Cheap probe: `length:lastModified` of the file, or null when it does not exist. */
    fun quick(file: File?): String? {
        if (file == null) return null
        return runCatching {
            if (!file.isFile) return null
            "${file.length()}:${file.lastModified()}"
        }.getOrNull()
    }

    /** Full SHA-256 hex of [file]'s bytes, or null when the file cannot be read. */
    fun hash(file: File?): String? {
        if (file == null) return null
        return runCatching {
            if (!file.isFile) return null
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().buffered().use { input ->
                val buffer = ByteArray(8192)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    digest.update(buffer, 0, read)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        }.getOrNull()
    }

    /** Full content hash of a text buffer, so the disk hash and the editor can be compared. */
    fun hashText(text: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(text.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
}