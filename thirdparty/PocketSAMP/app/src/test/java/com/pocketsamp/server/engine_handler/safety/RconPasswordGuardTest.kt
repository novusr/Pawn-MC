package com.pocketsamp.server.engine_handler.safety

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RconPasswordGuardTest {

    @Test
    fun `warning in server_log replaces the default rcon password with a crc32 value`() {
        val dir = Files.createTempDirectory("rcon-guard").toFile()
        try {
            val cfg = File(dir, "server.cfg")
            cfg.writeText(
                """
                hostname My Server
                rcon_password changeme
                port 7777
                """.trimIndent()
            )
            File(dir, "server_log.txt").writeText(
                """
                SA-MP Dedicated Server
                Your password must be changed from the default password, please change it.
                """.trimIndent()
            )

            val changed = RconPasswordGuard.guardOnUnexpectedShutdown(dir)

            assertTrue("the guard must rewrite the default password", changed)
            val text = cfg.readText()
            assertTrue("hostname must be preserved", text.contains("hostname My Server"))
            assertTrue("port must be preserved", text.contains("port 7777"))
            assertFalse("the default password must be gone", text.contains("rcon_password changeme"))
            val generated = Regex("""rcon_password (\S+)""").find(text)?.groupValues?.get(1)
            assertNotNull(generated)
            assertTrue("generated password must be a CRC32 hash", generated!!.matches(Regex("[0-9a-f]{8}")))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `guard is a no-op when the log has no default-password warning`() {
        val dir = Files.createTempDirectory("rcon-guard").toFile()
        try {
            val cfg = File(dir, "server.cfg")
            val original = "hostname Keep\nrcon_password changeme\n"
            cfg.writeText(original)
            File(dir, "server_log.txt").writeText("SA-MP Dedicated Server\nServer started fine.\n")

            assertFalse(RconPasswordGuard.guardOnUnexpectedShutdown(dir))
            assertEquals(original, cfg.readText())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `guard never rotates a password that was already replaced`() {
        val dir = Files.createTempDirectory("rcon-guard").toFile()
        try {
            val cfg = File(dir, "server.cfg")
            val custom = "rcon_password deadbeef\nhostname Keep\n"
            cfg.writeText(custom)
            File(dir, "server_log.txt").writeText(
                RconPasswordGuard.DEFAULT_PASSWORD_WARNING
            )

            assertFalse(RconPasswordGuard.guardOnUnexpectedShutdown(dir))
            assertEquals(custom, cfg.readText())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `generated password is a crc32 hash of a random alphanumeric string`() {
        val first = RconPasswordGuard.generatePassword()
        val second = RconPasswordGuard.generatePassword()
        assertTrue(first.matches(Regex("[0-9a-f]{8}")))
        assertTrue(second.matches(Regex("[0-9a-f]{8}")))
    }
}
