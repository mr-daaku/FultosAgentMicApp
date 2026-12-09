package com.example

import android.graphics.Bitmap
import android.graphics.Color
import com.example.link.PairingUriParser
import com.example.link.PairingUriResult
import com.example.qr.QrBitmapDecoder
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PairingUriParserTest {

    @Test
    fun `valid fultos QR URI parses name multiple alt hosts and normalized key safely`() {
        val uri = "fultos://pair?v=1&host=192.168.1.20&port=8766&key=k7qm-92xd-4t8z&name=My%20Work%20PC&alt=10.23.38.230,172.20.10.2,192.168.1.20"
        val res = PairingUriParser.parse(uri)
        assertTrue(res is PairingUriResult.Valid)
        val p = (res as PairingUriResult.Valid).payload
        assertEquals(1, p.version)
        assertEquals("192.168.1.20", p.host)
        assertEquals(8766, p.port)
        assertEquals("K7QM-92XD-4T8Z", p.formattedKey)
        assertEquals("My Work PC", p.name)
        assertEquals(listOf("10.23.38.230", "172.20.10.2"), p.altHosts)
        assertEquals(listOf("192.168.1.20", "10.23.38.230", "172.20.10.2"), p.candidateHosts)

        // Secret key must never appear in the safe scan log
        val log = p.safeScanLog()
        assertEquals("Scanned PC My Work PC", log)
        assertFalse(log.contains("K7QM"))
    }

    @Test
    fun `invalid URIs are rejected with specific reasons`() {
        assertTrue(PairingUriParser.parse("https://example.com") is PairingUriResult.Invalid)
        assertTrue(PairingUriParser.parse("fultos://pair?v=2&host=192.168.1.20&port=8766&key=K7QM-92XD-4T8Z") is PairingUriResult.Invalid)
        assertTrue(PairingUriParser.parse("fultos://pair?v=1&host=999.1.1.1&port=8766&key=K7QM-92XD-4T8Z") is PairingUriResult.Invalid)
        assertTrue(PairingUriParser.parse("fultos://pair?v=1&host=192.168.1.20&port=70000&key=K7QM-92XD-4T8Z") is PairingUriResult.Invalid)
        assertTrue(PairingUriParser.parse("fultos://pair?v=1&host=192.168.1.20&port=8766&key=BADKEY") is PairingUriResult.Invalid)
        assertTrue(PairingUriParser.parse("fultos://pair?v=1&host=192.168.1.20&port=8766&key=K7QM-92XD-4T8Z&alt=bad.ip") is PairingUriResult.Invalid)
    }

    @Test
    fun `offline ZXing decoder reads generated QR code PNG bitmap accurately`() {
        val uri = "fultos://pair?v=1&host=192.168.1.20&port=8766&key=QHXC-2D0B-4Y66&name=My%20PC&alt=10.23.38.230"
        val matrix = QRCodeWriter().encode(uri, BarcodeFormat.QR_CODE, 280, 280)
        val bmp = Bitmap.createBitmap(280, 280, Bitmap.Config.ARGB_8888)
        for (x in 0 until 280) {
            for (y in 0 until 280) {
                bmp.setPixel(x, y, if (matrix[x, y]) Color.BLACK else Color.WHITE)
            }
        }
        val decoded = QrBitmapDecoder.decodeBitmap(bmp)
        assertEquals(uri, decoded)
        val parsed = PairingUriParser.parse(decoded.orEmpty())
        assertTrue(parsed is PairingUriResult.Valid)
        assertEquals("QHXC-2D0B-4Y66", (parsed as PairingUriResult.Valid).payload.formattedKey)
    }
}
