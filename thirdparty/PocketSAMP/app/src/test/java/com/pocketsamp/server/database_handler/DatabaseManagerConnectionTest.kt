package com.pocketsamp.server.database_handler

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy
import java.sql.Connection
import java.sql.SQLException

class DatabaseManagerConnectionTest {

    @Test
    fun readinessProbeUsesTheLocalMariaDbEndpointAndRuntimeCredentials() = runBlocking {
        var observedUrl: String? = null
        var observedUser: String? = null
        var observedPassword: String? = null
        var closed = false
        val manager = DatabaseManager(
            DatabaseConnectionProvider { url, user, password ->
                observedUrl = url
                observedUser = user
                observedPassword = password
                fakeConnection(valid = true) { closed = true }
            }
        )

        val status = manager.checkServerConnection()

        assertTrue(status.available)
        assertEquals("jdbc:mariadb://127.0.0.1:3306?connectTimeout=10000&socketTimeout=10000", observedUrl)
        assertEquals("root", observedUser)
        assertEquals("", observedPassword)
        assertTrue(closed)
    }

    @Test
    fun connectionFailureIsReportedAndALaterProbeCanRecover() = runBlocking {
        var available = false
        val manager = DatabaseManager(
            DatabaseConnectionProvider { _, _, _ ->
                if (!available) throw SQLException("connection refused")
                fakeConnection(valid = true) {}
            }
        )

        val offline = manager.checkServerConnection()
        available = true
        val recovered = manager.checkServerConnection()

        assertFalse(offline.available)
        assertEquals("connection refused", offline.failureReason)
        assertTrue(recovered.available)
        assertNull(recovered.failureReason)
    }

    @Test
    fun driverInitializationErrorIsReportedAsUnavailableInsteadOfCrashing() = runBlocking {
        val cause = java.util.regex.PatternSyntaxException("syntax error", "(call", 0)
        val manager = DatabaseManager(
            DatabaseConnectionProvider { _, _, _ ->
                throw ExceptionInInitializerError(cause)
            }
        )

        val status = manager.checkServerConnection()

        assertFalse(status.available)
        assertTrue(
            "the driver message must name the linkage failure and keep the cause",
            status.failureReason.orEmpty().contains(cause.message.orEmpty())
        )
        assertTrue(status.failureReason.orEmpty().contains("could not be loaded"))
    }

    @Test
    fun missingDriverClassIsReportedWithContextInsteadOfABareClassName() = runBlocking {
        // The reported symptom: Android reports NoClassDefFoundError whose message is
        // just `org.mariadb.jdbc.Connection`, which explained nothing.
        val manager = DatabaseManager(
            DatabaseConnectionProvider { _, _, _ ->
                throw NoClassDefFoundError("org/mariadb/jdbc/Connection")
            }
        )

        val status = manager.checkServerConnection()

        assertFalse(status.available)
        assertTrue(status.failureReason.orEmpty().contains("could not be loaded"))
        assertTrue(status.failureReason.orEmpty().contains("org/mariadb/jdbc/Connection"))
    }

    private fun fakeConnection(valid: Boolean, onClose: () -> Unit): Connection =
        Proxy.newProxyInstance(
            Connection::class.java.classLoader,
            arrayOf(Connection::class.java)
        ) { _, method, _ ->
            when (method.name) {
                "isValid" -> valid
                "close" -> {
                    onClose()
                    null
                }
                else -> null
            }
        } as Connection
}
