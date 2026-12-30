package com.pocketsamp.server.service_handler.database

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class OptionalDatabaseStartupResult(
    val available: Boolean,
    val failureReason: String? = null
)

internal suspend fun initializeOptionalDatabase(
    initialize: suspend () -> Boolean,
    start: suspend () -> Boolean,
    awaitReady: suspend () -> Boolean,
    stop: suspend () -> Unit
): OptionalDatabaseStartupResult {
    var cleanupAttempted = false

    suspend fun unavailable(reason: String): OptionalDatabaseStartupResult {
        cleanupAttempted = true
        return try {
            stop()
            OptionalDatabaseStartupResult(available = false, failureReason = reason)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (cleanupError: Exception) {
            OptionalDatabaseStartupResult(
                available = false,
                failureReason = "$reason; cleanup failed: ${cleanupError.message ?: cleanupError.javaClass.simpleName}"
            )
        }
    }

    try {
        if (!initialize()) return unavailable("Database initialization failed")
        if (!start()) return unavailable("MariaDB daemon could not start")
        if (!awaitReady()) return unavailable("MariaDB did not become ready")
        return OptionalDatabaseStartupResult(available = true)
    } catch (cancelled: CancellationException) {
        if (!cleanupAttempted) {
            withContext(NonCancellable) {
                try {
                    cleanupAttempted = true
                    stop()
                } catch (cleanupError: Exception) {
                    cancelled.addSuppressed(cleanupError)
                }
            }
        }
        throw cancelled
    } catch (error: Exception) {
        val reason = error.message ?: error.javaClass.simpleName
        return unavailable("Database startup failed: $reason")
    }
}

internal fun launchOptionalDatabaseInitialization(
    scope: CoroutineScope,
    initialize: suspend () -> Boolean,
    start: suspend () -> Boolean,
    awaitReady: suspend () -> Boolean,
    stop: suspend () -> Unit,
    onComplete: (OptionalDatabaseStartupResult) -> Unit
): Job = scope.launch(Dispatchers.IO) {
    onComplete(initializeOptionalDatabase(initialize, start, awaitReady, stop))
}
