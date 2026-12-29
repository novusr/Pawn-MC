package com.rvdjv.pawnmc.apps_data.data_logging

/**
 * A predicted PawnMC failure with a message meant for the operator/UI.
 *
 * `IllegalArgumentException` and `IllegalStateException` are reserved for
 * programmer errors; expected conditions (bad config, missing files, failed
 * downloads, missing ViewModel class) are reported through this type instead,
 * so the message can be surfaced to the console/UI rather than crashing.
 */
class PawnMcFault(
    message: String,
    cause: Throwable? = null
) : Exception(message, cause)

/** `require` replacement: throws [PawnMcFault] instead of `IllegalArgumentException`. */
inline fun faultRequire(condition: Boolean, message: () -> String) {
    if (!condition) throw PawnMcFault(message())
}

/** `check` replacement: throws [PawnMcFault] instead of `IllegalStateException`. */
inline fun faultCheck(condition: Boolean, message: () -> String) {
    if (!condition) throw PawnMcFault(message())
}

/** `error` replacement: throws [PawnMcFault] instead of `IllegalStateException`. */
fun fault(message: String): Nothing = throw PawnMcFault(message)
