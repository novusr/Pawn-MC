package com.rvdjv.pawnmc.apps_data.data_compiler

/**
 * Process-wide gate for the "Ignore case" filesystem conversion.
 *
 * While the conversion (backup + lowercase rename + include rewrite) is running, the
 * three compile entry points (main interface button, editor FloatingCompileButton,
 * Developer Portal `pawncc`) must not start a compile: paths are being renamed under
 * their feet.
 */
internal object FilesystemConversionGate {

    @Volatile
    var isConverting: Boolean = false
        private set

    /** Marks the conversion as running until [finish] is called. */
    fun begin() {
        isConverting = true
    }

    /** Clears the running mark after the conversion finished (success or failure). */
    fun finish() {
        isConverting = false
    }
}