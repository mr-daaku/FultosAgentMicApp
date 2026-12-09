package com.example.link

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Little-endian binary frame encoder/decoder for Fultos Link v1.
 * Header (6 bytes): u8 kind, u8 flags, u32 seq (LE).
 */
object BinaryFrames {
    const val KIND_SCREEN: Int = 1
    const val KIND_AUDIO: Int = 2

    const val FLAG_FULL_FRAME: Int = 0x01
    const val FLAG_LAST_CHUNK: Int = 0x02

    const val HEADER_SIZE = 6
    const val SCREEN_META_SIZE = 4 // u16 width + u16 height
    const val MAX_AUDIO_CHUNK_BYTES = 64 * 1024
    const val MAX_JSON_BYTES = 64 * 1024

    data class ScreenFrame(
        val seq: Long,
        val flags: Int,
        val width: Int,
        val height: Int,
        val jpegBytes: ByteArray,
    ) {
        val isFullFrame: Boolean get() = (flags and FLAG_FULL_FRAME) != 0
    }

    fun decodeScreenFrame(bytes: ByteArray): ScreenFrame? {
        if (bytes.size <= HEADER_SIZE + SCREEN_META_SIZE) return null
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val kind = buf.get().toInt() and 0xFF
        if (kind != KIND_SCREEN) return null
        val flags = buf.get().toInt() and 0xFF
        val seq = buf.int.toLong() and 0xFFFFFFFFL
        val width = buf.short.toInt() and 0xFFFF
        val height = buf.short.toInt() and 0xFFFF
        if (width <= 0 || height <= 0) return null
        val jpegLen = bytes.size - HEADER_SIZE - SCREEN_META_SIZE
        val jpeg = ByteArray(jpegLen)
        buf.get(jpeg)
        return ScreenFrame(seq = seq, flags = flags, width = width, height = height, jpegBytes = jpeg)
    }

    fun encodeAudioChunk(seq: Long, pcmBytes: ByteArray, isLastChunk: Boolean): ByteArray {
        require(pcmBytes.isNotEmpty()) { "Audio chunk cannot be empty" }
        require(pcmBytes.size % 2 == 0) { "Audio chunk ${pcmBytes.size} must have even PCM16 byte length" }
        require(pcmBytes.size <= MAX_AUDIO_CHUNK_BYTES) {
            "Audio chunk ${pcmBytes.size} exceeds $MAX_AUDIO_CHUNK_BYTES limit"
        }
        val flags = if (isLastChunk) FLAG_LAST_CHUNK else 0
        val out = ByteBuffer.allocate(HEADER_SIZE + pcmBytes.size).order(ByteOrder.LITTLE_ENDIAN)
        out.put(KIND_AUDIO.toByte())
        out.put(flags.toByte())
        out.putInt(seq.toInt())
        out.put(pcmBytes)
        return out.array()
    }
}
