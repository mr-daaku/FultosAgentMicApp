package com.example

import com.example.data.SettingsValidator
import com.example.link.ReconnectBackoff
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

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
    fun `settings validator validates IPv4 and ports`() {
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
    }
}
