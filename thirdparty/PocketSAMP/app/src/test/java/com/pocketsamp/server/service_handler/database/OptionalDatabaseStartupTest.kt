package com.pocketsamp.server.service_handler.database

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.awaitCancellation
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OptionalDatabaseStartupTest {

    @Test
    fun optionalDatabaseLaunchDoesNotWaitForInitialization() = runBlocking {
        val enteredInitialization = CompletableDeferred<Unit>()
        val finishInitialization = CompletableDeferred<Boolean>()
        val completed = CompletableDeferred<OptionalDatabaseStartupResult>()
        var serverStarted = false

        val databaseJob = launchOptionalDatabaseInitialization(
            scope = this,
            initialize = {
                enteredInitialization.complete(Unit)
                finishInitialization.await()
            },
            start = { true },
            awaitReady = { true },
            stop = {},
            onComplete = { completed.complete(it) }
        )

        enteredInitialization.await()
        serverStarted = true
        assertTrue(serverStarted)
        assertFalse(databaseJob.isCompleted)

        finishInitialization.complete(false)
        assertFalse(completed.await().available)
        databaseJob.join()
    }

    @Test
    fun successfulDatabaseStartupRunsEachStageInOrder() = runBlocking {
        val events = mutableListOf<String>()

        val result = initializeOptionalDatabase(
            initialize = { events += "initialize"; true },
            start = { events += "start"; true },
            awaitReady = { events += "ready"; true },
            stop = { events += "stop" }
        )

        assertTrue(result.available)
        assertTrue(result.failureReason == null)
        assertTrue(events == listOf("initialize", "start", "ready"))
    }

    @Test
    fun initializationFailureClosesDatabaseAccessAndSkipsDaemonStart() = runBlocking {
        var daemonStarted = false
        var stopped = false

        val result = initializeOptionalDatabase(
            initialize = { false },
            start = { daemonStarted = true; true },
            awaitReady = { true },
            stop = { stopped = true }
        )

        assertFalse(result.available)
        assertFalse(daemonStarted)
        assertTrue(stopped)
    }

    @Test
    fun daemonOrReadinessFailureStopsTheOptionalService() = runBlocking {
        var readyProbeCalled = false
        var stopped = false

        val startFailure = initializeOptionalDatabase(
            initialize = { true },
            start = { false },
            awaitReady = { readyProbeCalled = true; true },
            stop = { stopped = true }
        )

        assertFalse(startFailure.available)
        assertFalse(readyProbeCalled)
        assertTrue(stopped)

        stopped = false
        val readinessFailure = initializeOptionalDatabase(
            initialize = { true },
            start = { true },
            awaitReady = { false },
            stop = { stopped = true }
        )

        assertFalse(readinessFailure.available)
        assertTrue(stopped)
    }

    @Test
    fun exceptionsRemainVisibleInFailureStatusAndTriggerCleanup() = runBlocking {
        var stopped = false

        val result = initializeOptionalDatabase(
            initialize = { throw com.pocketsamp.server.engine_handler.RuntimeFault("invalid database configuration") },
            start = { true },
            awaitReady = { true },
            stop = { stopped = true }
        )

        assertFalse(result.available)
        assertTrue(result.failureReason.orEmpty().contains("invalid database configuration"))
        assertTrue(stopped)
    }

    @Test
    fun cancellationStillStopsTheDatabaseProcess() = runBlocking {
        val waitingForReadiness = CompletableDeferred<Unit>()
        var stopped = false

        val job = launch {
            initializeOptionalDatabase(
                initialize = { true },
                start = { true },
                awaitReady = {
                    waitingForReadiness.complete(Unit)
                    awaitCancellation()
                },
                stop = { stopped = true }
            )
        }

        waitingForReadiness.await()
        job.cancelAndJoin()

        assertTrue(stopped)
    }

    @Test
    fun cancellationDuringFailureCleanupIsNotConvertedToUnavailableResult() = runBlocking {
        val cleanupStarted = CompletableDeferred<Unit>()
        val job = launch {
            initializeOptionalDatabase(
                initialize = { false },
                start = { true },
                awaitReady = { true },
                stop = {
                    cleanupStarted.complete(Unit)
                    awaitCancellation()
                }
            )
        }

        cleanupStarted.await()
        job.cancelAndJoin()

        assertTrue(job.isCancelled)
    }
}
