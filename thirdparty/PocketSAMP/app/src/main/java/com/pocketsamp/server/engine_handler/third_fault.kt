package com.pocketsamp.server.engine_handler

/**
 * A predicted runtime failure (unpack/verify/download) with a user-facing message.
 *
 * Kotlin's `IllegalArgumentException` and `IllegalStateException` are never used
 * for expected conditions in this module: they are programmer-error signals and
 * their stack traces leaked into the crash reporter instead of the console.
 * A [RuntimeFault] carries the message meant for the operator, and callers can
 * catch it to append the message to the main console before giving up.
 */
class RuntimeFault(
    message: String,
    cause: Throwable? = null
) : Exception(message, cause)

/** `require` replacement: throws [RuntimeFault] instead of `IllegalArgumentException`. */
inline fun runtimeRequire(condition: Boolean, message: () -> String) {
    if (!condition) throw RuntimeFault(message())
}

/** `error` replacement: throws [RuntimeFault] instead of `IllegalStateException`. */
fun runtimeFault(message: String): Nothing = throw RuntimeFault(message)

/**
 * Runs [block] and converts any unexpected exception into a [RuntimeFault], keeping
 * the original as its cause. A [RuntimeFault] thrown by the block passes through
 * untouched, so nested guards keep their own operator-facing message.
 */
inline fun <T> tryRuntime(block: () -> T): T {
    return try {
        block()
    } catch (fault: RuntimeFault) {
        throw fault
    } catch (error: Throwable) {
        throw RuntimeFault(error.message ?: error.javaClass.simpleName, error)
    }
}
