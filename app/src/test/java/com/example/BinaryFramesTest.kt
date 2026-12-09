package com.example

import com.example.link.BinaryFrames
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class BinaryFramesTest {

    @Test
    fun `decodeScreenFrame parses little endian kind 1 header and jpeg payload`() {
        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0x01, 0x02, 0xFF.toByte(), 0xD9.toByte())
        val raw = ByteBuffer.allocate(10 + jpeg.size).order(ByteOrder.LITTLE_ENDIAN)
            .put(1.toByte()) // kind 1
            .put(1.toByte()) // flags bit0 = full frame
            .putInt(42)      // seq
            .putShort(1280)  // width
            .putShort(720)   // height
            .put(jpeg)
            .array()

        val decoded = BinaryFrames.decodeScreenFrame(raw)
        assertNotNull(decoded)
        assertEquals(42L, decoded!!.seq)
        assertTrue(decoded.isFullFrame)
        assertEquals(1280, decoded.width)
        assertEquals(720, decoded.height)
        assertArrayEquals(jpeg, decoded.jpegBytes)
    }

    @Test
    fun `decodeScreenFrame rejects invalid kind or short payload`() {
        assertNull(BinaryFrames.decodeScreenFrame(byteArrayOf(1, 0, 1, 0)))
        val kind2 = ByteArray(14).apply { this[0] = 2 }
        assertNull(BinaryFrames.decodeScreenFrame(kind2))
    }

    @Test
    fun `encodeAudioChunk builds little endian kind 2 header with last flag`() {
        val pcm = ByteArray(3200) { (it % 127).toByte() }
        val encoded = BinaryFrames.encodeAudioChunk(seq = 7L, pcmBytes = pcm, isLastChunk = true)

        assertEquals(6 + 3200, encoded.size)
        val buf = ByteBuffer.wrap(encoded).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(2, buf.get().toInt() and 0xFF)
        assertEquals(BinaryFrames.FLAG_LAST_CHUNK, buf.get().toInt() and 0xFF)
        assertEquals(7, buf.int)
        val outPcm = ByteArray(3200)
        buf.get(outPcm)
        assertArrayEquals(pcm, outPcm)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `encodeAudioChunk enforces 64KB max limit`() {
        BinaryFrames.encodeAudioChunk(1L, ByteArray(BinaryFrames.MAX_AUDIO_CHUNK_BYTES + 1), false)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `encodeAudioChunk rejects empty payload`() {
        BinaryFrames.encodeAudioChunk(1L, ByteArray(0), true)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `encodeAudioChunk rejects odd byte payload`() {
        BinaryFrames.encodeAudioChunk(1L, ByteArray(101), false)
    }
}

