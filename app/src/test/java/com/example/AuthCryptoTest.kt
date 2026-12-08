package com.example

import com.example.link.AuthCrypto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthCryptoTest {

    @Test
    fun `normalizeKey strips dashes spaces and maps O I L`() {
        assertEquals("K7QM92XD4T8Z", AuthCrypto.normalizeKey("k7qm-92xd-4t8z"))
        assertEquals("011011ABCDEF", AuthCrypto.normalizeKey("o i l 0 1 L abcdef"))
    }

    @Test
    fun `formatKeyForDisplay produces XXXX-XXXX-XXXX Crockford`() {
        assertEquals("K7QM-92XD-4T8Z", AuthCrypto.formatKeyForDisplay("k7qm92xd4t8z"))
        assertEquals("0110-ABCD", AuthCrypto.formatKeyForDisplay("oil0-ab!cd"))
    }

    @Test
    fun `isValidPairingKey validates 12 Crockford characters`() {
        assertTrue(AuthCrypto.isValidPairingKey("K7QM-92XD-4T8Z"))
        assertTrue(AuthCrypto.isValidPairingKey("k7qm 92xd 4t8z"))
        assertFalse(AuthCrypto.isValidPairingKey("K7QM-92XD")) // too short
        assertFalse(AuthCrypto.isValidPairingKey("K7QM-92XD-4T8U")) // U is invalid in Crockford base32
    }

    @Test
    fun `computeAuthMac matches Fultos Link Protocol v1 test vector`() {
        val mac = AuthCrypto.computeAuthMac(
            rawKey = "k7qm-92xd-4t8z",
            nonce = "00112233445566778899aabbccddeeff",
            devId = "device-1",
        )
        assertEquals(
            "0c93d62486a09e3b4e5b2ab998f75a0b78f304279675b9fc557efab7ccc2b3a4",
            mac,
        )
    }
}
