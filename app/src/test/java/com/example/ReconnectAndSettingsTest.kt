package com.example

import com.example.data.SettingsValidator
import com.example.link.LanDiscoveryProbe
import com.example.link.ReconnectBackoff
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.ServerSocket

class ReconnectAndSettingsTest {

    @Test
    fun `reconnect backoff follows 1 2 4 8 15s and resets`() {
        val backoff = ReconnectBackoff()
        assertEquals(1000L, backoff.nextDelayMs())
        assertEquals(2000L, backoff.nextDelayMs())
        assertEquals(4000L, backoff.nextDelayMs())
        assertEquals(8000L, backoff.nextDelayMs())
        assertEquals(15000L, backoff.nextDelayMs())
        assertEquals(15000L, backoff.nextDelayMs())

        backoff.reset()
        assertEquals(1000L, backoff.nextDelayMs())
    }

    @Test
    fun `settings validator validates IPv4 ports and host-port paste formats`() {
        assertTrue(SettingsValidator.isValidIpv4("192.168.1.42"))
        assertTrue(SettingsValidator.isValidIpv4("127.0.0.1"))
        assertTrue(SettingsValidator.isValidIpv4("10.0.0.255"))

        assertFalse(SettingsValidator.isValidIpv4(""))
        assertFalse(SettingsValidator.isValidIpv4("192.168.1"))
        assertFalse(SettingsValidator.isValidIpv4("192.168.1.256"))
        assertFalse(SettingsValidator.isValidIpv4("my-pc.local"))

        assertEquals(8766, SettingsValidator.parsePort("8766"))
        assertNull(SettingsValidator.parsePort("0"))
        assertNull(SettingsValidator.parsePort("70000"))
        assertNull(SettingsValidator.parsePort("abc"))

        assertEquals("10.23.38.230" to 8766, SettingsValidator.parseHostPortInput("10.23.38.230:8766"))
        assertEquals("10.23.38.230" to 9001, SettingsValidator.parseHostPortInput("ws://10.23.38.230:9001/link"))
        assertEquals("192.168.1.10" to null, SettingsValidator.parseHostPortInput(" 192.168.1.10 "))
    }

    @Test
    fun `lan discovery TCP probe succeeds on listening port and fails on closed port`() = runBlocking {
        ServerSocket(0).use { server ->
            val openPort = server.localPort
            val ok = LanDiscoveryProbe.testTcpReachability("127.0.0.1", openPort, timeoutMs = 1000)
            assertTrue(ok.reachable)
            assertTrue(ok.latencyMs >= 1L)
            assertTrue(ok.message.contains("127.0.0.1:$openPort"))
        }

        val closed = LanDiscoveryProbe.testTcpReachability("127.0.0.1", 1, timeoutMs = 400)
        assertFalse(closed.reachable)
        assertTrue(closed.message.contains("Allow LAN access"))
    }
}

