package com.rvdjv.pawnmc.apps_data.data_compiler

/**
 * Rewrite of compiler output paths for display surfaces.
 *
 * The compiler prints absolute paths under shared storage, e.g.
 * `/storage/emulated/0/Download/gamemodes/ATRP.pwn(5492) : error 17: ...`.
 * On screen the `/storage/emulated/0` prefix is dropped so the line reads
 * `/Download/gamemodes/ATRP.pwn(5492) : error 17: ...`.
 *
 * This is display-path logic that belongs to the compiler layer, not to an UI
 * screen. Only the text handed to a display surface is rewritten; the raw
 * compiler output that the jump-to-error parser, log export and other internal
 * consumers read stays untouched (with the full `/storage/emulated/0` path).
 */
object CompilerOutputDisplay {

    /** The shared-storage prefix hidden from the on-screen view. */
    const val STORAGE_PREFIX = "/storage/emulated/0"

    /**
     * Returns [line] with every [STORAGE_PREFIX] occurrence removed from its
     * display form. Works for any compiler message (warning, error, fatal
     * error, info), because it is a plain text rewrite, not message parsing.
     */
    fun simplifyLine(line: String): String {
        if (line.isEmpty() || !line.contains(STORAGE_PREFIX)) return line
        return line.replace(STORAGE_PREFIX, "")
    }

    /** Simplifies every line of [outputText] for on-screen presentation. */
    fun simplifyOutput(outputText: String): String {
        if (outputText.isEmpty() || !outputText.contains(STORAGE_PREFIX)) return outputText
        return outputText
            .lineSequence()
            .joinToString("\n") { line -> simplifyLine(line) }
    }
}
